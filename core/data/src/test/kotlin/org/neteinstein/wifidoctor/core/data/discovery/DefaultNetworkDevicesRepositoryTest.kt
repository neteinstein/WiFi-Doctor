package org.neteinstein.wifidoctor.core.data.discovery

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.neteinstein.wifidoctor.core.data.discovery.DefaultNetworkDevicesRepository.Companion.DESCRIPTION_TIMEOUT_MILLIS
import org.neteinstein.wifidoctor.core.data.discovery.DefaultNetworkDevicesRepository.Companion.MAX_DESCRIPTIONS
import org.neteinstein.wifidoctor.core.data.discovery.DefaultNetworkDevicesRepository.Companion.MAX_DESCRIPTION_BYTES
import org.neteinstein.wifidoctor.core.data.discovery.DefaultNetworkDevicesRepository.Companion.MDNS_LISTEN_MILLIS
import org.neteinstein.wifidoctor.core.data.discovery.DefaultNetworkDevicesRepository.Companion.NAME_QUERY_TIMEOUT_MILLIS
import org.neteinstein.wifidoctor.core.data.discovery.DefaultNetworkDevicesRepository.Companion.PROBE_PARALLELISM
import org.neteinstein.wifidoctor.core.data.discovery.DefaultNetworkDevicesRepository.Companion.PROBE_PORTS
import org.neteinstein.wifidoctor.core.data.discovery.DefaultNetworkDevicesRepository.Companion.PROBE_TIMEOUT_MILLIS
import org.neteinstein.wifidoctor.core.data.discovery.DefaultNetworkDevicesRepository.Companion.SSDP_LISTEN_MILLIS
import org.neteinstein.wifidoctor.core.data.discovery.DefaultNetworkDevicesRepository.Companion.echoesAddress
import org.neteinstein.wifidoctor.core.model.DeviceObservation
import org.neteinstein.wifidoctor.core.model.DiscoveryEvent
import org.neteinstein.wifidoctor.core.model.DiscoverySource
import org.neteinstein.wifidoctor.core.model.LocalSubnet

@OptIn(ExperimentalCoroutinesApi::class) // TestCoroutineScheduler.currentTime: when each event arrived
class DefaultNetworkDevicesRepositoryTest {
    private val subnet = LocalSubnet(ownAddress = "192.168.1.10", prefixLength = 24, gatewayAddress = "192.168.1.1")
    private val dataSource = FakeLanDiscoveryDataSource()

    private fun TestScope.repository() = DefaultNetworkDevicesRepository(dataSource, StandardTestDispatcher(testScheduler))

    private suspend fun TestScope.discover(): List<DiscoveryEvent> = repository().discover(subnet).toList()

    private fun List<DiscoveryEvent>.found(source: DiscoverySource? = null): List<DeviceObservation> =
        filterIsInstance<DiscoveryEvent.Found>().map { it.observation }.filter { source == null || it.source == source }

    /** The privacy promise: unicast traffic only to the Wi-Fi subnet, multicast only to the mDNS and SSDP groups. */
    private fun assertTrafficStaysOnTheSubnet() {
        val unicast = dataSource.probes.map { it.address } + dataSource.tcpRequests.map { it.address } +
            dataSource.udpRequests.map { it.address }.filter { it != Mdns.ADDRESS && it != Ssdp.ADDRESS }
        assertTrue(unicast.all { subnet.contains(it) && it != subnet.ownAddress }, unicast.toString())
    }

    private fun dnsReply(request: UdpRequest, hostname: String?, id: Int = request.id, flags: Int = 0x8180): RawDatagram {
        val question = request.questions.single().name
        val packet = DnsPacketBuilder(id = id, flags = flags).question(question.labels, DnsMessage.TYPE_PTR)
        hostname?.let { packet.answer(TestRecord.Ptr(question.labels, labels(it))) }
        return RawDatagram(request.address, packet.build())
    }

    private fun UdpRequest.queriedAddress(): String? = questions.singleOrNull()?.name?.let(::addressOfReverseName)

