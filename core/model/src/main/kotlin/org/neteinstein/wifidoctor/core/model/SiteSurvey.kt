package org.neteinstein.wifidoctor.core.model

import kotlin.math.log10
import kotlin.math.sqrt

/** A spot on the floor plan, as fractions of its width ([x]) and height ([y]), `0f..1f`. */
data class PlanPoint(val x: Float, val y: Float) {
    /** Distance to [other] in plan widths, for a plan [aspectRatio] (width / height) times wider than tall. */
    fun distanceTo(other: PlanPoint, aspectRatio: Float): Float {
        val dx = x - other.x
        val dy = (y - other.y) / aspectRatio
        return sqrt(dx * dx + dy * dy)
    }
}

/** The signal of the surveyed network measured at one spot. */
data class SurveyPoint(val position: PlanPoint, val rssiDbm: Int, val snrDb: Int, val timeMillis: Long)

/**
 * A walk-through of a home: the user marks where they stand on a floor plan, and the signal there is
 * recorded. Kept in memory only, while the app runs.
 *
 * @property floorPlanUri the picture the user chose as a floor plan, or `null` for a plain grid.
 * @property aspectRatio the plan's width over its height.
 * @property router where the user says the router stands.
 */
data class SiteSurvey(
    val ssid: String? = null,
    val bssid: String? = null,
    val floorPlanUri: String? = null,
    val aspectRatio: Float = DEFAULT_ASPECT_RATIO,
    val router: PlanPoint? = null,
    val points: List<SurveyPoint> = emptyList(),
) {
    val isEmpty: Boolean get() = points.isEmpty() && router == null

    companion object {
        const val DEFAULT_ASPECT_RATIO = 0.75f
    }
}

/**
 * Signal (dBm) over a grid laid on the floor plan, row by row; `null` where there is no measurement
 * close enough to say.
 */
data class Heatmap(val columns: Int, val rows: Int, val cells: List<Int?>) {
    init {
        require(cells.size == columns * rows) { "expected ${columns * rows} cells, got ${cells.size}" }
    }

    operator fun get(column: Int, row: Int): Int? = cells[row * columns + column]

    /** Centre of a cell, in plan coordinates. */
    fun centerOf(column: Int, row: Int): PlanPoint = PlanPoint((column + HALF) / columns, (row + HALF) / rows)

    private companion object {
        const val HALF = 0.5f
    }
}

/** How many spots are good enough for calls and video, and for browsing. */
data class Coverage(val spots: Int, val callsReady: Int, val browsingReady: Int) {
    val callsShare: Float get() = if (spots == 0) 0f else callsReady.toFloat() / spots

    val browsingShare: Float get() = if (spots == 0) 0f else browsingReady.toFloat() / spots

    companion object {
        fun of(rssiValues: List<Int>): Coverage = Coverage(
            spots = rssiValues.size,
            callsReady = rssiValues.count { it >= WifiActivity.CALLS_AND_VIDEO.minimumRssiDbm },
            browsingReady = rssiValues.count { it >= WifiActivity.BROWSING.minimumRssiDbm },
        )
    }
}

/**
 * Log-distance path loss, `rssi = referenceDbm - 10 · exponent · log10(distance / reference distance)`,
 * fitted to the survey: [exponent] is about 2 in open space and 3 to 5 through walls and floors.
 * Distances are in plan widths, so it predicts nothing about absolute metres.
 */
data class PathLossModel(val referenceDbm: Double, val exponent: Double) {
    fun predictDbm(distance: Float): Int {
        val d = maxOf(distance.toDouble(), MIN_DISTANCE) / REFERENCE_DISTANCE
        return (referenceDbm - DECIBEL * exponent * log10(d)).toInt().coerceIn(SignalStrength.MIN_DISPLAY_DBM, MAX_PREDICTED_DBM)
    }

    companion object {
        /** A tenth of the plan's width away from the router: the reference distance. */
        const val REFERENCE_DISTANCE = 0.1

        /** Closer than this, the prediction stops climbing. */
        const val MIN_DISTANCE = 0.02
        private const val DECIBEL = 10.0
        private const val MAX_PREDICTED_DBM = -25
    }
}

/**
 * What the signal would look like with the router moved to [router], from [model] fitted on the
 * survey: [coverage] at the surveyed spots, compared with [measured] (the real readings there).
 */
data class PlacementSimulation(
    val router: PlanPoint,
    val model: PathLossModel,
    val heatmap: Heatmap,
    val coverage: Coverage,
    val measured: Coverage,
)
