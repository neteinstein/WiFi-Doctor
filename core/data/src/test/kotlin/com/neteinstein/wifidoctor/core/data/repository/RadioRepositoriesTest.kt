package com.neteinstein.wifidoctor.core.data.repository

import com.neteinstein.wifidoctor.core.data.mapper.BluetoothCompanies
import com.neteinstein.wifidoctor.core.data.source.BluetoothDataSource
import com.neteinstein.wifidoctor.core.data.source.RawBleAdvertisement
import com.neteinstein.wifidoctor.core.data.source.RawRange
import com.neteinstein.wifidoctor.core.data.source.WifiRangingDataSource
import com.neteinstein.wifidoctor.core.domain.time.TimeProvider
import com.neteinstein.wifidoctor.core.model.BluetoothSighting
import com.neteinstein.wifidoctor.core.model.BluetoothStatus
import com.neteinstein.wifidoctor.core.model.RangeMeasurement
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Test

class RadioRepositoriesTest {
    private val clock = TimeProvider { 42_000L }

    private class FakeBluetoothDataSource(
        var status: BluetoothStatus = BluetoothStatus.READY,
        val advertisements: List<RawBleAdvertisement> = emptyList(),
    ) : BluetoothDataSource {
        override fun status(): BluetoothStatus = status

        override fun advertisements(): Flow<RawBleAdvertisement> = advertisements.asFlow()
    }

    private class FakeRangingDataSource(var available: Boolean = true, var permission: Boolean = true, var range: RawRange? = null) :
        WifiRangingDataSource {
        val ranged = mutableListOf<String>()

        override fun isAvailable(): Boolean = available

        override fun hasPermission(): Boolean = permission

        override suspend fun range(bssid: String): RawRange? {
            ranged += bssid
            return range
        }
    }

    @Test
    fun `bluetooth advertisements become sightings with a maker and a clean name`() = runTest {
        val dataSource = FakeBluetoothDataSource(
            advertisements = listOf(
                RawBleAdvertisement("aa:bb:cc:dd:ee:01", "  Kitchen speaker ", -61, companyIds = listOf(0x0059, 0x009E)),
                RawBleAdvertisement("AA:BB:CC:DD:EE:02", " ", -80),
            ),
        )
        val repository = DefaultBluetoothRepository(dataSource, clock)

        assertEquals(BluetoothStatus.READY, repository.status())
        dataSource.status = BluetoothStatus.OFF
        assertEquals(BluetoothStatus.OFF, repository.status())
        assertEquals(
            listOf(
                BluetoothSighting("AA:BB:CC:DD:EE:01", "Kitchen speaker", -61, 42_000L, manufacturer = "Bose"),
                BluetoothSighting("AA:BB:CC:DD:EE:02", null, -80, 42_000L, manufacturer = null),
            ),
            repository.sightings().toList(),
        )
    }

    @Test
    fun `known company identifiers have names, others do not`() {
        assertEquals("Apple", BluetoothCompanies.name(0x004C))
        assertEquals("Samsung", BluetoothCompanies.name(0x0075))
        assertNull(BluetoothCompanies.name(0xFFFF))
    }

    @Test
    fun `ranging converts millimetres to metres and reports availability`() = runTest {
        val dataSource = FakeRangingDataSource(range = RawRange(distanceMm = 3_250, distanceStdDevMm = 400))
        val repository = DefaultWifiRangingRepository(dataSource, clock)

        assertTrue(repository.isRangingAvailable())
        assertTrue(repository.hasRangingPermission())
        assertEquals(RangeMeasurement(3.25, 0.4, 42_000L), repository.range("aa:bb"))
        assertEquals(listOf("aa:bb"), dataSource.ranged)

        dataSource.range = RawRange(distanceMm = -120, distanceStdDevMm = -1)
        assertEquals(RangeMeasurement(0.0, 0.0, 42_000L), repository.range("aa:bb"))

        dataSource.range = null
        dataSource.available = false
        dataSource.permission = false
        assertNull(repository.range("aa:bb"))
        assertFalse(repository.isRangingAvailable())
        assertFalse(repository.hasRangingPermission())
    }
}
