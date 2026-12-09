package org.neteinstein.wifidoctor.core.domain.repository

import kotlinx.coroutines.flow.Flow
import org.neteinstein.wifidoctor.core.model.ScanRequestResult
import org.neteinstein.wifidoctor.core.model.WifiScanState

/** Source of truth for nearby access points. */
interface WifiScanRepository {
    /** Hot stream of the latest scan results; emits whenever the OS delivers new results. */
    val scanState: Flow<WifiScanState>

    /** Asks the OS to perform a fresh scan. Results arrive asynchronously through [scanState]. */
    suspend fun requestScan(): ScanRequestResult

    /**
     * Whether Android limits this app to 4 scans every 2 minutes (the default). Users can turn the
     * limit off under Developer options, "Wi-Fi scan throttling".
     */
    fun isScanThrottleEnabled(): Boolean
}
