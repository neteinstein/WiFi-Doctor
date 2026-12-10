package org.neteinstein.wifidoctor.core.domain.usecase

import app.cash.turbine.test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.neteinstein.wifidoctor.core.model.ScanRequestResult
import org.neteinstein.wifidoctor.core.model.ThemeMode
import org.neteinstein.wifidoctor.core.model.UserPreferences
import org.neteinstein.wifidoctor.core.model.WifiBand
import org.neteinstein.wifidoctor.core.model.WifiScanState
import org.neteinstein.wifidoctor.core.testing.FakeConnectionRepository
import org.neteinstein.wifidoctor.core.testing.FakeUserPreferencesRepository
import org.neteinstein.wifidoctor.core.testing.FakeWifiScanRepository
import org.neteinstein.wifidoctor.core.testing.testConnectedNetwork
import org.neteinstein.wifidoctor.core.testing.testNetwork

class UseCasesTest {
    private val scanRepository = FakeWifiScanRepository()

    @Test
    fun `observe scan state sorts networks by signal then name`() = runTest {
        scanRepository.emitNetworks(
            listOf(
                testNetwork(bssid = "a", ssid = "Zed", rssiDbm = -70),
                testNetwork(bssid = "b", ssid = "Alpha", rssiDbm = -40),
                testNetwork(bssid = "c", ssid = "Beta", rssiDbm = -70),
            ),
        )

        val state = ObserveScanStateUseCase(scanRepository)().first()

        assertEquals(listOf("b", "c", "a"), state.networks.map { it.bssid })
    }

    @Test
    fun `request scan delegates to the repository`() = runTest {
        scanRepository.nextScanResult = ScanRequestResult.THROTTLED

        assertEquals(ScanRequestResult.THROTTLED, RequestScanUseCase(scanRepository)())
        assertEquals(1, scanRepository.scanRequests)
    }

    @Test
    fun `observe connected network drops duplicates`() = runTest {
        val repository = FakeConnectionRepository()
        ObserveConnectedNetworkUseCase(repository)().test {
            assertNull(awaitItem())
            repository.connectedNetwork.value = testConnectedNetwork()
            assertEquals("Home", awaitItem()?.ssid)
            repository.connectedNetwork.value = null
            assertNull(awaitItem())
        }
    }

    @Test
    fun `observe band occupancies computes every band`() = runTest {
        scanRepository.emitNetworks(listOf(testNetwork(channel = 36, band = WifiBand.GHZ_5)))

        val result = ObserveBandOccupanciesUseCase(ObserveScanStateUseCase(scanRepository), CalculateBandOccupancyUseCase())().first()

        assertEquals(WifiBand.entries.toSet(), result.keys)
        assertEquals(1, result.getValue(WifiBand.GHZ_5).networkCount)
        assertEquals(0, result.getValue(WifiBand.GHZ_6).networkCount)
    }

    @Test
    fun `observe network returns the network with its neighbours`() = runTest {
        scanRepository.emitNetworks(
            listOf(
                testNetwork(bssid = "target", channel = 6, rssiDbm = -50),
                testNetwork(bssid = "overlap-weak", channel = 4, rssiDbm = -80),
                testNetwork(bssid = "overlap-strong", channel = 8, rssiDbm = -45),
                testNetwork(bssid = "far", channel = 11),
                testNetwork(bssid = "other-band", channel = 36, band = WifiBand.GHZ_5),
            ),
        )

        ObserveNetworkUseCase(scanRepository)("TARGET").test {
            val details = awaitItem()!!
            assertEquals("target", details.network.bssid)
            assertEquals(4, details.bandNetworks.size)
            assertEquals(listOf("overlap-strong", "overlap-weak"), details.overlappingNetworks.map { it.bssid })
            // All are called "Home": the router's other access points, strongest first, on any band.
            assertEquals(listOf("overlap-strong", "far", "other-band", "overlap-weak"), details.sameNameNetworks.map { it.bssid })

            scanRepository.scanState.value = WifiScanState(lastUpdatedMillis = 2)
            assertNull(awaitItem())
        }
    }

    @Test
    fun `hidden networks share their empty name with no one`() = runTest {
        scanRepository.emitNetworks(listOf(testNetwork(bssid = "a", ssid = ""), testNetwork(bssid = "b", ssid = "")))

        assertEquals(emptyList(), ObserveNetworkUseCase(scanRepository)("a").first()!!.sameNameNetworks)
    }

    @Test
    fun `user preference use cases read and write through the repository`() = runTest {
        val repository = FakeUserPreferencesRepository()

        SetThemeModeUseCase(repository)(ThemeMode.DARK)
        SetDynamicColorUseCase(repository)(true)
        SetAutoScanUseCase(repository)(false)
        SetPingPausedUseCase(repository)(true)

        assertEquals(
            UserPreferences(themeMode = ThemeMode.DARK, useDynamicColor = true, autoScanEnabled = false, pingPaused = true),
            ObserveUserPreferencesUseCase(repository)().first(),
        )
    }
}
