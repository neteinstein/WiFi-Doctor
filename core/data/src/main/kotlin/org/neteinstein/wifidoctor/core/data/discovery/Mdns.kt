package org.neteinstein.wifidoctor.core.data.discovery

import java.io.ByteArrayOutputStream
import java.util.Locale
import org.neteinstein.wifidoctor.core.model.DeviceObservation
import org.neteinstein.wifidoctor.core.model.DiscoverySource

/** What one multicast DNS response told: the devices it describes and the service types it lists. */
internal data class MdnsFindings(val observations: List<DeviceObservation>, val serviceTypes: Set<String>)

/**
 * Bonjour discovery (multicast DNS, RFC 6762, with DNS-SD, RFC 6763) through one-shot "legacy
 * unicast" queries: sent from an ephemeral port, so responders answer straight to that port
 * (RFC 6762 §6.7) and no multicast has to be received. The QU bit asks for a unicast answer too.
 */
internal object Mdns {
    const val ADDRESS = "224.0.0.251"
    const val PORT = 5353

    /** RFC 6762 §11: multicast DNS packets carry IP TTL 255. */
    const val TTL = 255

    /** The service types worth asking about: between them they name most home devices. */
    val SERVICE_TYPES = listOf(
        "_googlecast._tcp",
        "_airplay._tcp",
        "_raop._tcp",
        "_companion-link._tcp",
        "_apple-mobdev2._tcp",
        "_ipp._tcp",
        "_ipps._tcp",
        "_printer._tcp",
        "_pdl-datastream._tcp",
        "_uscan._tcp",
        "_http._tcp",
        "_smb._tcp",
        "_afpovertcp._tcp",
        "_adisk._tcp",
        "_workstation._tcp",
        "_ssh._tcp",
        "_sftp-ssh._tcp",
        "_device-info._tcp",
        "_spotify-connect._tcp",
        "_sonos._tcp",
        "_hap._tcp",
        "_homekit._tcp",
        "_matter._tcp",
        "_hue._tcp",
        "_androidtvremote2._tcp",
        "_amzn-wplay._tcp",
        "_rtsp._tcp",
        "_esphomelib._tcp",
        "_shelly._tcp",
    )

    /** DNS-SD's "which service types are there?" question (RFC 6763 §9). */
    val SERVICES_META_QUERY: DnsName = DnsName.of("_services._dns-sd._udp.local")

    /**
     * PTR questions for [serviceTypes] (and the meta query when [includeMetaQuery]), split into as
     * many packets as needed for each to stay well below the Wi-Fi MTU.
     */
    fun browseQueries(serviceTypes: Collection<String>, includeMetaQuery: Boolean, id: Int = 0): List<ByteArray> {
        val names =
            serviceTypes.distinct().map { DnsName.of("$it.$DOMAIN") } + listOfNotNull(SERVICES_META_QUERY.takeIf { includeMetaQuery })
        val packets = mutableListOf<List<DnsName>>()
        var packet = mutableListOf<DnsName>()
        var packetBytes = HEADER_BYTES
        names.forEach { name ->
            val questionBytes = name.labels.sumOf { it.toByteArray(Charsets.UTF_8).size + 1 } + QUESTION_OVERHEAD_BYTES
            if (packet.isNotEmpty() && packetBytes + questionBytes > MAX_QUERY_BYTES) {
                packets += packet
                packet = mutableListOf()
                packetBytes = HEADER_BYTES
            }
            packet += name
            packetBytes += questionBytes
        }
        if (packet.isNotEmpty()) packets += packet
        return packets.map { questions ->
            DnsMessage.query(id, questions.map { DnsQuestion(it, DnsMessage.TYPE_PTR, unicastResponse = true) })
        }
    }

    /** Asks a host, by unicast to its port 5353, for the name of [address] (Apple devices and Avahi answer). */
    fun reverseQuery(address: String, id: Int): ByteArray? = reverseName(address)?.let { name ->
        DnsMessage.query(id, listOf(DnsQuestion(name, DnsMessage.TYPE_PTR, unicastResponse = true)))
    }

