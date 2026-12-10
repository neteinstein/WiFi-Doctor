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
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.neteinstein.wifidoctor.core.data.mapper.ScanResultMapper
import org.neteinstein.wifidoctor.core.data.source.WifiScanDataSource
import org.neteinstein.wifidoctor.core.domain.repository.WifiScanRepository
import org.neteinstein.wifidoctor.core.domain.time.TimeProvider
import org.neteinstein.wifidoctor.core.model.ScanRequestResult
import org.neteinstein.wifidoctor.core.model.ScanSample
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

    /**
     * The last few scans, oldest first. In memory only, and kept while nobody collects, so coming back to
     * the app does not throw away what was measured a moment ago.
     */
    private val recentScans = MutableStateFlow(emptyList<ScanSample>())

    private val scans = dataSource.scanResults
        .map { results ->
            val now = timeProvider.currentTimeMillis()
            val networks = results.mapNotNull { mapper.map(it, now) }.distinctBy(WifiNetwork::bssid)
            ScanSample(timeMillis = networks.maxOfOrNull { it.lastSeenMillis } ?: now, networks = networks)
        }
        .onEach {
            scanTimeoutJob?.cancel()
            scanInProgress.value = false
        }
        .map { scan -> recentScans.updateAndGet { it.record(scan) } }

    /** Shared so every screen reuses a single OS callback registration. */
    override val scanState: StateFlow<WifiScanState> = combine(
        scans,
        scanInProgress,
        dataSource.wifiEnabled,
    ) { recent, scanning, wifiEnabled ->
        val latest = recent.last()
        WifiScanState(
            networks = latest.networks,
            lastUpdatedMillis = latest.timeMillis,
            isScanning = scanning,
            isWifiEnabled = wifiEnabled,
            supportedBands = supportedBands,
            recentScans = recent,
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

    /**
     * Android hands out its cached results again when a scan is throttled or another app asks for them:
     * that is the same measurement, so it replaces the last entry instead of counting as a new scan.
     */
    private fun List<ScanSample>.record(scan: ScanSample): List<ScanSample> {
        val last = lastOrNull()
        val isSameScan = last != null && scan.timeMillis - last.timeMillis < NEW_SCAN_MIN_GAP_MILLIS
        return ((if (isSameScan) dropLast(1) else this) + scan).takeLast(WifiScanState.MAX_RECENT_SCANS)
    }

    internal companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L

        /** A scan normally completes in 2-4 s; never leave the UI spinning if results never arrive. */
        const val SCAN_TIMEOUT_MILLIS = 15_000L

        /** Results less than this much newer than the last ones are the same scan read twice. */
        const val NEW_SCAN_MIN_GAP_MILLIS = 1_000L
    }
}
