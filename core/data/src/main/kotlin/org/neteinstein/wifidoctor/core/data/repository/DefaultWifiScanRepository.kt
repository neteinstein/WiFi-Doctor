package org.neteinstein.wifidoctor.core.data.repository

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.neteinstein.wifidoctor.core.data.mapper.ScanResultMapper
import org.neteinstein.wifidoctor.core.data.source.WifiScanDataSource
import org.neteinstein.wifidoctor.core.domain.repository.WifiScanRepository
import org.neteinstein.wifidoctor.core.domain.time.TimeProvider
import org.neteinstein.wifidoctor.core.model.ScanRequestResult
import org.neteinstein.wifidoctor.core.model.WifiNetwork
import org.neteinstein.wifidoctor.core.model.WifiScanState

internal class DefaultWifiScanRepository(
    private val dataSource: WifiScanDataSource,
    private val mapper: ScanResultMapper,
    private val timeProvider: TimeProvider,
    private val applicationScope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher,
) : WifiScanRepository {
    private val scanInProgress = MutableStateFlow(false)
    private val supportedBands by lazy { dataSource.supportedBands() }
    private var scanTimeoutJob: Job? = null

    private val networks = dataSource.scanResults
        .map { results ->
            val now = timeProvider.currentTimeMillis()
            val networks = results.mapNotNull { mapper.map(it, now) }.distinctBy(WifiNetwork::bssid)
            ScanSnapshot(networks = networks, updatedAtMillis = networks.maxOfOrNull { it.lastSeenMillis } ?: now)
        }
        .onEach {
            scanTimeoutJob?.cancel()
            scanInProgress.value = false
        }

    /** Shared so every screen reuses a single OS callback registration. */
    override val scanState: StateFlow<WifiScanState> = combine(
        networks,
        scanInProgress,
        dataSource.wifiEnabled,
    ) { snapshot, scanning, wifiEnabled ->
        WifiScanState(
            networks = snapshot.networks,
            lastUpdatedMillis = snapshot.updatedAtMillis,
            isScanning = scanning,
            isWifiEnabled = wifiEnabled,
            supportedBands = supportedBands,
        )
    }.stateIn(applicationScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), WifiScanState())

    override suspend fun requestScan(): ScanRequestResult = withContext(ioDispatcher) {
        when {
            !dataSource.hasScanPermission() -> ScanRequestResult.PERMISSION_DENIED

            !dataSource.isLocationEnabled() -> ScanRequestResult.LOCATION_DISABLED

            !dataSource.canScan() -> ScanRequestResult.WIFI_DISABLED

            !dataSource.startScan() -> ScanRequestResult.THROTTLED

            else -> {
                scanInProgress.value = true
                scanTimeoutJob?.cancel()
                scanTimeoutJob = applicationScope.launch {
                    delay(SCAN_TIMEOUT_MILLIS)
                    scanInProgress.value = false
                }
                ScanRequestResult.STARTED
            }
        }
    }

    override fun isScanThrottleEnabled(): Boolean = dataSource.isScanThrottleEnabled()

    private data class ScanSnapshot(val networks: List<WifiNetwork>, val updatedAtMillis: Long)

    internal companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L

        /** A scan normally completes in 2-4 s; never leave the UI spinning if results never arrive. */
        const val SCAN_TIMEOUT_MILLIS = 15_000L
    }
}
