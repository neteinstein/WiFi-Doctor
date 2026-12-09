package org.neteinstein.wifidoctor.core.domain.router

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test
import org.neteinstein.wifidoctor.core.model.LocalSubnet

class RouterAddressPolicyTest {
    private val home = LocalSubnet(ownAddress = "192.168.1.23", prefixLength = 24, gatewayAddress = "192.168.1.1")

    @Test
    fun `nothing typed means the Wi-Fi network's router`() {
        assertEquals("192.168.1.1", RouterAddressPolicy.resolve(home, null))
        assertEquals("192.168.1.1", RouterAddressPolicy.resolve(home, ""))
        assertEquals("192.168.1.1", RouterAddressPolicy.resolve(home, "   "))
    }

    @Test
    fun `a typed address on the Wi-Fi subnet is used, trimmed`() {
        assertEquals("192.168.1.254", RouterAddressPolicy.resolve(home, " 192.168.1.254 "))
        assertEquals("192.168.1.2", RouterAddressPolicy.resolve(home, "192.168.1.2"))
    }

    @Test
    fun `anything off the Wi-Fi subnet is refused`() {
        listOf(
            "192.168.2.1",
            "8.8.8.8",
            "1.1.1.1",
            "10.0.0.1",
            "router.lan",
            "localhost",
            "192.168.1",
            "192.168.1.256",
            "192.168.1.-1",
            "192.168.1.1:8080",
            "http://192.168.1.1",
            "::1",
            "fe80::1",
        ).forEach { address ->
            assertNull(RouterAddressPolicy.resolve(home, address), address)
            assertFalse(RouterAddressPolicy.isAllowed(home, address), address)
        }
    }

    @Test
    fun `this phone, the network and the broadcast address are not routers`() {
        assertFalse(RouterAddressPolicy.isAllowed(home, "192.168.1.23"))
        assertFalse(RouterAddressPolicy.isAllowed(home, "192.168.1.0"))
        assertFalse(RouterAddressPolicy.isAllowed(home, "192.168.1.255"))
        assertTrue(RouterAddressPolicy.isAllowed(home, "192.168.1.254"))
    }

    @Test
    fun `no gateway, or a gateway off the subnet, gives nothing to log in to`() {
        assertNull(RouterAddressPolicy.resolve(home.copy(gatewayAddress = null), null))
        assertNull(RouterAddressPolicy.resolve(home.copy(gatewayAddress = "10.0.0.1"), null))
    }

    @Test
    fun `huge subnets count as 16 bits around the phone`() {
        val big = LocalSubnet(ownAddress = "10.1.2.3", prefixLength = 8, gatewayAddress = "10.1.0.1")

        assertTrue(RouterAddressPolicy.isAllowed(big, "10.1.200.9"))
        assertFalse(RouterAddressPolicy.isAllowed(big, "10.2.0.1"))
        assertEquals("10.1.0.1", RouterAddressPolicy.resolve(big, null))
    }

    @Test
    fun `point-to-point subnets have no network or broadcast address`() {
        val p2p = LocalSubnet(ownAddress = "10.0.0.0", prefixLength = 31, gatewayAddress = "10.0.0.1")

        assertTrue(RouterAddressPolicy.isAllowed(p2p, "10.0.0.1"))
        assertFalse(RouterAddressPolicy.isAllowed(p2p, "10.0.0.2"))
        assertFalse(RouterAddressPolicy.isAllowed(LocalSubnet("10.0.0.5", 32, null), "10.0.0.6"))
    }

    @Test
    fun `an IPv6-only phone address allows nothing`() {
        assertFalse(RouterAddressPolicy.isAllowed(LocalSubnet("fe80::2", 64, "fe80::1"), "192.168.1.1"))
    }
}
