package com.neteinstein.wifidoctor.core.data.discovery

import com.neteinstein.wifidoctor.core.model.intToIpv4
import com.neteinstein.wifidoctor.core.model.ipv4ToInt
import java.io.ByteArrayOutputStream
import java.util.Locale

/**
 * A DNS name as its labels. Labels are kept apart because a service instance label may itself
 * contain dots ("Mr. Smith's Mac"). Names compare without regard to ASCII case, as DNS does.
 */
internal class DnsName(val labels: List<String>) {
    private val key: List<String> = labels.map { it.lowercase(Locale.ROOT) }

    override fun equals(other: Any?): Boolean = other is DnsName && other.key == key

    override fun hashCode(): Int = key.hashCode()

    override fun toString(): String = labels.joinToString(".")

    companion object {
        /** Splits a dotted name ("_ipp._tcp.local"); not meant for names whose labels hold dots. */
        fun of(dotted: String): DnsName = DnsName(dotted.trimEnd('.').split('.').filter { it.isNotEmpty() })
    }
}

internal data class DnsQuestion(val name: DnsName, val type: Int, val unicastResponse: Boolean = false)

/** The resource records discovery cares about; anything else is kept as [Other]. */
internal sealed interface DnsRecord {
    val name: DnsName

    data class A(override val name: DnsName, val address: String) : DnsRecord

    data class Ptr(override val name: DnsName, val target: DnsName) : DnsRecord

    data class Srv(override val name: DnsName, val port: Int, val target: DnsName) : DnsRecord

    /** `key=value` strings; keys are lower-cased and the first occurrence of a key wins (RFC 6763 §6.4). */
    data class Txt(override val name: DnsName, val entries: Map<String, String>) : DnsRecord

    data class Other(override val name: DnsName, val type: Int) : DnsRecord
}

/** A parsed DNS (or multicast DNS) message: [records] holds the answer, authority and additional sections together. */
internal class DnsMessage(
    val id: Int,
    val isResponse: Boolean,
    val responseCode: Int,
    val questions: List<DnsQuestion>,
    val records: List<DnsRecord>,
) {
    companion object {
        const val TYPE_A = 1
        const val TYPE_PTR = 12
        const val TYPE_TXT = 16
        const val TYPE_SRV = 33
        const val CLASS_IN = 1

        private const val HEADER_SIZE = 12
        private const val FLAG_RESPONSE = 0x8000
        private const val FLAG_RECURSION_DESIRED = 0x0100
        private const val RESPONSE_CODE_MASK = 0x000F
        private const val UNICAST_RESPONSE_BIT = 0x8000
        private const val MAX_LABEL_BYTES = 63
        private const val IPV4_BYTES = 4

        /** Builds a query. Labels longer than DNS allows are cut. */
        fun query(id: Int, questions: List<DnsQuestion>, recursionDesired: Boolean = false): ByteArray {
            val out = ByteArrayOutputStream()
            out.writeShort(id)
            out.writeShort(if (recursionDesired) FLAG_RECURSION_DESIRED else 0)
            out.writeShort(questions.size)
            repeat(3) { out.writeShort(0) }
            questions.forEach { question ->
                question.name.labels.forEach { label ->
                    val bytes = label.toByteArray(Charsets.UTF_8).take(MAX_LABEL_BYTES).toByteArray()
                    out.write(bytes.size)
                    out.write(bytes)
                }
                out.write(0)
                out.writeShort(question.type)
                out.writeShort(CLASS_IN or if (question.unicastResponse) UNICAST_RESPONSE_BIT else 0)
            }
            return out.toByteArray()
        }

        /**
         * Parses [packet], or returns `null` when even its header or questions are unreadable. A record
         * that is cut short ends the parsing: the records before it are kept.
         */
        fun parse(packet: ByteArray): DnsMessage? {
            if (packet.size < HEADER_SIZE) return null
            val reader = PacketReader(packet)
            return try {
                val id = reader.u16()
                val flags = reader.u16()
                val questionCount = reader.u16()
                val recordCount = reader.u16() + reader.u16() + reader.u16()
                val questions = List(questionCount) {
                    val name = reader.name()
                    val type = reader.u16()
                    val questionClass = reader.u16()
                    DnsQuestion(name, type, unicastResponse = questionClass and UNICAST_RESPONSE_BIT != 0)
                }
                val records = mutableListOf<DnsRecord>()
                try {
                    repeat(recordCount) { records += reader.record() }
                } catch (_: MalformedPacketException) {
                    // Keep what was readable.
                }
                DnsMessage(id, flags and FLAG_RESPONSE != 0, flags and RESPONSE_CODE_MASK, questions, records)
            } catch (_: MalformedPacketException) {
                null
            }
        }

        private fun PacketReader.record(): DnsRecord {
            val name = name()
            val type = u16()
            u16() // class, with the mDNS cache-flush bit: not needed
            u32() // TTL
            val length = u16()
            val end = position + length
            if (end > size) throw MalformedPacketException()
            val record = when (type) {
                TYPE_A -> if (length == IPV4_BYTES) DnsRecord.A(name, intToIpv4(u32().toInt())) else DnsRecord.Other(name, type)

                TYPE_PTR -> DnsRecord.Ptr(name, name())

                TYPE_SRV -> {
                    u16() // priority
                    u16() // weight
                    val port = u16()
                    DnsRecord.Srv(name, port, name())
                }

                TYPE_TXT -> DnsRecord.Txt(name, txtEntries(end))

                else -> DnsRecord.Other(name, type)
            }
            position = end
            return record
        }

        private fun PacketReader.txtEntries(end: Int): Map<String, String> {
            val entries = linkedMapOf<String, String>()
            while (position < end) {
                val length = u8()
                if (position + length > end) throw MalformedPacketException()
                val text = String(bytes(length), Charsets.UTF_8)
                val key = text.substringBefore('=').lowercase(Locale.ROOT)
                if (key.isNotEmpty() && key !in entries) entries[key] = if ('=' in text) text.substringAfter('=') else ""
            }
            return entries
        }

        private fun ByteArrayOutputStream.writeShort(value: Int) {
            write(value ushr Byte.SIZE_BITS and BYTE_MASK)
            write(value and BYTE_MASK)
        }
    }
}

