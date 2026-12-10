package org.neteinstein.wifidoctor.core.data.repository

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.neteinstein.wifidoctor.core.data.mapper.ScanResultMapper
import org.neteinstein.wifidoctor.core.domain.time.TimeProvider
import org.neteinstein.wifidoctor.core.model.ScanRequestResult
import org.neteinstein.wifidoctor.core.model.WifiBand
import org.neteinstein.wifidoctor.core.model.WifiScanState

@OptIn(ExperimentalCoroutinesApi::class)
class DefaultWifiScanRepositoryTest {
    private val dataSource = FakeWifiScanDataSource()
    private var now = NOW

    private fun TestScope.repository() = DefaultWifiScanRepository(
        dataSource = dataSource,
        mapper = ScanResultMapper(),
        timeProvider = TimeProvider { now },
        applicationScope = backgroundScope,
        ioDispatcher = UnconfinedTestDispatcher(testScheduler),
    )

    /** Creates the repository and keeps a collector alive so the shared state is hot. */
    private fun TestScope.activeRepository(): DefaultWifiScanRepository = repository().also { it.scanState.launchIn(backgroundScope) }

    @Test
    fun `maps and deduplicates scan results`() = runTest(UnconfinedTestDispatcher()) {
        dataSource.bands = setOf(WifiBand.GHZ_2_4, WifiBand.GHZ_5)
        val repository = activeRepository()

        dataSource.scanResults.value = listOf(
            rawScanResult(bssid = "a", ageMillis = 2_000),
            rawScanResult(bssid = "A"),
            rawScanResult(bssid = "b", frequencyMhz = 5180, ageMillis = 500),
            rawScanResult(bssid = "c", frequencyMhz = 60_000),
        )

        val state = repository.scanState.value
        assertEquals(listOf("a", "b"), state.networks.map { it.bssid })
        assertEquals(NOW - 500, state.lastUpdatedMillis)
        assertEquals(setOf(WifiBand.GHZ_2_4, WifiBand.GHZ_5), state.supportedBands)
        assertTrue(state.hasResults)
    }

    @Test
    fun `empty results are stamped with the current time and track the radio state`() = runTest(UnconfinedTestDispatcher()) {
        val repository = activeRepository()

        dataSource.wifiEnabled.value = false

        val state = repository.scanState.value
        assertEquals(NOW, state.lastUpdatedMillis)
        assertTrue(state.networks.isEmpty())
        assertFalse(state.isWifiEnabled)
    }

    @Test
    fun `remembers the last few scans, oldest first`() = runTest(UnconfinedTestDispatcher()) {
        val repository = activeRepository()

        val levels = (1..WifiScanState.MAX_RECENT_SCANS + 2).map { -40 - it }
        levels.forEach { level ->
            now += SCAN_INTERVAL_MILLIS
            dataSource.scanResults.value = listOf(rawScanResult(levelDbm = level))
        }

        val state = repository.scanState.value
        assertEquals(levels.takeLast(WifiScanState.MAX_RECENT_SCANS), state.recentScans.map { it.networks.single().rssiDbm })
        assertEquals(state.networks, state.recentScans.last().networks)
        assertEquals(state.lastUpdatedMillis, state.recentScans.last().timeMillis)
        assertEquals(now - SCAN_INTERVAL_MILLIS, state.recentScans[state.recentScans.lastIndex - 1].timeMillis)
    }

    @Test
    fun `the same results read again are not a new scan`() = runTest(UnconfinedTestDispatcher()) {
        val repository = activeRepository()
        now += SCAN_INTERVAL_MILLIS
        dataSource.scanResults.value = listOf(rawScanResult(levelDbm = -50))
        now += SCAN_INTERVAL_MILLIS
        dataSource.scanResults.value = listOf(rawScanResult(levelDbm = -52))
        val scans = repository.scanState.value.recentScans.size

        // A throttled scan: Android hands out the cached results again, now half a second older.
        now += 500
        dataSource.scanResults.value = listOf(rawScanResult(levelDbm = -52, ageMillis = 500))

        val state = repository.scanState.value
        assertEquals(scans, state.recentScans.size)
        assertEquals(listOf(-50, -52), state.recentScans.takeLast(2).map { it.networks.single().rssiDbm })
        assertEquals(now - 500, state.lastUpdatedMillis)
    }

    @Test
    fun `scans are remembered while nobody is watching`() = runTest(UnconfinedTestDispatcher()) {
        val repository = repository()
        val watching = repository.scanState.launchIn(backgroundScope)
        now += SCAN_INTERVAL_MILLIS
        dataSource.scanResults.value = listOf(rawScanResult(levelDbm = -50))

        // The app goes to the background long enough for the OS callback to be released, then comes back.
        watching.cancel()
        advanceTimeBy(DefaultWifiScanRepository.STOP_TIMEOUT_MILLIS + 1)
        repository.scanState.launchIn(backgroundScope)
        now += SCAN_INTERVAL_MILLIS
        dataSource.scanResults.value = listOf(rawScanResult(levelDbm = -52))

        assertEquals(listOf(-50, -52), repository.scanState.value.recentScans.takeLast(2).map { it.networks.single().rssiDbm })
    }

    @Test
    fun `request scan reports why a scan could not start`() = runTest(UnconfinedTestDispatcher()) {
        val repository = activeRepository()

        dataSource.permissionGranted = false
        assertEquals(ScanRequestResult.PERMISSION_DENIED, repository.requestScan())

        dataSource.permissionGranted = true
        dataSource.locationEnabled = false
        assertEquals(ScanRequestResult.LOCATION_DISABLED, repository.requestScan())

        dataSource.locationEnabled = true
        dataSource.scanningPossible = false
        assertEquals(ScanRequestResult.WIFI_DISABLED, repository.requestScan())

        dataSource.scanningPossible = true
        dataSource.startScanAccepted = false
        assertEquals(ScanRequestResult.THROTTLED, repository.requestScan())
        assertEquals(1, dataSource.startScanCalls)
        assertFalse(repository.scanState.value.isScanning)
    }

    @Test
    fun `reports whether scans are throttled`() = runTest(UnconfinedTestDispatcher()) {
        val repository = activeRepository()

        assertTrue(repository.isScanThrottleEnabled())
        dataSource.scanThrottleEnabled = false
        assertFalse(repository.isScanThrottleEnabled())
    }

    @Test
    fun `scanning flag is cleared when new results arrive`() = runTest(UnconfinedTestDispatcher()) {
        val repository = activeRepository()

        assertEquals(ScanRequestResult.STARTED, repository.requestScan())
        assertTrue(repository.scanState.value.isScanning)

        dataSource.scanResults.value = listOf(rawScanResult(levelDbm = -40))

        val state = repository.scanState.value
        assertFalse(state.isScanning)
        assertEquals(-40, state.networks.single().rssiDbm)
    }

    @Test
    fun `scanning flag times out when results never arrive`() = runTest(UnconfinedTestDispatcher()) {
        val repository = activeRepository()

        repository.requestScan()
        advanceTimeBy(DefaultWifiScanRepository.SCAN_TIMEOUT_MILLIS - 1)
        assertTrue(repository.scanState.value.isScanning)

        advanceTimeBy(2)
        assertFalse(repository.scanState.value.isScanning)
    }

    private companion object {
        const val NOW = 100_000L
        const val SCAN_INTERVAL_MILLIS = 40_000L
    }
}
