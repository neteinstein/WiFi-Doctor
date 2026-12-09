package org.neteinstein.wifidoctor.core.data.discovery

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test

class DnsMessageTest {
    @Test
    fun `builds a query that reads back with its id, questions and unicast-response bits`() {
        val query = DnsMessage.query(
            id = 0x1234,
            questions = listOf(
                DnsQuestion(DnsName.of("_ipp._tcp.local"), DnsMessage.TYPE_PTR, unicastResponse = true),
                DnsQuestion(DnsName.of("host.lan"), DnsMessage.TYPE_A),
            ),
        )

        assertEquals(0x12, query[0].toInt())
        assertEquals(0x34, query[1].toInt())
        assertEquals(0, query[2].toInt(), "no recursion for multicast DNS")
        val message = assertNotNull(DnsMessage.parse(query))
        assertEquals(0x1234, message.id)
        assertFalse(message.isResponse)
        assertEquals(
            listOf(
                DnsQuestion(DnsName.of("_ipp._tcp.local"), DnsMessage.TYPE_PTR, unicastResponse = true),
                DnsQuestion(DnsName.of("host.lan"), DnsMessage.TYPE_A, unicastResponse = false),
            ),
            message.questions,
        )
        assertEquals(emptyList(), message.records)
    }

    @Test
    fun `sets recursion desired for unicast DNS and cuts labels longer than 63 bytes`() {
        val query = DnsMessage.query(
            1,
            listOf(DnsQuestion(DnsName(listOf("x".repeat(80), "lan")), DnsMessage.TYPE_A)),
            recursionDesired = true,
        )

        assertEquals(0x01, query[2].toInt())
        assertEquals(63, query[12].toInt())
        assertEquals(DnsName(listOf("x".repeat(63), "lan")), DnsMessage.parse(query)?.questions?.single()?.name)
    }

    @Test
    fun `parses compressed answers and additional records of every kind`() {
        val tv = instance("Living Room TV", "_googlecast._tcp.local")
        val packet = DnsPacketBuilder(id = 7)
            .question(labels("_googlecast._tcp.local"), DnsMessage.TYPE_PTR)
            .answer(ptr("_googlecast._tcp.local", tv))
            .additional(
                srv(tv, 8009, "tv-1234.local"),
                txt(tv, "id=abc", "FN=Living Room TV", "fn=ignored duplicate", "flag", "=no key", "md=Chromecast"),
                a("tv-1234.local", "192.168.1.40"),
                TestRecord.Raw(labels("tv-1234.local"), 28, ByteArray(16)),
            )
            .build()

        val message = assertNotNull(DnsMessage.parse(packet))

        assertEquals(7, message.id)
        assertTrue(message.isResponse)
        assertEquals(0, message.responseCode)
        assertEquals(DnsName(tv), (message.records[0] as DnsRecord.Ptr).target)
        assertEquals(DnsRecord.Srv(DnsName(tv), 8009, DnsName.of("tv-1234.local")), message.records[1])
        assertEquals(
            mapOf("id" to "abc", "fn" to "Living Room TV", "flag" to "", "md" to "Chromecast"),
            (message.records[2] as DnsRecord.Txt).entries,
        )
        assertEquals(DnsRecord.A(DnsName.of("tv-1234.local"), "192.168.1.40"), message.records[3])
        assertEquals(DnsRecord.Other(DnsName.of("tv-1234.local"), 28), message.records[4])
    }

    @Test
    fun `keeps dots inside labels and compares names without regard to case`() {
        val name = instance("Mr. Smith's Mac", "_afpovertcp._tcp.local")
        val packet = DnsPacketBuilder().answer(ptr("_afpovertcp._tcp.local", name)).build()

        val target = (DnsMessage.parse(packet)?.records?.single() as DnsRecord.Ptr).target

        assertEquals(listOf("Mr. Smith's Mac", "_afpovertcp", "_tcp", "local"), target.labels)
        assertEquals("Mr. Smith's Mac._afpovertcp._tcp.local", target.toString())
        assertEquals(DnsName.of("_AFPOVERTCP._TCP.LOCAL"), DnsName.of("_afpovertcp._tcp.local."))
        assertEquals(DnsName.of("a.b").hashCode(), DnsName.of("A.B").hashCode())
        assertNotEquals(DnsName.of("a.b"), DnsName.of("a.c"))
        assertFalse(DnsName.of("a.b").equals("a.b"))
    }