    @Test
    fun `the local subnet is the first IPv4 address of the Wi-Fi link`() = runTest {
        dataSource.link = RawWifiLink(
            addresses = listOf(RawLinkAddress("fe80::1%wlan0", 64), RawLinkAddress("192.168.1.10", 24)),
            gateways = listOf("fe80::1", "192.168.1.1"),
            dnsServers = emptyList(),
        )
        assertEquals(subnet, repository().localSubnet())

        dataSource.link = null
        assertNull(repository().localSubnet())
    }

    @Test
    fun `reports whether the local network may be reached`() = runTest {
        assertTrue(repository().hasLocalNetworkAccess())
        dataSource.localNetworkAccess = false
        assertFalse(repository().hasLocalNetworkAccess())
    }

    @Test
    fun `probes every host of the subnet a bounded number at a time, reporting live ones and progress`() = runTest {
        dataSource.liveHosts = mapOf("192.168.1.1" to 2.5f, "192.168.1.20" to 12f)

        val timed = repository().discover(subnet).map { testScheduler.currentTime to it }.toList()

        val events = timed.map { it.second }
        val progress = events.filterIsInstance<DiscoveryEvent.Progress>()
        assertEquals((0..253).toList(), progress.map { it.probed })
        assertTrue(progress.all { it.total == 253 })
        assertEquals(
            listOf(
                DeviceObservation("192.168.1.1", DiscoverySource.PING, latencyMillis = 2.5f),
                DeviceObservation("192.168.1.20", DiscoverySource.PING, latencyMillis = 12f),
            ),
            events.found(DiscoverySource.PING),
        )
        assertEquals(subnet.hostAddresses, dataSource.probes.map { it.address })
        assertTrue(dataSource.probes.all { it.tcpPorts == PROBE_PORTS && it.timeoutMillis == PROBE_TIMEOUT_MILLIS })
        assertEquals(PROBE_PARALLELISM, dataSource.maxConcurrentProbes.get())
        // 253 addresses, 40 at a time, half a second each: seven rounds.
        assertEquals(7 * 500L, timed.last { it.second is DiscoveryEvent.Progress }.first)
        // The flow ends with the slowest search: two rounds of mDNS (no new service types were announced).
        assertEquals(2L * MDNS_LISTEN_MILLIS, testScheduler.currentTime)
        assertTrafficStaysOnTheSubnet()
    }

    @Test
    fun `asks each live host for its names over DNS, NetBIOS and unicast mDNS`() = runTest {
        dataSource.liveHosts = mapOf("192.168.1.1" to 1f, "192.168.1.20" to 5f, "192.168.1.30" to 8f, "192.168.1.40" to 9f)
        dataSource.udpResponder = { request ->
            val address = request.queriedAddress()
            when {
                request.port == DefaultNetworkDevicesRepository.DNS_PORT -> when (address) {
                    "192.168.1.1" -> listOf(dnsReply(request, "192-168-1-1.lan"))

                    "192.168.1.20" -> listOf(dnsReply(request, "pixel-8.lan"))

                    // A reply to another query, then one that is not a response.
                    "192.168.1.30" -> listOf(dnsReply(request, "wrong.lan", id = request.id + 1), dnsReply(request, "query.lan", flags = 0))

                    else -> emptyList()
                }

                request.port == NetBios.PORT && request.address == "192.168.1.30" -> listOf(
                    RawDatagram("192.168.1.30", netBiosReply("OFFICE-PC")),
                )

                // A reply from somebody else.
                request.port == NetBios.PORT && request.address == "192.168.1.40" -> listOf(
                    RawDatagram("192.168.1.41", netBiosReply("NOT-IT")),
                )

                request.port == Mdns.PORT && request.address == "192.168.1.20" -> listOf(
                    RawDatagram("192.168.1.20", byteArrayOf(1, 2, 3)),
                    dnsReply(request, "Anas-iPhone.local", flags = 0x8400),
                )

                request.port == Mdns.PORT && request.address == "192.168.1.40" -> listOf(dnsReply(request, hostname = null, flags = 0x8400))

                else -> emptyList()
            }
        }

        val events = discover()

        assertEquals(
            listOf(DeviceObservation("192.168.1.20", DiscoverySource.DNS, hostname = "pixel-8.lan")),
            events.found(DiscoverySource.DNS),
        )
        assertEquals(
            listOf(DeviceObservation("192.168.1.30", DiscoverySource.NETBIOS, hostname = "OFFICE-PC")),
            events.found(DiscoverySource.NETBIOS),
        )
        assertEquals(
            listOf(DeviceObservation("192.168.1.20", DiscoverySource.MDNS, hostname = "Anas-iPhone.local")),
            events.found(DiscoverySource.MDNS),
        )
        val nameQueries = dataSource.udpRequests.filter { it.address != Mdns.ADDRESS && it.address != Ssdp.ADDRESS }
        assertEquals(4, nameQueries.count { it.port == DefaultNetworkDevicesRepository.DNS_PORT && it.address == "192.168.1.1" })
        assertEquals(
            setOf("192.168.1.1", "192.168.1.20", "192.168.1.30", "192.168.1.40"),
            nameQueries.map {
                it.queriedAddress()
                    ?: it.address
            }.toSet(),
        )
        assertTrue(nameQueries.all { it.listenMillis == NAME_QUERY_TIMEOUT_MILLIS && it.payloads.size == 1 })
        val dnsQuery = nameQueries.first { it.port == DefaultNetworkDevicesRepository.DNS_PORT }.payloads.single()
        assertEquals(0x01, dnsQuery[2].toInt(), "recursion desired")
        assertEquals(DnsMessage.TYPE_PTR, DnsMessage.parse(dnsQuery)?.questions?.single()?.type)
        assertTrafficStaysOnTheSubnet()
    }

