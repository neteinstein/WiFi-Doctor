package com.neteinstein.wifidoctor.core.domain.usecase

import app.cash.turbine.test
import com.neteinstein.wifidoctor.core.model.ScanRequestResult
import com.neteinstein.wifidoctor.core.model.ThemeMode
import com.neteinstein.wifidoctor.core.model.UserPreferences
import com.neteinstein.wifidoctor.core.model.WifiBand
import com.neteinstein.wifidoctor.core.model.WifiScanState
import com.neteinstein.wifidoctor.core.testing.FakeConnectionRepository
import com.neteinstein.wifidoctor.core.testing.FakeUserPreferencesRepository
import com.neteinstein.wifidoctor.core.testing.FakeWifiScanRepository
import com.neteinstein.wifidoctor.core.testing.testConnectedNetwork
import com.neteinstein.wifidoctor.core.testing.testNetwork
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Test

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

            scanRepository.scanState.value = WifiScanState(lastUpdatedMillis = 2)
            assertNull(awaitItem())
        }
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
