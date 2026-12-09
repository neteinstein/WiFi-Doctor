package com.neteinstein.wifidoctor.core.domain.repository

import com.neteinstein.wifidoctor.core.model.ScanRequestResult
import com.neteinstein.wifidoctor.core.model.WifiScanState
import kotlinx.coroutines.flow.Flow

/** Source of truth for nearby access points. */
interface WifiScanRepository {
    /** Hot stream of the latest scan results; emits whenever the OS delivers new results. */
    val scanState: Flow<WifiScanState>

    /** Asks the OS to perform a fresh scan. Results arrive asynchronously through [scanState]. */
    suspend fun requestScan(): ScanRequestResult
}
