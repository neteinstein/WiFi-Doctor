package org.neteinstein.wifidoctor.core.domain.usecase

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import org.neteinstein.wifidoctor.core.domain.repository.WifiRangingRepository
import org.neteinstein.wifidoctor.core.model.RangeMeasurement
import org.neteinstein.wifidoctor.core.model.RangingState

/**
 * Measures the distance to the access point [bssid] every [INTERVAL_MILLIS] while collected, when
 * both the phone and the access point support Wi-Fi RTT ([supportedByAccessPoint] comes from its
 * scan result). Single measurements wobble by a metre or so, so the last [SMOOTHING] are averaged.
 */
class ObserveRangingUseCase(private val repository: WifiRangingRepository) {
    operator fun invoke(bssid: String, supportedByAccessPoint: Boolean): Flow<RangingState> = flow {
        if (!supportedByAccessPoint || !repository.isRangingAvailable()) {
            emit(RangingState.Unsupported)
            return@flow
        }
        if (!repository.hasRangingPermission()) {
            emit(RangingState.NeedsPermission)
            return@flow
        }
        emit(RangingState.Measuring(null))
        var recent = emptyList<RangeMeasurement>()
        var misses = 0
        while (true) {
            val measurement = repository.range(bssid)
            if (measurement != null) {
                recent = (recent + measurement).takeLast(SMOOTHING)
                misses = 0
            } else if (++misses >= MAX_MISSES) {
                recent = emptyList()
            }
            emit(RangingState.Measuring(recent.average()))
            delay(INTERVAL_MILLIS)
        }
    }

    private fun List<RangeMeasurement>.average(): RangeMeasurement? = lastOrNull()?.copy(
        distanceMeters = map { it.distanceMeters }.average(),
        errorMeters = map { it.errorMeters }.average(),
    )

    companion object {
        const val INTERVAL_MILLIS = 1_000L
        const val SMOOTHING = 3

        /** After this many unanswered requests in a row the old distance is no longer shown. */
        const val MAX_MISSES = 5
    }
}