    @Test
    fun `an A record of the wrong length is kept as another record`() {
        val packet = DnsPacketBuilder().answer(TestRecord.Raw(labels("host.local"), DnsMessage.TYPE_A, ByteArray(3))).build()

        assertEquals(DnsRecord.Other(DnsName.of("host.local"), DnsMessage.TYPE_A), DnsMessage.parse(packet)?.records?.single())
    }

    @Test
    fun `keeps the records read before one that is cut short`() {
        val packet = DnsPacketBuilder()
            .answer(a("one.local", "192.168.1.2"), a("two.local", "192.168.1.3"))
            .build()

        val message = assertNotNull(DnsMessage.parse(packet.copyOf(packet.size - 2)))

        assertEquals(listOf<DnsRecord>(DnsRecord.A(DnsName.of("one.local"), "192.168.1.2")), message.records)
    }

    @Test
    fun `a TXT string running past its record ends the parsing`() {
        val packet = DnsPacketBuilder().answer(
            TestRecord.Raw(labels("x.local"), DnsMessage.TYPE_TXT, byteArrayOf(9, 'a'.code.toByte())),
        ).build()

        assertEquals(emptyList(), DnsMessage.parse(packet)?.records)
    }

    @Test
    fun `never throws on malformed packets`() {
        val valid = DnsPacketBuilder().question(labels("a.local"), DnsMessage.TYPE_A).build()
        val header = valid.copyOf(12)
        val malformed = listOf(
            ByteArray(0),
            ByteArray(11),
            // The question is cut short.
            valid.copyOf(valid.size - 1),
            // A name that points at itself.
            header + byteArrayOf(0xC0.toByte(), 12, 0, 1, 0, 1),
            // A pointer past the end.
            header + byteArrayOf(0xC0.toByte(), 0x7F, 0, 1, 0, 1),
            // A pointer cut in half.
            header + byteArrayOf(0xC0.toByte()),
            // An extended label type (0x40), which DNS never uses.
            header + byteArrayOf(0x41, 'a'.code.toByte(), 0, 0, 1, 0, 1),
            // A label longer than the packet.
            header + byteArrayOf(20, 'a'.code.toByte()),
            // A name longer than 255 bytes.
            header + ByteArray(5) { 63 }.flatMap { listOf(it) + List(63) { 'a'.code.toByte() } }.toByteArray() + byteArrayOf(0, 0, 1, 0, 1),
        )

        malformed.forEach { assertNull(DnsMessage.parse(it), it.contentToString()) }
    }

    @Test
    fun `record data longer than the packet ends the parsing`() {
        val packet = DnsPacketBuilder().answer(a("x.local", "10.0.0.1")).build()
        // Claim 200 bytes of data.
        packet[packet.size - 6] = 0
        packet[packet.size - 5] = 200.toByte()

        assertEquals(emptyList(), DnsMessage.parse(packet)?.records)
    }

    @Test
    fun `maps addresses to reverse names and back`() {
        assertEquals(DnsName.of("23.1.168.192.in-addr.arpa"), reverseName("192.168.1.23"))
        assertNull(reverseName("fe80::1"))
        assertEquals("192.168.1.23", addressOfReverseName(DnsName.of("23.1.168.192.IN-ADDR.ARPA")))
        assertNull(addressOfReverseName(DnsName.of("23.1.168.in-addr.arpa")))
        assertNull(addressOfReverseName(DnsName.of("23.1.168.192.ip6.arpa")))
        assertNull(addressOfReverseName(DnsName.of("x.1.168.192.in-addr.arpa")))
    }

    @Test
    fun `reads host names from reverse lookup answers`() {
        val packet = DnsPacketBuilder()
            .answer(
                ptr("23.1.168.192.in-addr.arpa", labels("pixel-8.lan")),
                ptr("24.1.168.192.in-addr.arpa", emptyList()),
                ptr("_ipp._tcp.local", instance("Printer", "_ipp._tcp.local")),
            )
            .build()

        assertEquals(mapOf("192.168.1.23" to "pixel-8.lan"), DnsMessage.parse(packet)?.reverseHostnames())
    }
}
