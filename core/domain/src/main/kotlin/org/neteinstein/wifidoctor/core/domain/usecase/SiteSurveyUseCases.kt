package org.neteinstein.wifidoctor.core.domain.usecase

import kotlin.math.log10
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.StateFlow
import org.neteinstein.wifidoctor.core.domain.repository.SiteSurveyRepository
import org.neteinstein.wifidoctor.core.domain.time.TimeProvider
import org.neteinstein.wifidoctor.core.model.Coverage
import org.neteinstein.wifidoctor.core.model.Heatmap
import org.neteinstein.wifidoctor.core.model.PathLossModel
import org.neteinstein.wifidoctor.core.model.PlacementSimulation
import org.neteinstein.wifidoctor.core.model.PlanPoint
import org.neteinstein.wifidoctor.core.model.SiteSurvey
import org.neteinstein.wifidoctor.core.model.SurveyPoint

class ObserveSiteSurveyUseCase(private val repository: SiteSurveyRepository) {
    operator fun invoke(): StateFlow<SiteSurvey> = repository.survey
}

/**
 * Records the signal of the connection ([ssid], [bssid]) at [position]. Surveying another network
 * than the one recorded so far starts a new survey on the same floor plan.
 */
class AddSurveyPointUseCase(private val repository: SiteSurveyRepository, private val timeProvider: TimeProvider) {
    operator fun invoke(position: PlanPoint, rssiDbm: Int, snrDb: Int, ssid: String?, bssid: String?) = repository.update { survey ->
        val sameNetwork = survey.points.isEmpty() || survey.bssid == null || survey.bssid.equals(bssid, ignoreCase = true)
        val base = if (sameNetwork) survey else survey.copy(points = emptyList())
        base.copy(
            ssid = ssid ?: base.ssid,
            bssid = if (sameNetwork) base.bssid ?: bssid else bssid,
            points = base.points + SurveyPoint(position.clamped(), rssiDbm, snrDb, timeProvider.currentTimeMillis()),
        )
    }
}

/** Marks where the router stands, or forgets it with `null`. */
class SetRouterPositionUseCase(private val repository: SiteSurveyRepository) {
    operator fun invoke(position: PlanPoint?) = repository.update { it.copy(router = position?.clamped()) }
}

/** Removes the latest measurement. */
class UndoSurveyPointUseCase(private val repository: SiteSurveyRepository) {
    operator fun invoke() = repository.update { it.copy(points = it.points.dropLast(1)) }
}

/** Uses a picture ([uri]) as the floor plan, [aspectRatio] (width / height) wide; `null` for a plain grid. */
class SetFloorPlanUseCase(private val repository: SiteSurveyRepository) {
    operator fun invoke(uri: String?, aspectRatio: Float = SiteSurvey.DEFAULT_ASPECT_RATIO) = repository.update {
        it.copy(floorPlanUri = uri, aspectRatio = aspectRatio.coerceIn(MIN_ASPECT_RATIO, MAX_ASPECT_RATIO))
    }

    private companion object {
        const val MIN_ASPECT_RATIO = 0.25f
        const val MAX_ASPECT_RATIO = 4f
    }
}

/** Starts over: no measurements, no router; the floor plan stays. */
class ClearSiteSurveyUseCase(private val repository: SiteSurveyRepository) {
    operator fun invoke() = repository.update { SiteSurvey(floorPlanUri = it.floorPlanUri, aspectRatio = it.aspectRatio) }
}

private fun PlanPoint.clamped() = PlanPoint(x.coerceIn(0f, 1f), y.coerceIn(0f, 1f))

/**
 * Spreads the survey's measurements over the floor plan by inverse distance weighting: each cell
 * takes the average of the measurements, weighted by one over their squared distance. Cells further
 * than [MAX_REACH] from every measurement stay empty rather than being guessed.
 */
class BuildHeatmapUseCase {
    operator fun invoke(survey: SiteSurvey, columns: Int = DEFAULT_COLUMNS): Heatmap? {
        if (survey.points.isEmpty()) return null
        val rows = rowsFor(columns, survey.aspectRatio)
        val cells = (0 until rows).flatMap { row ->
            (0 until columns).map { column ->
                val center = PlanPoint((column + HALF) / columns, (row + HALF) / rows)
                interpolate(center, survey)
            }
        }
        return Heatmap(columns, rows, cells)
    }

    private fun interpolate(at: PlanPoint, survey: SiteSurvey): Int? {
        val distances = survey.points.map { it to it.position.distanceTo(at, survey.aspectRatio) }
        if (distances.none { (_, distance) -> distance <= MAX_REACH }) return null
        distances.firstOrNull { (_, distance) -> distance < EPSILON }?.let { (point, _) -> return point.rssiDbm }
        val weights = distances.map { (point, distance) -> point.rssiDbm to 1.0 / (distance * distance) }
        return (weights.sumOf { (rssi, weight) -> rssi * weight } / weights.sumOf { it.second }).roundToInt()
    }

