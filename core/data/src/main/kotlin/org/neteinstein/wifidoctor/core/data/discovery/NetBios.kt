package org.neteinstein.wifidoctor.core.data.discovery

/**
 * NetBIOS node status ("NBSTAT", RFC 1002 §4.2.17–18): asks one host on UDP port 137 for its name
 * table, which Windows PCs, Samba file servers and many NAS answer with their machine name.
 */
internal object NetBios {
    const val PORT = 137

    /** A node status request for the wildcard name `*`. */
    fun nodeStatusRequest(transactionId: Int): ByteArray {
        val header = byteArrayOf(
            (transactionId ushr Byte.SIZE_BITS).toByte(),
            transactionId.toByte(),
            0, 0, // flags: a plain query, not a broadcast
            0, 1, // one question
            0, 0, 0, 0, 0, 0,
        )
        val name = ByteArray(NAME_LENGTH).also { it[0] = '*'.code.toByte() }
        // First-level encoding: each nibble of the 16-byte name becomes a letter from 'A'.
        val encodedName = name.flatMap { byte ->
            listOf((byte.toInt() ushr NIBBLE_BITS and NIBBLE_MASK) + 'A'.code, (byte.toInt() and NIBBLE_MASK) + 'A'.code)
        }.map { it.toByte() }
        val question =
            byteArrayOf(ENCODED_NAME_LENGTH.toByte()) + encodedName + byteArrayOf(0, 0, TYPE_NBSTAT.toByte(), 0, CLASS_IN.toByte())
        return header + question
    }

    /** The machine name from a node status response: its first unique name with the "workstation" (0x00) suffix. */
    fun parseMachineName(packet: ByteArray): String? = try {
        val reader = PacketReader(packet)
        reader.u16() // transaction ID
        val flags = reader.u16()
        val questionCount = reader.u16()
        val answerCount = reader.u16()
        reader.u16()
        reader.u16()
        if (flags and FLAG_RESPONSE == 0 || answerCount == 0) return null
        repeat(questionCount) {
            reader.name()
            reader.u32()
        }
        reader.name()
        val type = reader.u16()
        reader.u16() // class
        reader.u32() // TTL
        reader.u16() // data length
        if (type != TYPE_NBSTAT) return null
        repeat(reader.u8()) {
            val name = String(reader.bytes(NAME_LENGTH - 1), Charsets.ISO_8859_1).trimEnd(' ', '\u0000')
            val suffix = reader.u8()
            val nameFlags = reader.u16()
            if (suffix == WORKSTATION_SUFFIX && nameFlags and FLAG_GROUP_NAME == 0 && name.isNotBlank()) return name
        }
        null
    } catch (_: MalformedPacketException) {
        null
    }

    private const val NAME_LENGTH = 16
    private const val ENCODED_NAME_LENGTH = 32
    private const val NIBBLE_BITS = 4
    private const val NIBBLE_MASK = 0x0F
    private const val TYPE_NBSTAT = 0x21
    private const val CLASS_IN = 0x01
    private const val FLAG_RESPONSE = 0x8000
    private const val FLAG_GROUP_NAME = 0x8000
    private const val WORKSTATION_SUFFIX = 0x00
}
