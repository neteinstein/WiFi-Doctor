package com.neteinstein.wifidoctor.core.data.discovery

/** A resource record to write into a hand-built packet. Names are label lists, so labels may hold dots. */
internal sealed interface TestRecord {
    val name: List<String>

    data class A(override val name: List<String>, val address: String) : TestRecord

    data class Ptr(override val name: List<String>, val target: List<String>) : TestRecord

    data class Srv(override val name: List<String>, val port: Int, val target: List<String>) : TestRecord

    data class Txt(override val name: List<String>, val entries: List<String>) : TestRecord

    data class Raw(override val name: List<String>, val type: Int, val data: ByteArray) : TestRecord
}

/** `"_ipp._tcp.local"` → its labels. */
internal fun labels(dotted: String): List<String> = dotted.split('.')

/**
 * Writes DNS messages byte by byte, the way responders do: names compressed with pointers to
 * earlier occurrences (RFC 1035 §4.1.4) unless [compress] is off.
 */
internal class DnsPacketBuilder(private val id: Int = 0, private val flags: Int = RESPONSE_FLAGS, private val compress: Boolean = true) {
    private val questions = mutableListOf<Pair<List<String>, Int>>()
    private val answers = mutableListOf<TestRecord>()
    private val additionals = mutableListOf<TestRecord>()

    fun question(name: List<String>, type: Int) = apply { questions += name to type }

    fun answer(vararg records: TestRecord) = apply { answers += records }

    fun additional(vararg records: TestRecord) = apply { additionals += records }

    fun build(): ByteArray {
        val out = mutableListOf<Byte>()
        val offsets = mutableMapOf<List<String>, Int>()

        fun u8(value: Int) {
            out += value.toByte()
        }

        fun u16(value: Int) {
            u8(value ushr 8)
            u8(value)
        }

        fun name(labels: List<String>) {
            for (index in labels.indices) {
                val suffix = labels.drop(index).map { it.lowercase() }
                val pointer = offsets[suffix]
                if (compress && pointer != null) {
                    u16(0xC000 or pointer)
                    return
                }
                offsets[suffix] = out.size
                val bytes = labels[index].toByteArray(Charsets.UTF_8)
                u8(bytes.size)
                bytes.forEach { out += it }
            }
            u8(0)
        }

        fun record(record: TestRecord) {
            name(record.name)
            u16(
                when (record) {
                    is TestRecord.A -> DnsMessage.TYPE_A
                    is TestRecord.Ptr -> DnsMessage.TYPE_PTR
                    is TestRecord.Srv -> DnsMessage.TYPE_SRV
                    is TestRecord.Txt -> DnsMessage.TYPE_TXT
                    is TestRecord.Raw -> record.type
                },
            )
            u16(0x8001) // IN, with the mDNS cache-flush bit
            u16(0)
            u16(120) // TTL
            val lengthAt = out.size
            u16(0)
            when (record) {
                is TestRecord.A -> record.address.split('.').forEach { u8(it.toInt()) }

                is TestRecord.Ptr -> name(record.target)

                is TestRecord.Srv -> {
                    u16(0)
                    u16(0)
                    u16(record.port)
                    name(record.target)
                }

                is TestRecord.Txt -> record.entries.forEach { entry ->
                    val bytes = entry.toByteArray(Charsets.UTF_8)
                    u8(bytes.size)
                    bytes.forEach { out += it }
                }

                is TestRecord.Raw -> record.data.forEach { out += it }
            }
            val length = out.size - lengthAt - 2
            out[lengthAt] = (length ushr 8).toByte()
            out[lengthAt + 1] = length.toByte()
        }

        u16(id)
        u16(flags)
        u16(questions.size)
        u16(answers.size)
        u16(0)
        u16(additionals.size)
        questions.forEach { (name, type) ->
            name(name)
            u16(type)
            u16(DnsMessage.CLASS_IN)
        }
        answers.forEach(::record)
        additionals.forEach(::record)
        return out.toByteArray()
    }

    companion object {
        /** A response, authoritative: what mDNS responders send. */
        const val RESPONSE_FLAGS = 0x8400
    }
}

internal fun ptr(name: String, target: List<String>) = TestRecord.Ptr(labels(name), target)

internal fun srv(name: List<String>, port: Int, target: String) = TestRecord.Srv(name, port, labels(target))

internal fun txt(name: List<String>, vararg entries: String) = TestRecord.Txt(name, entries.toList())

internal fun a(name: String, address: String) = TestRecord.A(labels(name), address)

/** `"Living Room TV"`, `"_googlecast._tcp.local"` → the instance's full name. */
internal fun instance(name: String, serviceType: String): List<String> = listOf(name) + labels(serviceType)
