package com.neteinstein.wifidoctor.core.data.discovery

import com.neteinstein.wifidoctor.core.model.DeviceObservation
import com.neteinstein.wifidoctor.core.model.DiscoverySource.MDNS
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test

class MdnsTest {
    private fun findings(packet: ByteArray, source: String = "192.168.1.99") =
        Mdns.findings(assertNotNull(DnsMessage.parse(packet)), source)

    @Test
    fun `one browse query asks for every common service type and the list of all types, by unicast`() {
        val queries = Mdns.browseQueries(Mdns.SERVICE_TYPES, includeMetaQuery = true, id = 9)

        val message = assertNotNull(DnsMessage.parse(queries.single()))
        assertEquals(9, message.id)
        assertEquals(Mdns.SERVICE_TYPES.size + 1, message.questions.size)
        assertTrue(message.questions.all { it.type == DnsMessage.TYPE_PTR && it.unicastResponse })
        assertEquals(DnsName.of("_googlecast._tcp.local"), message.questions.first().name)
        assertEquals(Mdns.SERVICES_META_QUERY, message.questions.last().name)
        assertTrue(queries.single().size < 1_200)
    }

    @Test
    fun `splits many service types over packets that stay below the MTU`() {
        val types = (1..120).map { "_service-number-$it._tcp" } + "_service-number-1._tcp"

        val queries = Mdns.browseQueries(types, includeMetaQuery = false)

        assertTrue(queries.size > 1)
        assertTrue(queries.all { it.size <= 1_200 })
        val asked = queries.flatMap { assertNotNull(DnsMessage.parse(it)).questions.map { question -> question.name.toString() } }
        assertEquals(types.distinct().map { "$it.local" }, asked)
    }

    @Test
    fun `builds a unicast reverse-address query`() {
        val message = assertNotNull(DnsMessage.parse(assertNotNull(Mdns.reverseQuery("192.168.1.23", 5))))

        assertEquals(5, message.id)
        assertEquals(
            DnsQuestion(DnsName.of("23.1.168.192.in-addr.arpa"), DnsMessage.TYPE_PTR, unicastResponse = true),
            message.questions.single(),
        )
        assertNull(Mdns.reverseQuery("not an address", 5))
    }

    @Test
    fun `reads a Chromecast's friendly name, model and host from its TXT, SRV and A records`() {
        val cast = instance("Chromecast-Ultra-1f0b2c3d4e5f60718293a4b5c6d7e8f9", "_googlecast._tcp.local")
        val packet = DnsPacketBuilder()
            .answer(ptr("_googlecast._tcp.local", cast))
            .additional(
                txt(cast, "id=1f0b2c3d", "md=Chromecast Ultra", "fn=Living Room TV", "ca=4101"),
                srv(cast, 8009, "1f0b2c3d-4e5f-6071-8293-a4b5c6d7e8f9.local"),
                a("1f0b2c3d-4e5f-6071-8293-a4b5c6d7e8f9.local", "192.168.1.40"),
            )
            .build()

        val result = findings(packet)

        assertEquals(
            listOf(
                DeviceObservation(
                    address = "192.168.1.40",
                    source = MDNS,
                    name = "Living Room TV",
                    hostname = "1f0b2c3d-4e5f-6071-8293-a4b5c6d7e8f9.local",
                    model = "Chromecast Ultra",
                    services = setOf("_googlecast._tcp"),
                ),
            ),
            result.observations,
        )
        assertEquals(emptySet(), result.serviceTypes)
    }

    @Test
    fun `reads an Apple TV's AirPlay and RAOP instances, dropping the MAC address prefix of RAOP names`() {
        val airplay = instance("Living Room", "_airplay._tcp.local")
        val raop = instance("A1B2C3D4E5F6@Living Room", "_raop._tcp.local")
        val packet = DnsPacketBuilder()
            .answer(ptr("_airplay._tcp.local", airplay), ptr("_raop._tcp.local", raop))
            .additional(
                txt(airplay, "model=AppleTV6,2", "manufacturer=Apple Inc."),
                srv(airplay, 7000, "Living-Room.local"),
                txt(raop, "am=AppleTV6,2"),
                srv(raop, 7000, "Living-Room.local"),
                a("Living-Room.local", "192.168.1.41"),
            )
            .build()

        val observations = findings(packet).observations

        assertEquals(listOf("Living Room", "Living Room"), observations.map { it.name })
        assertEquals(listOf("AppleTV6,2", "AppleTV6,2"), observations.map { it.model })
        assertEquals(listOf("Apple Inc.", null), observations.map { it.manufacturer })
        assertEquals(listOf(setOf("_airplay._tcp"), setOf("_raop._tcp")), observations.map { it.services })
        assertTrue(observations.all { it.address == "192.168.1.41" && it.hostname == "Living-Room.local" })
    }

    @Test
    fun `reads a printer's model and maker from its Bonjour printing keys`() {
        val ipp = instance("HP LaserJet Pro M404dn [1A2B3C]", "_ipp._tcp.local")
        val pdl = instance("Office Printer", "_pdl-datastream._tcp.local")
        val scanner = instance("Scanner", "_uscan._tcp.local")
        val packet = DnsPacketBuilder()
            .answer(
                txt(ipp, "txtvers=1", "ty=HP LaserJet Pro M404dn", "product=(HP LaserJet Pro M404dn)", "usb_MFG=HP", "usb_MDL=LaserJet"),
            )
            .answer(txt(pdl, "product=(Brother HL-L2350DW)"), txt(scanner, "mfg=Canon", "usb_MDL=PIXMA"))
            .build()

        val observations = findings(packet, source = "192.168.1.50").observations

        assertEquals(listOf("HP LaserJet Pro M404dn", "Brother HL-L2350DW", "PIXMA"), observations.map { it.model })
        assertEquals(listOf("HP", null, "Canon"), observations.map { it.manufacturer })
        assertEquals(listOf("HP LaserJet Pro M404dn [1A2B3C]", "Office Printer", "Scanner"), observations.map { it.name })
        // No SRV record came along: the packet's sender is the device.
        assertTrue(observations.all { it.address == "192.168.1.50" && it.hostname == null })
    }

