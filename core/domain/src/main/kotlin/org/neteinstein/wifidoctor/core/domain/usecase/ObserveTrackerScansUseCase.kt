package org.neteinstein.wifidoctor.core.domain.usecase

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.transformLatest
import org.neteinstein.wifidoctor.core.domain.repository.ConnectionRepository
import org.neteinstein.wifidoctor.core.domain.repository.WifiScanRepository
import org.neteinstein.wifidoctor.core.model.TrackingMode

/**
 * While collected, keeps fresh readings of the tracked access point ([bssid]) coming and says how
 * often they will: no scans while connected to it (the connection reports its signal), back-to-back
 * scans when the user turned scan throttling off, one every 30 seconds otherwise. Collect it only
 * while the tracker is on screen.
 */
class ObserveTrackerScansUseCase(private val scanRepository: WifiScanRepository, private val connectionRepository: ConnectionRepository) {
    @OptIn(ExperimentalCoroutinesApi::class)
    operator fun invoke(bssid: String): Flow<TrackingMode> = connectionRepository.connectedNetwork
        .map { it?.bssid?.equals(bssid, ignoreCase = true) == true }
        .distinctUntilChanged()
        .transformLatest { connected ->
            val mode = when {
                connected -> TrackingMode.CONNECTED
                scanRepository.isScanThrottleEnabled() -> TrackingMode.THROTTLED_SCANS
                else -> TrackingMode.FAST_SCANS
            }
            emit(mode)
            val interval = mode.scanIntervalMillis ?: awaitCancellation()
            while (true) {
                scanRepository.requestScan()
                delay(interval)
            }
        }
}
