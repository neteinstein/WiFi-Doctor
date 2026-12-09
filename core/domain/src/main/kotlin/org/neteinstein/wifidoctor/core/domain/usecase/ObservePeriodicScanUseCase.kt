package org.neteinstein.wifidoctor.core.domain.usecase

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.transformLatest
import org.neteinstein.wifidoctor.core.domain.repository.UserPreferencesRepository
import org.neteinstein.wifidoctor.core.domain.repository.WifiScanRepository
import org.neteinstein.wifidoctor.core.model.ScanRequestResult

/**
 * While collected, requests a scan immediately and then every [intervalMillis] if the user enabled
 * auto-scan. Collect it only while a screen is visible: Android heavily throttles background scans.
 */
class ObservePeriodicScanUseCase(
    private val preferencesRepository: UserPreferencesRepository,
    private val scanRepository: WifiScanRepository,
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    operator fun invoke(intervalMillis: Long = DEFAULT_INTERVAL_MILLIS): Flow<ScanRequestResult> = preferencesRepository.preferences
        .map { it.autoScanEnabled }
        .distinctUntilChanged()
        .transformLatest { autoScanEnabled ->
            emit(scanRepository.requestScan())
            while (autoScanEnabled) {
                delay(intervalMillis)
                emit(scanRepository.requestScan())
            }
        }

    companion object {
        /** Android allows 4 foreground scans per 2 minutes; this leaves room for manual refreshes. */
        const val DEFAULT_INTERVAL_MILLIS = 40_000L
    }
}