    @Test
    fun `reads Mac and companion-link models`() {
        val info = instance("Ana's MacBook Pro", "_device-info._tcp.local")
        val companion = instance("Ana's iPhone", "_companion-link._tcp.local")
        val packet = DnsPacketBuilder().answer(txt(info, "model=MacBookPro18,1", "osxvers=23"), txt(companion, "rpMd=iPhone15,2")).build()

        assertEquals(listOf("MacBookPro18,1", "iPhone15,2"), findings(packet).observations.map { it.model })
    }

    @Test
    fun `unescapes presentation-format instance names`() {
        val packet = DnsPacketBuilder().answer(
            ptr("_googlecast._tcp.local", instance("Living\\032Room\\032TV", "_googlecast._tcp.local")),
        ).build()

        assertEquals("Living Room TV", findings(packet).observations.single().name)
    }

    @Test
    fun `drops names that are only identifiers, and ESPHome friendly names win`() {
        val matter = instance("A1B2C3D4E5F60718-0000000000000001", "_matter._tcp.local")
        val amazon = instance("amzn.dmgr:9A8B7C6D5E4F", "_amzn-wplay._tcp.local")
        val esp = instance("plug-kitchen", "_esphomelib._tcp.local")
        val blank = instance(" ", "_http._tcp.local")
        val packet = DnsPacketBuilder()
            .answer(ptr("_matter._tcp.local", matter), ptr("_amzn-wplay._tcp.local", amazon), ptr("_http._tcp.local", blank))
            .answer(txt(esp, "friendly_name=Kitchen Plug", "md= "))
            .build()

        val observations = findings(packet).observations

        assertEquals(listOf(null, null, null, "Kitchen Plug"), observations.map { it.name })
        assertEquals(listOf(null, null, null, null), observations.map { it.model })
    }

    @Test
    fun `lists the service types announced in answer to the meta query, normalised`() {
        val packet = DnsPacketBuilder()
            .answer(
                TestRecord.Ptr(Mdns.SERVICES_META_QUERY.labels, labels("_Nvstream._TCP.local")),
                TestRecord.Ptr(Mdns.SERVICES_META_QUERY.labels, labels("_sleep-proxy._udp.local")),
                TestRecord.Ptr(Mdns.SERVICES_META_QUERY.labels, labels("not-a-service._tcp.local")),
                TestRecord.Ptr(Mdns.SERVICES_META_QUERY.labels, labels("_x._sctp.local")),
                TestRecord.Ptr(Mdns.SERVICES_META_QUERY.labels, labels("local")),
            )
            .build()

        val result = findings(packet)

        assertEquals(setOf("_nvstream._tcp", "_sleep-proxy._udp"), result.serviceTypes)
        assertEquals(emptyList(), result.observations)
    }

    @Test
    fun `reports host names announced on their own, and reverse-address answers`() {
        val packet = DnsPacketBuilder()
            .answer(a("Anas-iPhone.local", "192.168.1.60"), a("Anas-iPhone.local", "192.168.1.61"), a("Anas-iPhone.local", "192.168.1.60"))
            .answer(ptr("70.1.168.192.in-addr.arpa", labels("Office-Mac.local")))
            .build()

        assertEquals(
            listOf(
                DeviceObservation("192.168.1.60", MDNS, hostname = "Anas-iPhone.local"),
                DeviceObservation("192.168.1.61", MDNS, hostname = "Anas-iPhone.local"),
                DeviceObservation("192.168.1.70", MDNS, hostname = "Office-Mac.local"),
            ),
            findings(packet).observations,
        )
    }

    @Test
    fun `reports a service at each address of its host`() {
        val nas = instance("Storage", "_smb._tcp.local")
        val packet = DnsPacketBuilder()
            .answer(srv(nas, 445, "nas.local"), a("nas.local", "192.168.1.5"), a("nas.local", "10.8.0.1"))
            .build()

        assertEquals(listOf("192.168.1.5", "10.8.0.1"), findings(packet).observations.map { it.address })
    }

    @Test
    fun `ignores queries`() {
        val packet = DnsPacketBuilder(flags = 0).answer(a("host.local", "192.168.1.2")).build()

        assertEquals(MdnsFindings(emptyList(), emptySet()), findings(packet))
    }

    @Test
    fun `undoes DNS presentation escapes`() {
        assertEquals("Living Room TV", unescapeDnsLabel("Living\\032Room\\032TV"))
        assertEquals("a.b\\c", unescapeDnsLabel("a\\.b\\\\c"))
        assertEquals("Ana’s TV", unescapeDnsLabel("Ana\\226\\128\\153s TV"))
        assertEquals("999 🎵", unescapeDnsLabel("\\999 🎵"))
        assertEquals("trailing\\", unescapeDnsLabel("trailing\\"))
        assertEquals("1", unescapeDnsLabel("\\1"))
        assertEquals("plain", unescapeDnsLabel("plain"))
    }
}