/** The PTR records of [this] message that map an IPv4 address back to a name, as address to host name. */
internal fun DnsMessage.reverseHostnames(): Map<String, String> = records
    .filterIsInstance<DnsRecord.Ptr>()
    .mapNotNull { record -> addressOfReverseName(record.name)?.let { it to record.target.toString() } }
    .filter { (_, hostname) -> hostname.isNotBlank() }
    .toMap()

/** `192.168.1.23` → `23.1.168.192.in-addr.arpa`. */
internal fun reverseName(address: String): DnsName? {
    if (ipv4ToInt(address) == null) return null
    return DnsName(address.split('.').reversed() + listOf("in-addr", "arpa"))
}

/** `23.1.168.192.in-addr.arpa` → `192.168.1.23`, or `null` for any other name. */
internal fun addressOfReverseName(name: DnsName): String? {
    val labels = name.labels
    if (labels.size != REVERSE_NAME_LABELS || name != DnsName(labels.take(IPV4_OCTETS) + listOf("in-addr", "arpa"))) return null
    val address = labels.take(IPV4_OCTETS).reversed().joinToString(".")
    return address.takeIf { ipv4ToInt(it) != null }
}

private const val IPV4_OCTETS = 4
private const val REVERSE_NAME_LABELS = 6
private const val BYTE_MASK = 0xFF

internal class MalformedPacketException : Exception()

/** Big-endian reader that throws [MalformedPacketException] instead of reading past the end. */
internal class PacketReader(private val packet: ByteArray) {
    var position = 0
    val size: Int get() = packet.size

    fun u8(): Int {
        if (position >= packet.size) throw MalformedPacketException()
        return packet[position++].toInt() and BYTE_MASK
    }

    fun u16(): Int = (u8() shl Byte.SIZE_BITS) or u8()

    fun u32(): Long = (u16().toLong() shl Short.SIZE_BITS) or u16().toLong()

    fun bytes(count: Int): ByteArray {
        if (count < 0 || position + count > packet.size) throw MalformedPacketException()
        return packet.copyOfRange(position, position + count).also { position += count }
    }

    /** Reads a possibly compressed name (RFC 1035 §4.1.4), refusing pointer loops and over-long names. */
    fun name(): DnsName {
        val labels = mutableListOf<String>()
        var cursor = position
        var jumps = 0
        var nameBytes = 0
        var resumeAt = -1
        while (true) {
            if (cursor >= packet.size) throw MalformedPacketException()
            val length = packet[cursor].toInt() and BYTE_MASK
            when (length and POINTER_MASK) {
                0 -> {
                    if (length == 0) {
                        position = if (resumeAt >= 0) resumeAt else cursor + 1
                        return DnsName(labels)
                    }
                    if (cursor + 1 + length > packet.size) throw MalformedPacketException()
                    nameBytes += length + 1
                    if (nameBytes > MAX_NAME_BYTES) throw MalformedPacketException()
                    labels += String(packet, cursor + 1, length, Charsets.UTF_8)
                    cursor += length + 1
                }

                POINTER_MASK -> {
                    if (cursor + 1 >= packet.size || ++jumps > MAX_POINTER_JUMPS) throw MalformedPacketException()
                    if (resumeAt < 0) resumeAt = cursor + 2
                    cursor = ((length and POINTER_OFFSET_MASK) shl Byte.SIZE_BITS) or (packet[cursor + 1].toInt() and BYTE_MASK)
                }

                else -> throw MalformedPacketException()
            }
        }
    }

    private companion object {
        const val POINTER_MASK = 0xC0
        const val POINTER_OFFSET_MASK = 0x3F
        const val MAX_POINTER_JUMPS = 64
        const val MAX_NAME_BYTES = 255
    }
}
