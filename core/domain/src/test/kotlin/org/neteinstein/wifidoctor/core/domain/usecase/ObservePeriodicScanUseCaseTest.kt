package org.neteinstein.wifidoctor.core.domain.usecase

import app.cash.turbine.test
import kotlin.test.assertEquals
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.neteinstein.wifidoctor.core.model.ScanRequestResult
import org.neteinstein.wifidoctor.core.model.UserPreferences
import org.neteinstein.wifidoctor.core.testing.FakeUserPreferencesRepository
import org.neteinstein.wifidoctor.core.testing.FakeWifiScanRepository

@OptIn(ExperimentalCoroutinesApi::class)
class ObservePeriodicScanUseCaseTest {
    private val scanRepository = FakeWifiScanRepository()

    @Test
    fun `scans immediately and then periodically when auto scan is enabled`() = runTest {
        val useCase = ObservePeriodicScanUseCase(FakeUserPreferencesRepository(), scanRepository)

        useCase(intervalMillis = 1_000).test {
            assertEquals(ScanRequestResult.STARTED, awaitItem())
            advanceTimeBy(1_001)
            assertEquals(ScanRequestResult.STARTED, awaitItem())
            advanceTimeBy(1_000)
            awaitItem()
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(3, scanRepository.scanRequests)
    }

    @Test
    fun `scans only once when auto scan is disabled and resumes when re-enabled`() = runTest {
        val preferences = FakeUserPreferencesRepository(UserPreferences(autoScanEnabled = false))
        val useCase = ObservePeriodicScanUseCase(preferences, scanRepository)

        useCase(intervalMillis = 1_000).test {
            awaitItem()
            advanceTimeBy(5_000)
            expectNoEvents()

            preferences.setAutoScan(true)
            awaitItem()
            advanceTimeBy(1_001)
            awaitItem()
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(3, scanRepository.scanRequests)
    }
}
