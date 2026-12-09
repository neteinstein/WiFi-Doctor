package org.neteinstein.wifidoctor.core.domain.router

import org.neteinstein.wifidoctor.core.model.LocalSubnet
import org.neteinstein.wifidoctor.core.model.ipv4ToInt

/**
 * The only addresses the app will send router credentials to: the Wi-Fi network's default gateway,
 * or an IPv4 address the user typed that is on the same Wi-Fi subnet. Host names are refused, since
 * resolving one could lead anywhere.
 */
object RouterAddressPolicy {
    /**
     * The address to log in to: [typed] when it is a valid local address, the gateway when nothing was
     * typed, `null` when neither is allowed.
     */
    fun resolve(subnet: LocalSubnet, typed: String?): String? {
        val wanted = typed?.trim().orEmpty()
        if (wanted.isEmpty()) return subnet.gatewayAddress?.takeIf { isAllowed(subnet, it) }
        return wanted.takeIf { isAllowed(subnet, it) }
    }

    /** Whether [address] is an IPv4 host of [subnet] other than this phone. Masks shorter than /16 count as /16. */
    fun isAllowed(subnet: LocalSubnet, address: String): Boolean {
        val own = ipv4ToInt(subnet.ownAddress) ?: return false
        val other = ipv4ToInt(address) ?: return false
        if (other == own) return false
        val prefix = subnet.prefixLength.coerceIn(MIN_PREFIX, IPV4_BITS)
        val mask = -1 shl (IPV4_BITS - prefix)
        val hostBits = other and mask.inv()
        val isNetworkOrBroadcast = prefix < IPV4_BITS - 1 && (hostBits == 0 || hostBits == mask.inv())
        return own and mask == other and mask && !isNetworkOrBroadcast
    }

    private const val IPV4_BITS = 32
    private const val MIN_PREFIX = 16
}