    companion object {
        const val DEFAULT_COLUMNS = 24

        /** A third of the plan's width: further than that, one measurement says little. */
        const val MAX_REACH = 0.33f
        private const val EPSILON = 1e-4f
        private const val HALF = 0.5f

        fun rowsFor(columns: Int, aspectRatio: Float): Int = (columns / aspectRatio).roundToInt().coerceAtLeast(1)
    }
}

/**
 * Predicts the signal with the router moved to [candidate]: a log-distance path loss model is fitted to
 * the survey (each measurement against its distance from where the router stands now), then evaluated
 * from the candidate spot. Walls are not modelled individually, only on average through the fitted
 * exponent, so it is a guide to compare spots rather than a promise.
 *
 * Needs the router's position and at least [MIN_POINTS] measurements; returns `null` otherwise.
 */
class SimulateRouterPlacementUseCase {
    operator fun invoke(
        survey: SiteSurvey,
        candidate: PlanPoint,
        columns: Int = BuildHeatmapUseCase.DEFAULT_COLUMNS,
    ): PlacementSimulation? {
        val model = fit(survey) ?: return null
        val rows = BuildHeatmapUseCase.rowsFor(columns, survey.aspectRatio)
        val heatmap = Heatmap(
            columns = columns,
            rows = rows,
            cells = (0 until rows).flatMap { row ->
                (0 until columns).map { column ->
                    model.predictDbm(PlanPoint((column + HALF) / columns, (row + HALF) / rows).distanceTo(candidate, survey.aspectRatio))
                }
            },
        )
        return PlacementSimulation(
            router = candidate,
            model = model,
            heatmap = heatmap,
            coverage = Coverage.of(survey.points.map { model.predictDbm(it.position.distanceTo(candidate, survey.aspectRatio)) }),
            measured = Coverage.of(survey.points.map { it.rssiDbm }),
        )
    }

    /** Least squares fit of `rssi = reference - 10 · n · log10(d / d0)`; `n` is kept to a plausible range. */
    fun fit(survey: SiteSurvey): PathLossModel? {
        val router = survey.router ?: return null
        if (survey.points.size < MIN_POINTS) return null
        val xs = survey.points.map {
            DECIBEL *
                log10(
                    maxOf(it.position.distanceTo(router, survey.aspectRatio).toDouble(), PathLossModel.MIN_DISTANCE) /
                        PathLossModel.REFERENCE_DISTANCE,
                )
        }
        val ys = survey.points.map { it.rssiDbm.toDouble() }
        val meanX = xs.average()
        val meanY = ys.average()
        val varianceX = xs.sumOf { (it - meanX) * (it - meanX) }
        val exponent = if (varianceX < MIN_VARIANCE) {
            DEFAULT_EXPONENT
        } else {
            (-xs.indices.sumOf { (xs[it] - meanX) * (ys[it] - meanY) } / varianceX).coerceIn(MIN_EXPONENT, MAX_EXPONENT)
        }
        return PathLossModel(referenceDbm = meanY + exponent * meanX, exponent = exponent)
    }

    companion object {
        const val MIN_POINTS = 3
        private const val DECIBEL = 10.0
        private const val HALF = 0.5f
        private const val MIN_VARIANCE = 1e-6
        private const val DEFAULT_EXPONENT = 3.0
        private const val MIN_EXPONENT = 1.6
        private const val MAX_EXPONENT = 6.0
    }
}

/**
 * The best spot for the router among a grid over the floor plan: the one that brings the most surveyed
 * spots up to call quality (-67 dBm), then browsing quality, then the strongest weakest spot.
 */
class SuggestRouterSpotUseCase(private val simulate: SimulateRouterPlacementUseCase) {
    operator fun invoke(survey: SiteSurvey): PlanPoint? {
        val model = simulate.fit(survey) ?: return null
        val candidates = (0 until GRID).flatMap { row ->
            (0 until GRID).map { column ->
                PlanPoint(
                    (column + HALF) / GRID,
                    (row + HALF) / GRID,
                )
            }
        }
        return candidates.maxWithOrNull(
            compareBy<PlanPoint> { candidate -> coverage(survey, model, candidate).callsReady }
                .thenBy { candidate -> coverage(survey, model, candidate).browsingReady }
                .thenBy { candidate -> survey.points.minOf { model.predictDbm(it.position.distanceTo(candidate, survey.aspectRatio)) } }
                // Ties go to the spot nearest the current one: the least work to move the router.
                .thenBy { candidate -> survey.router?.let { -it.distanceTo(candidate, survey.aspectRatio) } ?: 0f },
        )
    }

    private fun coverage(survey: SiteSurvey, model: PathLossModel, candidate: PlanPoint) =
        Coverage.of(survey.points.map { model.predictDbm(it.position.distanceTo(candidate, survey.aspectRatio)) })

    private companion object {
        const val GRID = 15
        const val HALF = 0.5f
    }
}
