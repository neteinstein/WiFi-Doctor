package org.neteinstein.wifidoctor.core.data.discovery

import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

internal data class ProbeRequest(val address: String, val tcpPorts: List<Int>, val timeoutMillis: Int)

internal class UdpRequest(val address: String, val port: Int, val payloads: List<ByteArray>, val listenMillis: Int, val multicastTtl: Int) {
    /** The DNS questions of the first payload, for mDNS and DNS requests. */
    val questions: List<DnsQuestion> get() = payloads.flatMap { DnsMessage.parse(it)?.questions.orEmpty() }
    val id: Int get() = DnsMessage.parse(payloads.first())?.id ?: -1
}

internal data class TcpRequest(val address: String, val port: Int, val request: String, val timeoutMillis: Int, val maxBytes: Int)

/**
 * A network in a box: [liveHosts] answer probes after [probeDelayMillis], and [udpResponder] and
 * [tcpResponder] play the devices. Every request is recorded.
 */
internal class FakeLanDiscoveryDataSource : LanDiscoveryDataSource {
    var link: RawWifiLink? = RawWifiLink(
        addresses = listOf(RawLinkAddress("192.168.1.10", 24)),
        gateways = listOf("192.168.1.1"),
        dnsServers = listOf("192.168.1.1"),
    )
    var localNetworkAccess = true
    var liveHosts: Map<String, Float> = emptyMap()
    var probeDelayMillis = 500L
    var udpReplyDelayMillis = 100L
    var udpResponder: (UdpRequest) -> List<RawDatagram> = { emptyList() }
    var tcpResponder: (TcpRequest) -> ByteArray? = { null }

    val probes: MutableList<ProbeRequest> = CopyOnWriteArrayList()
    val udpRequests: MutableList<UdpRequest> = CopyOnWriteArrayList()
    val tcpRequests: MutableList<TcpRequest> = CopyOnWriteArrayList()
    private val activeProbes = AtomicInteger()
    val maxConcurrentProbes = AtomicInteger()

    override suspend fun wifiLink(): RawWifiLink? = link

    override fun hasLocalNetworkAccess(): Boolean = localNetworkAccess

    override suspend fun probe(address: String, tcpPorts: List<Int>, timeoutMillis: Int): Float? {
        probes += ProbeRequest(address, tcpPorts, timeoutMillis)
        val active = activeProbes.incrementAndGet()
        maxConcurrentProbes.accumulateAndGet(active, ::maxOf)
        try {
            delay(probeDelayMillis)
            return liveHosts[address]
        } finally {
            activeProbes.decrementAndGet()
        }
    }

    override fun exchangeUdp(
        address: String,
        port: Int,
        payloads: List<ByteArray>,
        listenMillis: Int,
        multicastTtl: Int,
    ): Flow<RawDatagram> = flow {
        val request = UdpRequest(address, port, payloads, listenMillis, multicastTtl)
        udpRequests += request
        delay(udpReplyDelayMillis)
        udpResponder(request).forEach { emit(it) }
        delay(listenMillis - udpReplyDelayMillis)
    }

    override suspend fun exchangeTcp(address: String, port: Int, request: ByteArray, timeoutMillis: Int, maxBytes: Int): ByteArray? {
        val tcpRequest = TcpRequest(address, port, String(request, Charsets.US_ASCII), timeoutMillis, maxBytes)
        tcpRequests += tcpRequest
        delay(udpReplyDelayMillis)
        return tcpResponder(tcpRequest)
    }
}