    @Test
    fun `reverse DNS is only asked of a DNS server inside the subnet`() = runTest {
        dataSource.liveHosts = mapOf("192.168.1.20" to 5f)
        dataSource.link = dataSource.link?.copy(dnsServers = listOf("8.8.8.8", "fe80::1", "192.168.1.10"))

        discover()

        assertTrue(dataSource.udpRequests.none { it.port == DefaultNetworkDevicesRepository.DNS_PORT })
        assertTrue(dataSource.udpRequests.any { it.port == NetBios.PORT && it.address == "192.168.1.20" })

        dataSource.udpRequests.clear()
        dataSource.link = null
        discover()
        assertTrue(dataSource.udpRequests.none { it.port == DefaultNetworkDevicesRepository.DNS_PORT })
    }

    @Test
    fun `browses Bonjour services, follows the service types announced, and asks once more`() = runTest {
        val cast = instance("Chromecast-1f0b2c3d", "_googlecast._tcp.local")
        val castReply = DnsPacketBuilder()
            .answer(ptr("_googlecast._tcp.local", cast))
            .additional(txt(cast, "fn=Living Room TV", "md=Chromecast"), srv(cast, 8009, "cast.local"), a("cast.local", "192.168.1.40"))
            .build()
        val metaReply = DnsPacketBuilder()
            .answer(
                TestRecord.Ptr(Mdns.SERVICES_META_QUERY.labels, labels("_nvstream._tcp.local")),
                TestRecord.Ptr(Mdns.SERVICES_META_QUERY.labels, labels("_googlecast._tcp.local")),
            )
            .build()
        val gamingPc = instance("Gaming PC", "_nvstream._tcp.local")
        val nvstreamReply = DnsPacketBuilder().answer(ptr("_nvstream._tcp.local", gamingPc)).build()
        val otherNetworkReply = DnsPacketBuilder().answer(a("vpn-gateway.local", "10.8.0.1")).build()
        val ownReply = DnsPacketBuilder().answer(
            ptr("_androidtvremote2._tcp.local", instance("This phone", "_androidtvremote2._tcp.local")),
        ).build()
        dataSource.udpResponder = { request ->
            when {
                request.address != Mdns.ADDRESS -> emptyList()

                request.questions.any { it.name == DnsName.of("_nvstream._tcp.local") } && request.questions.size == 1 -> listOf(
                    RawDatagram("192.168.1.50", nvstreamReply),
                )

                else -> listOf(
                    RawDatagram("192.168.1.40", castReply),
                    RawDatagram("192.168.1.50", metaReply),
                    RawDatagram("192.168.1.60", otherNetworkReply),
                    RawDatagram("192.168.1.10", ownReply),
                    RawDatagram("192.168.1.70", byteArrayOf(0x42)),
                )
            }
        }

        val events = discover()

        val browses = dataSource.udpRequests.filter { it.address == Mdns.ADDRESS }
        assertTrue(browses.all { it.port == Mdns.PORT && it.multicastTtl == Mdns.TTL && it.listenMillis == MDNS_LISTEN_MILLIS })
        val commonTypes = Mdns.SERVICE_TYPES.map { DnsName.of("$it.local") }
        assertEquals(commonTypes + Mdns.SERVICES_META_QUERY, browses[0].questions.map { it.name })
        assertEquals(listOf(DnsName.of("_nvstream._tcp.local")), browses[1].questions.map { it.name })
        assertEquals(commonTypes + DnsName.of("_nvstream._tcp.local") + Mdns.SERVICES_META_QUERY, browses[2].questions.map { it.name })
        assertEquals(3, browses.size)
        assertEquals(
            listOf(
                DeviceObservation(
                    address = "192.168.1.40",
                    source = DiscoverySource.MDNS,
                    name = "Living Room TV",
                    hostname = "cast.local",
                    model = "Chromecast",
                    services = setOf("_googlecast._tcp"),
                ),
                DeviceObservation("192.168.1.10", DiscoverySource.MDNS, name = "This phone", services = setOf("_androidtvremote2._tcp")),
                DeviceObservation("192.168.1.50", DiscoverySource.MDNS, name = "Gaming PC", services = setOf("_nvstream._tcp")),
            ),
            events.found(DiscoverySource.MDNS),
        )
        // The devices that answered are asked for their names; this phone is not.
        assertTrue(dataSource.udpRequests.any { it.port == NetBios.PORT && it.address == "192.168.1.40" })
        assertTrue(dataSource.udpRequests.none { it.address == "192.168.1.10" })
        assertTrafficStaysOnTheSubnet()
    }

