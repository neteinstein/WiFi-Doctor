package org.neteinstein.wifidoctor.core.domain.usecase

import app.cash.turbine.test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.neteinstein.wifidoctor.core.domain.time.TimeProvider
import org.neteinstein.wifidoctor.core.model.BluetoothSighting
import org.neteinstein.wifidoctor.core.model.BluetoothStatus
import org.neteinstein.wifidoctor.core.model.BluetoothTrack
import org.neteinstein.wifidoctor.core.model.NearbyBluetoothDevice
import org.neteinstein.wifidoctor.core.model.RangeMeasurement
import org.neteinstein.wifidoctor.core.model.RangingState
import org.neteinstein.wifidoctor.core.model.SignalReading
import org.neteinstein.wifidoctor.core.testing.FakeBluetoothRepository
import org.neteinstein.wifidoctor.core.testing.FakeWifiRangingRepository

@OptIn(ExperimentalCoroutinesApi::class)
class RadioUseCasesTest {
    private val bluetooth = FakeBluetoothRepository()

    private fun TestScope.sighting(address: String, rssi: Int, name: String? = null, manufacturer: String? = null) =
        BluetoothSighting(address, name, rssi, currentTime, manufacturer)

    @Test
    fun `bluetooth status comes from the repository`() {
        assertEquals(BluetoothStatus.READY, GetBluetoothStatusUseCase(bluetooth)())
        bluetooth.status = BluetoothStatus.NEEDS_PERMISSION
        assertEquals(BluetoothStatus.NEEDS_PERMISSION, GetBluetoothStatusUseCase(bluetooth)())
    }

    @Test
    fun `nearby devices are listed strongest first, keep their name and drop off when silent`() = runTest {
        ObserveBluetoothDevicesUseCase(bluetooth, TimeProvider { currentTime })().test {
            assertEquals(emptyList(), awaitItem())
            bluetooth.sightings.emit(sighting("AA", -70, name = "Buds", manufacturer = "Samsung"))
            bluetooth.sightings.emit(sighting("BB", -50))
            bluetooth.sightings.emit(sighting("AA", -65))
            advanceTimeBy(1_001)
            assertEquals(
                listOf(NearbyBluetoothDevice("BB", null, null, -50, 0), NearbyBluetoothDevice("AA", "Buds", "Samsung", -65, 0)),
                awaitItem(),
            )

            // BB keeps talking, AA goes quiet for longer than the cut-off.
            repeat(31) {
                advanceTimeBy(1_000)
                bluetooth.sightings.emit(sighting("BB", -50))
            }
            advanceTimeBy(1_000)
            val devices = expectMostRecentItem()
            assertEquals(listOf("BB"), devices.map { it.address })
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `a tracked bluetooth device gets one averaged reading per second and goes out of range when silent`() = runTest {
        TrackBluetoothDeviceUseCase(bluetooth, TimeProvider { currentTime })("aa").test {
            assertEquals(BluetoothTrack("aa"), awaitItem())
            bluetooth.sightings.emit(sighting("AA", -60, name = "Watch"))
            bluetooth.sightings.emit(sighting("OTHER", -40))
            bluetooth.sightings.emit(sighting("AA", -66))
            advanceTimeBy(1_001)
            with(awaitItem()) {
                assertEquals(listOf(SignalReading(1_000, -63)), readings)
                assertEquals(-63, peakDbm)
                assertEquals("Watch", device?.name)
                assertTrue(isInRange)
            }
            bluetooth.sightings.emit(sighting("AA", -70))
            advanceTimeBy(1_000)
            with(awaitItem()) {
                assertEquals(listOf(-63, -70), readings.map { it.rssiDbm })
                assertEquals(-63, peakDbm)
                assertEquals("Watch", device?.name)
            }
            advanceTimeBy(11_000)
            assertFalse(expectMostRecentItem().isInRange)
            cancelAndIgnoreRemainingEvents()
        }
        runCurrent()
        assertEquals(0, bluetooth.collectors.value)
    }

    @Test
    fun `ranging is skipped when the phone or the access point cannot, or the permission is missing`() = runTest {
        val repository = FakeWifiRangingRepository()

        assertEquals(listOf(RangingState.Unsupported), ObserveRangingUseCase(repository)("ap", supportedByAccessPoint = false).toList())
        repository.available = false
        assertEquals(listOf(RangingState.Unsupported), ObserveRangingUseCase(repository)("ap", supportedByAccessPoint = true).toList())
        repository.available = true
        repository.permission = false
        assertEquals(listOf(RangingState.NeedsPermission), ObserveRangingUseCase(repository)("ap", supportedByAccessPoint = true).toList())
        assertTrue(repository.ranged.isEmpty())
    }

    @Test
    fun `distances are averaged over the last three answers and forgotten after five misses`() = runTest {
        val measurements = listOf(3.0, 4.0, 5.0, 9.0).map { RangeMeasurement(it, 0.5, 0) } + List(5) { null }
        val repository = FakeWifiRangingRepository(measurements = measurements)

        ObserveRangingUseCase(repository)("ap", supportedByAccessPoint = true).test {
            assertEquals(RangingState.Measuring(null), awaitItem())
            assertEquals(3.0, (awaitItem() as RangingState.Measuring).latest?.distanceMeters)
            advanceTimeBy(1_001)
            assertEquals(3.5, (awaitItem() as RangingState.Measuring).latest?.distanceMeters)
            advanceTimeBy(1_000)
            assertEquals(4.0, (awaitItem() as RangingState.Measuring).latest?.distanceMeters)
            advanceTimeBy(1_000)
            assertEquals(6.0, (awaitItem() as RangingState.Measuring).latest?.distanceMeters)
            // Four misses still show the last distance, the fifth clears it.
            advanceTimeBy(4_000)
            assertEquals(6.0, (expectMostRecentItem() as RangingState.Measuring).latest?.distanceMeters)
            advanceTimeBy(1_000)
            assertEquals(RangingState.Measuring(null), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        assertTrue(repository.ranged.all { it == "ap" })
    }
}
