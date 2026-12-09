package com.neteinstein.wifidoctor.core.model

import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test

class NetworkDevicesTest {
    @Test
    fun `a 24 bit subnet lists its 253 other hosts`() {
        val hosts = LocalSubnet(ownAddress = "192.168.1.23", prefixLength = 24, gatewayAddress = "192.168.1.1").hostAddresses

        assertEquals(253, hosts.size)
        assertEquals("192.168.1.1", hosts.first())
        assertEquals("192.168.1.254", hosts.last())
        assertTrue("192.168.1.23" !in hosts)
    }

    @Test
    fun `smaller subnets are listed whole, bigger ones are capped to the 24 bits around the phone`() {
        assertEquals(
            listOf("10.0.0.1", "10.0.0.3", "10.0.0.4", "10.0.0.5", "10.0.0.6"),
            LocalSubnet("10.0.0.2", prefixLength = 29, gatewayAddress = "10.0.0.1").hostAddresses,
        )
        val big = LocalSubnet("10.1.200.7", prefixLength = 16, gatewayAddress = "10.1.0.1").hostAddresses
        assertEquals(253, big.size)
        assertEquals("10.1.200.1", big.first())
        assertEquals(emptyList(), LocalSubnet("10.0.0.2", prefixLength = 31, gatewayAddress = null).hostAddresses)
        assertEquals(emptyList(), LocalSubnet("fe80::1", prefixLength = 64, gatewayAddress = null).hostAddresses)
    }

    @Test
    fun `IPv4 addresses round trip and anything else is rejected`() {
        assertEquals("192.168.1.254", intToIpv4(ipv4ToInt("192.168.1.254")!!))
        assertEquals("255.255.255.255", intToIpv4(ipv4ToInt("255.255.255.255")!!))
        assertNull(ipv4ToInt("192.168.1"))
        assertNull(ipv4ToInt("192.168.1.256"))
        assertNull(ipv4ToInt("a.b.c.d"))
    }

    @Test
    fun `a device's display name prefers its own name, then its host name without the domain`() {
        assertEquals("Living Room TV", NetworkDevice("1.1.1.1", DeviceType.TV, name = "Living Room TV", hostname = "tv.lan").displayName)
        assertEquals("pixel-8", NetworkDevice("1.1.1.1", DeviceType.PHONE, hostname = "pixel-8.lan.").displayName)
        assertNull(NetworkDevice("1.1.1.1", DeviceType.UNKNOWN, hostname = ".").displayName)
        assertNull(NetworkDevice("1.1.1.1", DeviceType.UNKNOWN).displayName)
    }

    @Test
    fun `scan progress is the share of addresses probed`() {
        assertEquals(0f, DeviceScan(DeviceScanStatus.SCANNING).progress)
        assertEquals(0.5f, DeviceScan(DeviceScanStatus.SCANNING, probed = 127, total = 254).progress)
    }

    @Test
    fun `bluetooth tracks rate their weaker signal on a scale of their own`() {
        assertEquals(Proximity.RIGHT_HERE, Proximity.ofBluetooth(-55))
        assertEquals(Proximity.CLOSE, Proximity.ofBluetooth(-75))
        assertEquals(Proximity.VERY_FAR, Proximity.ofBluetooth(-100))

        val track = BluetoothTrack(
            address = "AA",
            readings = listOf(-90, -90, -88, -80, -78).mapIndexed { index, rssi -> SignalReading(index.toLong(), rssi) },
        )
        assertEquals(-78, track.currentDbm)
        assertEquals(Proximity.CLOSE, track.proximity)
        assertEquals(SignalTrend.CLOSER, track.trend)
        assertNull(BluetoothTrack("AA").proximity)
    }

    @Test
    fun `readings are capped to the latest ones`() {
        val full = List(SignalTrack.MAX_READINGS) { SignalReading(it.toLong(), -60) }

        assertEquals(full, full.plusReading(null))
        val next = full.plusReading(SignalReading(999, -50))
        assertEquals(SignalTrack.MAX_READINGS, next.size)
        assertEquals(SignalReading(999, -50), next.last())
    }
}
