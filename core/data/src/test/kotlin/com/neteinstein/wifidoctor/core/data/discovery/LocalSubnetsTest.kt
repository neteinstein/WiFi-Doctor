package com.neteinstein.wifidoctor.core.data.discovery

import com.neteinstein.wifidoctor.core.model.LocalSubnet
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test

class LocalSubnetsTest {
    private fun link(vararg addresses: Pair<String, Int>, gateways: List<String> = emptyList()) =
        RawWifiLink(addresses.map { (address, prefix) -> RawLinkAddress(address, prefix) }, gateways, dnsServers = emptyList())

    @Test
    fun `takes the first assignable IPv4 address and the first IPv4 gateway`() {
        val wifi = link(
            "2001:db8::5" to 64,
            "0.0.0.0" to 0,
            "127.0.0.1" to 8,
            "169.254.10.20" to 16,
            "10.0.0.7" to 0,
            "10.0.0.8" to 33,
            "192.168.0.42" to 22,
            "192.168.5.1" to 24,
            gateways = listOf("fe80::1", "192.168.0.1", "192.168.0.254"),
        )

        assertEquals(LocalSubnet("192.168.0.42", 22, "192.168.0.1"), wifi.toLocalSubnet())
    }

    @Test
    fun `no IPv4 address, no subnet`() {
        assertNull(link("fe80::1%wlan0" to 64, gateways = listOf("fe80::1")).toLocalSubnet())
        assertNull(link().toLocalSubnet())
        assertNull(link("169.254.1.2" to 16).toLocalSubnet()?.gatewayAddress)
        assertEquals(LocalSubnet("10.1.2.3", 8, null), link("10.1.2.3" to 8).toLocalSubnet())
    }

    @Test
    fun `an address is local when it shares the network part`() {
        val home = LocalSubnet("192.168.1.10", 24, "192.168.1.1")

        assertTrue(home.contains("192.168.1.1"))
        assertTrue(home.contains("192.168.1.254"))
        assertTrue(home.contains("192.168.1.10"))
        assertFalse(home.contains("192.168.2.1"))
        assertFalse(home.contains("8.8.8.8"))
        assertFalse(home.contains("router.lan"))
        assertFalse(LocalSubnet("not an address", 24, null).contains("192.168.1.1"))
    }

    @Test
    fun `masks wider than a slash 16 are narrowed`() {
        val corporate = LocalSubnet("10.20.30.40", 8, null)

        assertTrue(corporate.contains("10.20.0.1"))
        assertFalse(corporate.contains("10.21.0.1"))
        assertTrue(LocalSubnet("10.20.30.40", 32, null).contains("10.20.30.40"))
        assertFalse(LocalSubnet("10.20.30.40", 32, null).contains("10.20.30.41"))
        assertTrue(LocalSubnet("10.20.30.40", 99, null).contains("10.20.30.40"))
    }
}