    @Test
    fun `searches for UPnP devices and reads the descriptions they point to inside the subnet only`() = runTest {
        fun ssdpReply(location: String, searchTarget: String) =
            "HTTP/1.1 200 OK\r\nLOCATION: $location\r\nST: $searchTarget\r\nUSN: uuid:1::$searchTarget\r\n\r\n".toByteArray()
        val gateway = "urn:schemas-upnp-org:device:InternetGatewayDevice:1"
        val renderer = "urn:schemas-upnp-org:device:MediaRenderer:1"
        dataSource.udpResponder = { request ->
            if (request.address != Ssdp.ADDRESS) {
                emptyList()
            } else {
                listOf(
                    RawDatagram("192.168.1.1", ssdpReply("http://192.168.1.1:5000/rootDesc.xml", gateway)),
                    RawDatagram("192.168.1.1", ssdpReply("http://192.168.1.1:5000/rootDesc.xml", gateway)),
                    RawDatagram("192.168.1.70", ssdpReply("http://203.0.113.5/desc.xml", renderer)),
                    RawDatagram("192.168.1.80", ssdpReply("http://192.168.1.80:8060/", "roku:ecp")),
                    RawDatagram("192.168.1.85", ssdpReply("http://192.168.1.85/gone.xml", "upnp:rootdevice")),
                    RawDatagram("192.168.1.86", ssdpReply("http://192.168.1.86/notxml", "upnp:rootdevice")),
                    RawDatagram("192.168.1.87", ssdpReply("https://192.168.1.87/desc.xml", "upnp:rootdevice")),
                    RawDatagram("10.0.0.9", ssdpReply("http://10.0.0.9/desc.xml", renderer)),
                    RawDatagram("192.168.1.90", "garbage".toByteArray()),
                )
            }
        }
        dataSource.tcpResponder = { request ->
            when (request.address) {
                "192.168.1.1" -> (
                    "HTTP/1.1 200 OK\r\nContent-Type: text/xml\r\n\r\n<root><device><deviceType>$gateway</deviceType>" +
                        "<friendlyName>FRITZ!Box 7590</friendlyName><manufacturer>AVM</manufacturer><modelName>7590</modelName></device></root>"
                    ).toByteArray()

                "192.168.1.80" -> "HTTP/1.1 404 Not Found\r\n\r\n".toByteArray()

                "192.168.1.86" -> "HTTP/1.1 200 OK\r\n\r\nhello".toByteArray()

                else -> null
            }
        }

        val events = discover()

        val search = dataSource.udpRequests.single { it.address == Ssdp.ADDRESS }
        assertEquals(Ssdp.PORT, search.port)
        assertEquals(Ssdp.TTL, search.multicastTtl)
        assertEquals(SSDP_LISTEN_MILLIS, search.listenMillis)
        assertEquals(2, search.payloads.size)
        assertTrue(search.payloads.all { it.contentEquals(Ssdp.SEARCH_REQUEST) })
        assertEquals(
            listOf(
                descriptionRequest("192.168.1.1", 5000, "/rootDesc.xml"),
                descriptionRequest("192.168.1.80", 8060, "/"),
                descriptionRequest("192.168.1.85", 80, "/gone.xml"),
                descriptionRequest("192.168.1.86", 80, "/notxml"),
            ),
            dataSource.tcpRequests,
        )
        assertEquals(
            listOf(
                DeviceObservation("192.168.1.1", DiscoverySource.SSDP, services = setOf(gateway)),
                DeviceObservation("192.168.1.70", DiscoverySource.SSDP, services = setOf(renderer)),
                DeviceObservation("192.168.1.80", DiscoverySource.SSDP, services = setOf("roku:ecp")),
                DeviceObservation("192.168.1.85", DiscoverySource.SSDP),
                DeviceObservation("192.168.1.86", DiscoverySource.SSDP),
                DeviceObservation("192.168.1.87", DiscoverySource.SSDP),
                DeviceObservation("192.168.1.1", DiscoverySource.SSDP, "FRITZ!Box 7590", null, "AVM", "7590", setOf(gateway)),
            ),
            events.found(DiscoverySource.SSDP),
        )
        assertTrafficStaysOnTheSubnet()
    }

