package org.neteinstein.wifidoctor.core.data.discovery

import java.util.Locale
import org.neteinstein.wifidoctor.core.model.DeviceObservation
import org.neteinstein.wifidoctor.core.model.DiscoverySource

/** The headers of a reply to an SSDP M-SEARCH. */
internal data class SsdpResponse(val location: String?, val server: String?, val searchTarget: String?, val usn: String?) {
    /** That a device answered at [address], and its type when the search target names one. */
    fun observation(address: String) = DeviceObservation(
        address = address,
        source = DiscoverySource.SSDP,
        services = setOfNotNull(searchTarget?.takeIf(::isDeviceType)),
    )
}

/** UPnP discovery (SSDP, UPnP Device Architecture 1.1 §1.3). Replies come by unicast to the searching port. */
internal object Ssdp {
    const val ADDRESS = "239.255.255.250"
    const val PORT = 1900

    /** UDA 1.1 §1.3.2: SSDP multicasts SHOULD use a TTL of 2. */
    const val TTL = 2

    /** Seconds devices may wait before answering; they spread their replies over it. */
    const val MAX_WAIT_SECONDS = 2

    /** Searches for every device and service. */
    val SEARCH_REQUEST: ByteArray = listOf(
        "M-SEARCH * HTTP/1.1",
        "HOST: $ADDRESS:$PORT",
        "MAN: \"ssdp:discover\"",
        "MX: $MAX_WAIT_SECONDS",
        "ST: ssdp:all",
        "",
        "",
    ).joinToString("\r\n").toByteArray(Charsets.US_ASCII)

    /** Reads a `200 OK` reply to a search; anything else (a NOTIFY, garbage) gives `null`. */
    fun parseResponse(packet: ByteArray): SsdpResponse? {
        val lines = String(packet, Charsets.UTF_8).split('\n').map { it.trimEnd('\r') }
        val status = lines.firstOrNull()?.split(' ')?.filter { it.isNotEmpty() }.orEmpty()
        if (status.size < 2 || !status[0].startsWith("HTTP/", ignoreCase = true) || status[1] != "200") return null
        val headers = parseHeaders(lines.drop(1))
        return SsdpResponse(
            location = headers["location"],
            server = headers["server"],
            searchTarget = headers["st"],
            usn = headers["usn"],
        )
    }
}

/** Whether an SSDP search target or UPnP type names a kind of device (`urn:…:device:MediaRenderer:1`, Roku's `roku:ecp`). */
internal fun isDeviceType(type: String): Boolean =
    type.contains(":device:", ignoreCase = true) || type.equals("roku:ecp", ignoreCase = true)

/** `Name: value` lines up to the first empty one, by lower-cased name; the first of repeated headers wins. */
internal fun parseHeaders(lines: List<String>): Map<String, String> {
    val headers = linkedMapOf<String, String>()
    for (line in lines) {
        if (line.isBlank()) break
        val colon = line.indexOf(':')
        if (colon <= 0) continue
        val name = line.substring(0, colon).trim().lowercase(Locale.ROOT)
        if (name !in headers) headers[name] = line.substring(colon + 1).trim()
    }
    return headers
}

/**
 * What a UPnP device description (the XML at an SSDP LOCATION) says about the root device, plus
 * the types of every device embedded in it. Read with tolerant text matching rather than an XML
 * parser, so it copes with the sloppy XML some devices serve and runs in plain JVM tests.
 */
internal data class UpnpDescription(
    val friendlyName: String?,
    val manufacturer: String?,
    val modelName: String?,
    val deviceTypes: List<String>,
) {
    fun observation(address: String) = DeviceObservation(
        address = address,
        source = DiscoverySource.SSDP,
        name = friendlyName,
        manufacturer = manufacturer,
        model = modelName,
        services = deviceTypes.toSet(),
    )

    companion object {
        /** `null` when [xml] holds no `<device>` at all. */
        fun parse(xml: String): UpnpDescription? {
            val deviceTags = DEVICE_TAG.findAll(xml).toList()
            val rootStart = deviceTags.firstOrNull { it.groupValues[1].isEmpty() } ?: return null
            // Depth of <device> nesting at each tag, so fields of embedded devices are not taken for the root's.
            val depthChanges = deviceTags.filter { it.range.first >= rootStart.range.first }
                .map { it.range.first to if (it.groupValues[1].isEmpty()) 1 else -1 }

            fun depthAt(position: Int): Int = depthChanges.filter { it.first < position }.sumOf { it.second }

            fun field(name: String): String? = elementRegex(name).findAll(xml)
                .filter { it.range.first > rootStart.range.first && depthAt(it.range.first) == 1 }
                .firstNotNullOfOrNull { xmlText(it.groupValues[1]).takeIf(String::isNotEmpty) }

            val deviceTypes = elementRegex("deviceType").findAll(xml)
                .mapNotNull { xmlText(it.groupValues[1]).takeIf(String::isNotEmpty) }
                .distinct()
                .toList()
            return UpnpDescription(field("friendlyName"), field("manufacturer"), field("modelName"), deviceTypes)
        }

        private val DEVICE_TAG = Regex("<(/?)(?:[\\w.-]+:)?device(?:\\s[^>]*)?>", RegexOption.IGNORE_CASE)

        private fun elementRegex(name: String) = Regex(
            "<(?:[\\w.-]+:)?$name(?:\\s[^>]*)?>(.*?)</(?:[\\w.-]+:)?$name\\s*>",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
        )
    }
}

/** The text of an XML element: CDATA kept as is, entities decoded, whitespace trimmed. */
internal fun xmlText(content: String): String {
    val text = StringBuilder()
    var index = 0
    while (index < content.length) {
        val cdataStart = content.indexOf(CDATA_START, index)
        if (cdataStart < 0) {
            text.append(unescapeXml(content.substring(index)))
            break
        }
        text.append(unescapeXml(content.substring(index, cdataStart)))
        val cdataEnd = content.indexOf(CDATA_END, cdataStart + CDATA_START.length).let { if (it < 0) content.length else it }
        text.append(content, cdataStart + CDATA_START.length, cdataEnd)
        index = cdataEnd + CDATA_END.length
    }
    return text.toString().trim()
}

/** Decodes the five predefined XML entities and numeric character references; unknown ones stay as they are. */
internal fun unescapeXml(text: String): String = XML_ENTITY.replace(text) { match ->
    val entity = match.groupValues[1]
    when {
        entity.startsWith("#x", ignoreCase = true) -> entity.substring(2).toIntOrNull(HEX_RADIX)?.toCodePointString()
        entity.startsWith("#") -> entity.substring(1).toIntOrNull()?.toCodePointString()
        else -> XML_ENTITIES[entity]
    } ?: match.value
}

/** `null` for numbers that are no Unicode character: too big, or a lone UTF-16 surrogate. */
private fun Int.toCodePointString(): String? = takeIf {
    Character.isValidCodePoint(it) && it !in Char.MIN_SURROGATE.code..Char.MAX_SURROGATE.code
}?.let { String(Character.toChars(it)) }

private const val CDATA_START = "<![CDATA["
private const val CDATA_END = "]]>"
private const val HEX_RADIX = 16
private val XML_ENTITY = Regex("&(#[xX][0-9a-fA-F]{1,6}|#[0-9]{1,7}|[a-zA-Z]+);")
private val XML_ENTITIES = mapOf("amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'")
