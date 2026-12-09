package org.neteinstein.wifidoctor.core.domain.usecase

import app.cash.turbine.test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.neteinstein.wifidoctor.core.domain.time.TimeProvider
import org.neteinstein.wifidoctor.core.model.SignalReading
import org.neteinstein.wifidoctor.core.model.SignalTrack
import org.neteinstein.wifidoctor.core.model.TrackingMode
import org.neteinstein.wifidoctor.core.testing.FakeConnectionRepository
import org.neteinstein.wifidoctor.core.testing.FakeWifiScanRepository
import org.neteinstein.wifidoctor.core.testing.testConnectedNetwork
import org.neteinstein.wifidoctor.core.testing.testNetwork

@OptIn(ExperimentalCoroutinesApi::class)
class SignalTrackerUseCasesTest {
    private val target = "AA:BB:CC:DD:EE:01"
    private val scanRepository = FakeWifiScanRepository()
    private val connectionRepository = FakeConnectionRepository()

    private fun TestScope.trackSignal() = TrackSignalUseCase(scanRepository, connectionRepository, TimeProvider { currentTime })

    @Test
    fun `each new scan sighting adds a reading, repeats of a cached result do not`() = runTest {
        scanRepository.emitNetworks(listOf(testNetwork(bssid = "aa:bb:cc:dd:ee:01", rssiDbm = -70, lastSeenMillis = 100)))

        trackSignal()(target).test {
            assertEquals(SignalTrack(target), awaitItem())
            with(awaitItem()) {
                assertEquals(listOf(SignalReading(100, -70)), readings)
                assertEquals("Home", ssid)
                assertTrue(isInRange)
            }

            // Ticks and other networks changing do not invent readings.
            advanceTimeBy(5_000)
            scanRepository.emitNetworks(
                listOf(testNetwork(bssid = "aa:bb:cc:dd:ee:01", rssiDbm = -70, lastSeenMillis = 100), testNetwork(bssid = "other")),
            )
            expectNoEvents()

            scanRepository.emitNetworks(listOf(testNetwork(bssid = "aa:bb:cc:dd:ee:01", rssiDbm = -58, lastSeenMillis = 30_100)))
            with(awaitItem()) {
                assertEquals(listOf(-70, -58), readings.map { it.rssiDbm })
                assertEquals(-58, peakDbm)
            }
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `out of range keeps the history and the last known details`() = runTest {
        scanRepository.emitNetworks(listOf(testNetwork(bssid = "aa:bb:cc:dd:ee:01", rssiDbm = -80, lastSeenMillis = 100)))

        trackSignal()(target).test {
            skipItems(2)
            scanRepository.emitNetworks(listOf(testNetwork(bssid = "other")))
            with(awaitItem()) {
                assertFalse(isInRange)
                assertEquals("Home", ssid)
                assertEquals(listOf(-80), readings.map { it.rssiDbm })
            }
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `while connected to it, the connection is sampled every second`() = runTest {
        scanRepository.emitNetworks(listOf(testNetwork(bssid = "aa:bb:cc:dd:ee:01", rssiDbm = -70, lastSeenMillis = 100)))
        connectionRepository.connectedNetwork.value = testConnectedNetwork(bssid = "aa:bb:cc:dd:ee:01", rssiDbm = -52)

        trackSignal()(target).test {
            skipItems(1)
            with(awaitItem()) {
                // The connection wins over the older scan result.
                assertEquals(listOf(-52), readings.map { it.rssiDbm })
                assertEquals(-52, connected?.rssiDbm)
            }

            connectionRepository.connectedNetwork.value = testConnectedNetwork(bssid = "aa:bb:cc:dd:ee:01", rssiDbm = -45)
            assertEquals(listOf(-52), awaitItem().readings.map { it.rssiDbm }, "a signal change waits for the next tick")

            advanceTimeBy(TrackSignalUseCase.LIVE_INTERVAL_MILLIS)
            runCurrent()
            with(awaitItem()) {
                assertEquals(listOf(-52, -45), readings.map { it.rssiDbm })
                assertEquals(TrackSignalUseCase.LIVE_INTERVAL_MILLIS, readings.last().timeMillis)
                assertEquals(-45, peakDbm)
            }

            // Disconnected: back to scans, and the scan result already used does not count again.
            connectionRepository.connectedNetwork.value = null
            with(awaitItem()) {
                assertNull(connected)
                assertEquals(2, readings.size)
            }
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `the history is capped`() = runTest {
        connectionRepository.connectedNetwork.value = testConnectedNetwork(bssid = target, rssiDbm = -50)

        trackSignal()(target).test {
            skipItems(2)
            repeat(SignalTrack.MAX_READINGS + 10) {
                advanceTimeBy(TrackSignalUseCase.LIVE_INTERVAL_MILLIS)
                runCurrent()
            }
            assertEquals(SignalTrack.MAX_READINGS, expectMostRecentItem().readings.size)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `scans stop while connected to the access point and follow the throttling setting otherwise`() = runTest {
        val scans = ObserveTrackerScansUseCase(scanRepository, connectionRepository)

        scans(target).test {
            assertEquals(TrackingMode.THROTTLED_SCANS, awaitItem())
            runCurrent()
            assertEquals(1, scanRepository.scanRequests)
            advanceTimeBy(TrackingMode.THROTTLED_SCANS.scanIntervalMillis!! + 1)
            assertEquals(2, scanRepository.scanRequests)

            connectionRepository.connectedNetwork.value = testConnectedNetwork(bssid = target.lowercase())
            assertEquals(TrackingMode.CONNECTED, awaitItem())
            advanceTimeBy(120_000)
            assertEquals(2, scanRepository.scanRequests)

            scanRepository.scanThrottleEnabled = false
            connectionRepository.connectedNetwork.value = testConnectedNetwork(bssid = "somewhere:else")
            assertEquals(TrackingMode.FAST_SCANS, awaitItem())
            runCurrent()
            advanceTimeBy(TrackingMode.FAST_SCANS.scanIntervalMillis!! * 3 + 1)
            assertEquals(6, scanRepository.scanRequests)
            cancelAndIgnoreRemainingEvents()
        }
    }
}
