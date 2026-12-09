package org.neteinstein.wifidoctor.core.data.discovery

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlin.random.Random
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.neteinstein.wifidoctor.core.domain.repository.NetworkDevicesRepository
import org.neteinstein.wifidoctor.core.model.DeviceObservation
import org.neteinstein.wifidoctor.core.model.DiscoveryEvent
import org.neteinstein.wifidoctor.core.model.DiscoverySource
import org.neteinstein.wifidoctor.core.model.LocalSubnet
import org.neteinstein.wifidoctor.core.model.ipv4ToInt

/**
 * Finds the devices on the Wi-Fi network three ways at once: it asks over Bonjour (mDNS) and UPnP
 * (SSDP) who is there, and probes every address of the subnet. Each live host is then asked for its
 * names: the router's DNS, NetBIOS and unicast mDNS.
 *
 * Privacy: unicast traffic only ever goes to addresses inside the Wi-Fi subnet (see [contains]), and
 * multicast only to the link-local mDNS and SSDP groups. Reverse DNS asks the network's DNS server
 * only when that server is inside the subnet (normally the router), and UPnP descriptions are only
 * fetched from `http://` addresses inside it.
 */
internal class DefaultNetworkDevicesRepository(
    private val dataSource: LanDiscoveryDataSource,
    private val ioDispatcher: CoroutineDispatcher,
) : NetworkDevicesRepository {
    private val queryIds = AtomicInteger(Random.nextInt(MAX_QUERY_ID + 1))

    override suspend fun localSubnet(): LocalSubnet? = withContext(ioDispatcher) { dataSource.wifiLink()?.toLocalSubnet() }

    override fun hasLocalNetworkAccess(): Boolean = dataSource.hasLocalNetworkAccess()

    override fun discover(subnet: LocalSubnet): Flow<DiscoveryEvent> = channelFlow {
        val dnsServer = dataSource.wifiLink()?.dnsServers?.firstOrNull { it != subnet.ownAddress && subnet.contains(it) }
        val discovery = Discovery(subnet, dnsServer, this)
        launch { discovery.sweep() }
        launch { discovery.browseMdns() }
        launch { discovery.searchSsdp() }
    }.flowOn(ioDispatcher)

    private fun nextQueryId(): Int = queryIds.incrementAndGet() and MAX_QUERY_ID

    /** One run of [discover]: what it has reported so far, and the limits on how much it does at once. */
    private inner class Discovery(
        private val subnet: LocalSubnet,
        private val dnsServer: String?,
        private val events: ProducerScope<DiscoveryEvent>,
    ) {
        private val reported = ConcurrentHashMap.newKeySet<DeviceObservation>()
        private val identified = ConcurrentHashMap.newKeySet<String>()
        private val described = ConcurrentHashMap.newKeySet<String>()
        private val identifyPermits = Semaphore(IDENTIFY_PARALLELISM)
        private val describePermits = Semaphore(DESCRIBE_PARALLELISM)
        private val progressLock = Mutex()
        private var probed = 0

        /** Probes every host address, [PROBE_PARALLELISM] at a time, reporting progress as each one is done. */
        suspend fun sweep() {
            val hosts = subnet.hostAddresses
            events.send(DiscoveryEvent.Progress(0, hosts.size))
            val permits = Semaphore(PROBE_PARALLELISM)
            coroutineScope {
                hosts.forEach { address ->
                    launch {
                        val latency = permits.withPermit { dataSource.probe(address, PROBE_PORTS, PROBE_TIMEOUT_MILLIS) }
                        if (latency != null) report(DeviceObservation(address, DiscoverySource.PING, latencyMillis = latency))
                        progressLock.withLock { events.send(DiscoveryEvent.Progress(++probed, hosts.size)) }
                    }
                }
            }
        }

        /**
         * Asks for the common service types and for the list of all types; then for the types that list
         * added; then everything once more, since Wi-Fi sends multicast without acknowledgement and a
         * sleeping device may have missed the first query.
         */
        suspend fun browseMdns() {
            val learnt = linkedSetOf<String>()
            browse(Mdns.browseQueries(Mdns.SERVICE_TYPES, includeMetaQuery = true), learnt)
            val extraTypes = learnt - Mdns.SERVICE_TYPES.toSet()
            if (extraTypes.isNotEmpty()) browse(Mdns.browseQueries(extraTypes, includeMetaQuery = false), learnt)
            browse(Mdns.browseQueries(Mdns.SERVICE_TYPES + learnt, includeMetaQuery = true), learnt)
        }

        private suspend fun browse(queries: List<ByteArray>, learnt: MutableSet<String>) {
            dataSource.exchangeUdp(Mdns.ADDRESS, Mdns.PORT, queries, MDNS_LISTEN_MILLIS, Mdns.TTL).collect { datagram ->
                val findings = DnsMessage.parse(datagram.data)?.let { Mdns.findings(it, datagram.sourceAddress) } ?: return@collect
                learnt += findings.serviceTypes
                findings.observations.forEach { report(it) }
            }
        }

        /** Searches for UPnP devices (twice: multicast is easily lost) and reads the description each one points to. */
        suspend fun searchSsdp() {
            val search = listOf(Ssdp.SEARCH_REQUEST, Ssdp.SEARCH_REQUEST)
            dataSource.exchangeUdp(Ssdp.ADDRESS, Ssdp.PORT, search, SSDP_LISTEN_MILLIS, Ssdp.TTL).collect { datagram ->
                val response = Ssdp.parseResponse(datagram.data) ?: return@collect
                report(response.observation(datagram.sourceAddress))
                val location = response.location?.let(HttpUrl::parse) ?: return@collect
                if (subnet.contains(location.host) && described.size < MAX_DESCRIPTIONS && described.add(location.toString())) {
                    events.launch { describe(location) }
                }
            }
        }

        private suspend fun describe(location: HttpUrl) {
            val bytes = describePermits.withPermit {
                dataSource.exchangeTcp(
                    location.host,
                    location.port,
                    Http.getRequest(location),
                    DESCRIPTION_TIMEOUT_MILLIS,
                    MAX_DESCRIPTION_BYTES,
                )
            }
            val response = bytes?.let(Http::parseResponse)?.takeIf { it.statusCode == HTTP_OK } ?: return
            UpnpDescription.parse(response.bodyText)?.let { report(it.observation(location.host)) }
        }

        /** Emits [observation] (once) if it is about this subnet, and asks a newly seen address for its names. */
        private suspend fun report(observation: DeviceObservation) {
            val address = observation.address
            if (!subnet.contains(address)) return
            if (reported.add(observation)) events.send(DiscoveryEvent.Found(observation))
            if (address != subnet.ownAddress && identified.add(address)) events.launch { identify(address) }
        }

        private suspend fun identify(address: String) = identifyPermits.withPermit {
            coroutineScope {
                launch { askDns(address) }
                launch { askNetBios(address) }
                launch { askMdns(address) }
            }
        }

        /** Reverse DNS through the router, which usually knows the names its DHCP clients gave. */
        private suspend fun askDns(address: String) {
            val server = dnsServer ?: return
            val name = reverseName(address) ?: return
            val id = nextQueryId()
            val query = DnsMessage.query(id, listOf(DnsQuestion(name, DnsMessage.TYPE_PTR)), recursionDesired = true)
            val hostname = dataSource.exchangeUdp(server, DNS_PORT, listOf(query), NAME_QUERY_TIMEOUT_MILLIS)
                .mapNotNull { datagram ->
                    DnsMessage.parse(datagram.data)
                        ?.takeIf { datagram.sourceAddress == server && it.isResponse && it.id == id }
                        ?.reverseHostnames()
                        ?.get(address)
                }
                .firstOrNull()
                ?.takeUnless { echoesAddress(it, address) }
            hostname?.let { report(DeviceObservation(address, DiscoverySource.DNS, hostname = it)) }
        }

        private suspend fun askNetBios(address: String) {
            val request = NetBios.nodeStatusRequest(nextQueryId())
            val name = dataSource.exchangeUdp(address, NetBios.PORT, listOf(request), NAME_QUERY_TIMEOUT_MILLIS)
                .mapNotNull { datagram -> if (datagram.sourceAddress == address) NetBios.parseMachineName(datagram.data) else null }
                .firstOrNull()
            name?.let { report(DeviceObservation(address, DiscoverySource.NETBIOS, hostname = it)) }
        }

        /** Asks the host itself, over unicast mDNS, for its name: Apple devices and Linux (Avahi) answer. */
        private suspend fun askMdns(address: String) {
            val query = Mdns.reverseQuery(address, nextQueryId()) ?: return
            val observations = dataSource.exchangeUdp(address, Mdns.PORT, listOf(query), NAME_QUERY_TIMEOUT_MILLIS)
                .mapNotNull { datagram ->
                    DnsMessage.parse(datagram.data)
                        ?.let { Mdns.findings(it, datagram.sourceAddress).observations }
                        ?.takeIf { it.isNotEmpty() }
                }
                .firstOrNull()
            observations?.forEach { report(it) }
        }
    }

    internal companion object {
        /** How many addresses are probed at once; each probe holds [PROBE_PORTS] + 1 sockets open. */
        const val PROBE_PARALLELISM = 40
        const val PROBE_TIMEOUT_MILLIS = 2_000

        /**
         * Ports home devices commonly listen on: SSH, HTTP, Windows RPC, NetBIOS, HTTPS, SMB, RTSP
         * (cameras), AirPlay, Chromecast (8008/8009), HTTP alternate, raw printing and iPhone sync
         * (62078). Any port works for a host without a firewall, as a refusal proves it is there.
         */
        val PROBE_PORTS = listOf(22, 80, 135, 139, 443, 445, 554, 7000, 8008, 8009, 8080, 9100, 62078)

        /** Hosts asked for their names at once (three queries each). */
        const val IDENTIFY_PARALLELISM = 8
        const val NAME_QUERY_TIMEOUT_MILLIS = 1_500
        const val MDNS_LISTEN_MILLIS = 3_000

        /** Devices answer within MX seconds; one more for the slow ones. */
        const val SSDP_LISTEN_MILLIS = (Ssdp.MAX_WAIT_SECONDS + 1) * 1_000
        const val DESCRIBE_PARALLELISM = 4
        const val DESCRIPTION_TIMEOUT_MILLIS = 3_000
        const val MAX_DESCRIPTION_BYTES = 64 * 1_024
        const val MAX_DESCRIPTIONS = 32
        const val DNS_PORT = 53
        private const val HTTP_OK = 200
        private const val MAX_QUERY_ID = 0xFFFF

        /** A "name" that is only the address again (`192.168.1.23`, `192-168-1-23.isp.example`) says nothing. */
        fun echoesAddress(hostname: String, address: String): Boolean =
            ipv4ToInt(hostname.trimEnd('.')) != null || hostname.contains(address.replace('.', '-'))
    }
}
