package org.neteinstein.wifidoctor.core.domain.usecase

import app.cash.turbine.test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.neteinstein.wifidoctor.core.model.NetworkKey
import org.neteinstein.wifidoctor.core.model.OptimizationTip
import org.neteinstein.wifidoctor.core.model.WifiSecurity
import org.neteinstein.wifidoctor.core.testing.FakeOwnedNetworksRepository
import org.neteinstein.wifidoctor.core.testing.FakeWifiScanRepository
import org.neteinstein.wifidoctor.core.testing.testNetwork

class OwnedNetworksUseCasesTest {
    private val ownedRepository = FakeOwnedNetworksRepository()
    private val scanRepository = FakeWifiScanRepository()

    @Test
    fun `marking a network as owned and back is observed`() = runTest {
        ObserveOwnedNetworksUseCase(ownedRepository)().test {
            assertTrue(awaitItem().isEmpty)
            SetNetworkOwnedUseCase(ownedRepository)(NetworkKey.Ssid("Home"), owned = true)
            assertEquals(setOf(NetworkKey.Ssid("Home")), awaitItem().keys)
            SetNetworkOwnedUseCase(ownedRepository)(NetworkKey.Ssid("Home"), owned = false)
            assertTrue(awaitItem().isEmpty)
        }
    }

    @Test
    fun `the report follows both scans and ownership`() = runTest {
        val useCase = ObserveOptimizationReportUseCase(
            ObserveScanStateUseCase(scanRepository),
            ObserveOwnedNetworksUseCase(ownedRepository),
            GetOptimizationReportUseCase(),
        )
        scanRepository.emitNetworks(listOf(testNetwork(bssid = "home", ssid = "Home", channel = 1, security = WifiSecurity.OPEN)))

        useCase().test {
            assertFalse(awaitItem().hasOwnedNetworks)
            ownedRepository.setOwned(NetworkKey.Ssid("Home"), owned = true)
            val report = awaitItem()
            assertTrue(report.hasOwnedNetworks)
            assertIs<OptimizationTip.ImproveSecurity>(report.tips.first())
        }
    }
}