    /**
     * Reads the devices a response describes. Each service instance becomes one observation at the
     * addresses of its SRV target (or [sourceAddress], the packet's sender, when none came along).
     * Host names announced on their own, and reverse-address answers, become observations too.
     */
    fun findings(message: DnsMessage, sourceAddress: String): MdnsFindings {
        if (!message.isResponse) return MdnsFindings(emptyList(), emptySet())
        val records = message.records
        val serviceTypes = records.filterIsInstance<DnsRecord.Ptr>()
            .filter { it.name == SERVICES_META_QUERY }
            .mapNotNullTo(linkedSetOf()) { record -> record.target.labels.takeIf { it.size >= 2 }?.let { serviceType(it[0], it[1]) } }
        val addressesByHost = records.filterIsInstance<DnsRecord.A>().groupBy({ it.name }, { it.address })
        val instances = records.mapNotNullTo(linkedSetOf()) { record ->
            when (record) {
                is DnsRecord.Ptr -> record.target.takeIf { record.name != SERVICES_META_QUERY }
                is DnsRecord.Srv, is DnsRecord.Txt -> record.name
                else -> null
            }?.takeIf { instanceServiceType(it) != null }
        }
        val observations = mutableListOf<DeviceObservation>()
        val hostsWithServices = mutableSetOf<DnsName>()
        instances.forEach { instance ->
            val serviceType = instanceServiceType(instance) ?: return@forEach
            val host = records.firstNotNullOfOrNull { (it as? DnsRecord.Srv)?.takeIf { srv -> srv.name == instance }?.target }
                ?.takeIf { it.labels.isNotEmpty() }
            val txt = records.firstNotNullOfOrNull { (it as? DnsRecord.Txt)?.takeIf { txt -> txt.name == instance }?.entries }.orEmpty()
            host?.let(hostsWithServices::add)
            val addresses = host?.let(addressesByHost::get).orEmpty().ifEmpty { listOf(sourceAddress) }
            addresses.distinct().forEach { address ->
                observations += DeviceObservation(
                    address = address,
                    source = DiscoverySource.MDNS,
                    name = instanceName(instance.labels.first(), txt),
                    hostname = host?.toString(),
                    manufacturer = txt.firstValue(MANUFACTURER_KEYS),
                    model = txt.firstValue(MODEL_KEYS)?.removeSurrounding("(", ")")?.trim()?.takeIf(String::isNotEmpty),
                    services = setOf(serviceType),
                )
            }
        }
        addressesByHost.filterKeys { it !in hostsWithServices && it.labels.isNotEmpty() }.forEach { (host, addresses) ->
            addresses.distinct().forEach { observations += DeviceObservation(it, DiscoverySource.MDNS, hostname = host.toString()) }
        }
        message.reverseHostnames().forEach { (address, hostname) ->
            observations += DeviceObservation(address, DiscoverySource.MDNS, hostname = hostname)
        }
        return MdnsFindings(observations, serviceTypes)
    }

    /** `Living Room TV._googlecast._tcp.local` → `_googlecast._tcp`. */
    private fun instanceServiceType(name: DnsName): String? =
        name.labels.takeIf { it.size >= INSTANCE_MIN_LABELS }?.let { serviceType(it[1], it[2]) }

    private fun serviceType(service: String, protocol: String): String? =
        "$service.$protocol".lowercase(Locale.ROOT).takeIf(SERVICE_TYPE::matches)

    /** A friendly name from the TXT record, else the instance name, unless it is only an identifier. */
    private fun instanceName(label: String, txt: Map<String, String>): String? = txt.firstValue(NAME_KEYS)
        ?: unescapeDnsLabel(label).replaceFirst(RAOP_PREFIX, "").trim().takeUnless { it.isEmpty() || IDENTIFIER.matches(it) }

    private fun Map<String, String>.firstValue(keys: List<String>): String? =
        keys.firstNotNullOfOrNull { key -> this[key]?.trim()?.takeIf(String::isNotEmpty) }

    private const val DOMAIN = "local"
    private const val HEADER_BYTES = 12

    /** The root label, the type and the class. */
    private const val QUESTION_OVERHEAD_BYTES = 5
    private const val MAX_QUERY_BYTES = 1_200
    private const val INSTANCE_MIN_LABELS = 4

    /** `fn`: Chromecast's friendly name; `friendly_name`: ESPHome's. */
    private val NAME_KEYS = listOf("fn", "friendly_name")

    /**
     * `md`: Google Cast and HomeKit; `model`: AirPlay and device-info; `am`: RAOP; `rpmd`: Apple's
     * companion link; `ty`, `product`, `usb_mdl`: printers (IPP Everywhere / Bonjour printing).
     */
    private val MODEL_KEYS = listOf("md", "model", "am", "rpmd", "ty", "product", "usb_mdl")
    private val MANUFACTURER_KEYS = listOf("usb_mfg", "mfg", "manufacturer")

    private val SERVICE_TYPE = Regex("_[a-z0-9][a-z0-9_-]{0,62}\\._(tcp|udp)")

    /** AirPlay audio (RAOP) instances are named `<MAC address>@<name>`. */
    private val RAOP_PREFIX = Regex("^[0-9A-Fa-f]{12}@")

    /** Matter node IDs, UUIDs, Amazon device IDs: nothing a person would call a device. */
    private val IDENTIFIER = Regex("[0-9A-Fa-f]{8,}(-[0-9A-Fa-f]+)*|amzn\\..*")
}

/**
 * Undoes DNS presentation escapes (`\032` is a space, `\.` a dot). Labels read off the wire are
 * already raw, but some responders put presentation-format names in them.
 */
internal fun unescapeDnsLabel(label: String): String {
    if ('\\' !in label) return label
    val bytes = ByteArrayOutputStream()
    var index = 0
    while (index < label.length) {
        val digits = label.substring(index + 1, minOf(index + DECIMAL_ESCAPE_LENGTH, label.length))
        val char = label[index]
        when {
            char == '\\' && digits.length == DECIMAL_ESCAPE_LENGTH - 1 && digits.all(Char::isDigit) && digits.toInt() <= MAX_BYTE -> {
                bytes.write(digits.toInt())
                index += DECIMAL_ESCAPE_LENGTH
            }

            char == '\\' && index + 1 < label.length -> {
                index++
                index += bytes.writeCodePoint(label, index)
            }

            else -> index += bytes.writeCodePoint(label, index)
        }
    }
    return String(bytes.toByteArray(), Charsets.UTF_8)
}

/** Writes the code point at [index] as UTF-8 and returns how many chars it took. */
private fun ByteArrayOutputStream.writeCodePoint(text: String, index: Int): Int {
    val count = Character.charCount(text.codePointAt(index))
    write(text.substring(index, index + count).toByteArray(Charsets.UTF_8))
    return count
}

private const val DECIMAL_ESCAPE_LENGTH = 4
private const val MAX_BYTE = 255
