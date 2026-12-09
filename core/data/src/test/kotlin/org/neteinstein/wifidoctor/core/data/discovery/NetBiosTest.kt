package org.neteinstein.wifidoctor.core.data.discovery

import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Test

class NetBiosTest {
    private val encodedWildcard = byteArrayOf(32) + "CKAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA".toByteArray(Charsets.US_ASCII) + byteArrayOf(0)

    private fun entry(name: String, suffix: Int, flags: Int = UNIQUE_ACTIVE): ByteArray =
        name.padEnd(15).toByteArray(Charsets.ISO_8859_1) + byteArrayOf(suffix.toByte(), (flags ushr 8).toByte(), flags.toByte())

    /** A node status response as Windows sends it: the name table, then statistics starting with the MAC address. */
    private fun response(
        vararg entries: ByteArray,
        flags: Int = 0x8400,
        type: Int = 0x21,
        questions: Int = 0,
        answers: Int = 1,
    ): ByteArray {
        val data = byteArrayOf(entries.size.toByte()) + entries.fold(ByteArray(0)) { acc, it -> acc + it } + ByteArray(46)
        val question = if (questions > 0) encodedWildcard + byteArrayOf(0, 0x21, 0, 1) else ByteArray(0)
        return byteArrayOf(0x12, 0x34, (flags ushr 8).toByte(), flags.toByte(), 0, questions.toByte(), 0, answers.toByte(), 0, 0, 0, 0) +
            question + encodedWildcard + byteArrayOf(0, type.toByte(), 0, 1, 0, 0, 0, 0, (data.size ushr 8).toByte(), data.size.toByte()) +
            data
    }

    @Test
    fun `asks for the name table of the wildcard name`() {
        val request = NetBios.nodeStatusRequest(0xABCD)

        assertEquals(50, request.size)
        val expected =
            byteArrayOf(0xAB.toByte(), 0xCD.toByte(), 0, 0, 0, 1, 0, 0, 0, 0, 0, 0) + encodedWildcard + byteArrayOf(0, 0x21, 0, 1)
        assertEquals(expected.toList(), request.toList())
    }

    @Test
    fun `the machine name is the first unique workstation name`() {
        val packet = response(
            entry("WORKGROUP", 0x00, flags = GROUP_ACTIVE),
            entry("OFFICE-PC", 0x20),
            entry("OFFICE-PC", 0x00),
            entry("OTHER", 0x00),
        )

        assertEquals("OFFICE-PC", NetBios.parseMachineName(packet))
    }

    @Test
    fun `skips a question section and blank names`() {
        assertEquals("NAS", NetBios.parseMachineName(response(entry("", 0x00), entry("NAS", 0x00), questions = 1)))
    }

    @Test
    fun `a table cut after the machine name is enough`() {
        val packet = response(entry("SAMBA", 0x00), entry("SAMBA", 0x20))

        assertEquals("SAMBA", NetBios.parseMachineName(packet.copyOf(packet.size - 46 - 10)))
    }

    @Test
    fun `no machine name in queries, other record types, empty or truncated tables`() {
        listOf(
            response(entry("PC", 0x00), flags = 0x0000),
            response(entry("PC", 0x00), answers = 0),
            response(entry("PC", 0x00), type = 0x20),
            response(entry("WORKGROUP", 0x00, flags = GROUP_ACTIVE), entry("PC", 0x20)),
            response(entry("PC", 0x00)).copyOf(60),
            ByteArray(5),
        ).forEach { assertNull(NetBios.parseMachineName(it)) }
    }

    private companion object {
        const val UNIQUE_ACTIVE = 0x0400
        const val GROUP_ACTIVE = 0x8400
    }
}
