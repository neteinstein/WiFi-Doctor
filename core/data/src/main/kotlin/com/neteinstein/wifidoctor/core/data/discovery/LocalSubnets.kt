package com.neteinstein.wifidoctor.core.data.discovery

import com.neteinstein.wifidoctor.core.model.LocalSubnet
import com.neteinstein.wifidoctor.core.model.ipv4ToInt

/** The Wi-Fi network's IPv4 subnet: its first usable IPv4 address, and the first IPv4 default gateway. */
internal fun RawWifiLink.toLocalSubnet(): LocalSubnet? {
    val own = addresses.firstOrNull { link ->
        link.prefixLength in 1..IPV4_BITS && ipv4ToInt(link.address)?.let(::isAssignable) == true
    } ?: return null
    return LocalSubnet(own.address, own.prefixLength, gatewayAddress = gateways.firstOrNull { ipv4ToInt(it) != null })
}

/**
 * Whether the IPv4 [address] belongs to this subnet: the only addresses discovery ever sends to,
 * besides the link-local multicast groups. Masks shorter than /16 are narrowed to /16, so a
 * misconfigured network cannot turn the whole internet into "local".
 */
internal fun LocalSubnet.contains(address: String): Boolean {
    val own = ipv4ToInt(ownAddress) ?: return false
    val other = ipv4ToInt(address) ?: return false
    val mask = -1 shl (IPV4_BITS - prefixLength.coerceIn(MIN_LOCAL_PREFIX, IPV4_BITS))
    return own and mask == other and mask
}

/** Not "this host" (0.0.0.0), loopback (127/8) or a self-assigned link-local address (169.254/16). */
private fun isAssignable(address: Int): Boolean =
    address != 0 && address ushr LOOPBACK_SHIFT != LOOPBACK_FIRST_OCTET && address ushr LINK_LOCAL_SHIFT != LINK_LOCAL_PREFIX

private const val IPV4_BITS = 32
private const val MIN_LOCAL_PREFIX = 16
private const val LOOPBACK_SHIFT = 24
private const val LOOPBACK_FIRST_OCTET = 127
private const val LINK_LOCAL_SHIFT = 16
private const val LINK_LOCAL_PREFIX = 0xA9FE