    @Test
    fun `reads at most a few dozen descriptions`() = runTest {
        dataSource.udpResponder = { request ->
            if (request.address != Ssdp.ADDRESS) {
                emptyList()
            } else {
                (1..60).map {
                    RawDatagram("192.168.1.$it", "HTTP/1.1 200 OK\r\nLOCATION: http://192.168.1.$it/d.xml\r\n\r\n".toByteArray())
                }
            }
        }

        discover()

        assertEquals(MAX_DESCRIPTIONS, dataSource.tcpRequests.size)
    }

    @Test
    fun `a tiny subnet still listens for announcements`() = runTest {
        val pointToPoint = LocalSubnet("192.168.1.10", 31, null)

        val events = repository().discover(pointToPoint).toList()

        assertEquals(listOf<DiscoveryEvent>(DiscoveryEvent.Progress(0, 0)), events)
        assertTrue(dataSource.probes.isEmpty())
        assertEquals(setOf(Mdns.ADDRESS, Ssdp.ADDRESS), dataSource.udpRequests.map { it.address }.toSet())
    }

    @Test
    fun `a host name that only repeats the address says nothing`() {
        assertTrue(echoesAddress("192.168.1.23", "192.168.1.23"))
        assertTrue(echoesAddress("192.168.1.23.", "192.168.1.23"))
        assertTrue(echoesAddress("host-192-168-1-23.isp.example", "192.168.1.23"))
        assertFalse(echoesAddress("pixel-8.lan", "192.168.1.23"))
    }

    private fun descriptionRequest(address: String, port: Int, target: String) = TcpRequest(
        address = address,
        port = port,
        request = String(Http.getRequest(HttpUrl(address, port, target)), Charsets.US_ASCII),
        timeoutMillis = DESCRIPTION_TIMEOUT_MILLIS,
        maxBytes = MAX_DESCRIPTION_BYTES,
    )

    private fun netBiosReply(name: String): ByteArray {
        val encodedName = byteArrayOf(32) + ByteArray(32) { 'A'.code.toByte() } + byteArrayOf(0)
        val entry = name.padEnd(15).toByteArray(Charsets.US_ASCII) + byteArrayOf(0, 0x04, 0)
        val data = byteArrayOf(1) + entry
        return byteArrayOf(0, 1, 0x84.toByte(), 0, 0, 0, 0, 1, 0, 0, 0, 0) + encodedName +
            byteArrayOf(0, 0x21, 0, 1, 0, 0, 0, 0, 0, data.size.toByte()) + data
    }
}
