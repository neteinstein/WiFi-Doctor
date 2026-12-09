package com.neteinstein.wifidoctor.core.data.discovery

import kotlinx.coroutines.flow.Flow

/** One address of the Wi-Fi interface, with its subnet mask length ("192.168.1.23", 24). */
data class RawLinkAddress(val address: String, val prefixLength: Int)

/** Framework independent snapshot of the Wi-Fi network's [android.net.LinkProperties]. */
data class RawWifiLink(
    val addresses: List<RawLinkAddress>,
    /** Gateways of the default routes, IPv4 and IPv6. */
    val gateways: List<String>,
    val dnsServers: List<String>,
)

/** A UDP datagram received from [sourceAddress]. */
class RawDatagram(val sourceAddress: String, val data: ByteArray)

/**
 * Raw network I/O on the Wi-Fi network, for finding the devices on it. Every call goes out on the
 * Wi-Fi network only (never mobile data), and reports failures as "no answer" rather than throwing.
 * Which addresses may be contacted is the caller's decision.
 */
interface LanDiscoveryDataSource {
    /** The Wi-Fi network's addresses, default gateways and DNS servers, or `null` when not on Wi-Fi. */
    suspend fun wifiLink(): RawWifiLink?

    /** `false` while Android blocks this app from the local network (Android 17+, until the user allows it). */
    fun hasLocalNetworkAccess(): Boolean

    /**
     * Whether the IPv4 [address] is up: an ICMP echo plus a TCP connection attempt to each of [tcpPorts],
     * all at once. A reply, an accepted connection or a refused one (a reset) all prove the host is
     * there. Returns the milliseconds until the first sign of life, or `null` after [timeoutMillis].
     */
    suspend fun probe(address: String, tcpPorts: List<Int>, timeoutMillis: Int): Float?

    /**
     * Sends [payloads] from one new ephemeral UDP port to [address]:[port] (a unicast or multicast
     * IPv4 address; multicast goes out with [multicastTtl]) and emits every datagram that comes back
     * to that port until [listenMillis] have passed. Cancelling the collection closes the port early.
     */
    fun exchangeUdp(address: String, port: Int, payloads: List<ByteArray>, listenMillis: Int, multicastTtl: Int = 1): Flow<RawDatagram>

    /**
     * Connects to [address]:[port], writes [request] and reads until the peer closes the connection,
     * [maxBytes] arrived or [timeoutMillis] passed in total. Returns what was read, or `null` when
     * the connection failed.
     */
    suspend fun exchangeTcp(address: String, port: Int, request: ByteArray, timeoutMillis: Int, maxBytes: Int): ByteArray?
}
