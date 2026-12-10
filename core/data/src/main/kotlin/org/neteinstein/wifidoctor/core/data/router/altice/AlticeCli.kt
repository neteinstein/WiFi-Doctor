package org.neteinstein.wifidoctor.core.data.router.altice

import org.neteinstein.wifidoctor.core.model.RouterAccessType
import org.neteinstein.wifidoctor.core.model.RouterLine

/** A Wi-Fi station associated with the FiberGateway. */
internal data class AlticeStation(val macAddress: String, val rssiDbm: Int? = null)

/** A DHCP lease: an address the FiberGateway handed out, whether or not the device is still there. */
internal data class AlticeLease(val macAddress: String, val ipAddress: String?, val hostName: String?)

/**
 * Parses the FiberGateway command line's tables (`|`-separated, with a header row). The formats come
 * from open-source clients tested on the GR241AG and GR141DG; anything else reads as "not understood"
 * (`null`), never as "nothing there".
 */
internal object AlticeCli {
    /** Associated stations of one radio; `null` when the output is an error or not a known table. */
    fun stations(output: String): List<AlticeStation>? {
        val text = clean(output) ?: return null
        val stations = linkedMapOf<String, AlticeStation>()
        var recognized = false
        var columns: List<String>? = null
        text.lineSequence().filter { '|' in it }.forEach { line ->
            val cells = cells(line)
            val keys = cells.map(::key)
            if (MAC.find(line) == null && keys.any { it in STATION_MAC_HEADERS }) {
                columns = keys
                recognized = true
                return@forEach
            }
            val header = columns
            val station = if (header != null && header.size == cells.size) {
                tableStation(header, cells)
            } else {
                ASSOCIATION_ROW.find(line)?.let { match ->
                    recognized = true
                    mac(match.groupValues[1])?.takeIf { match.groupValues[2].equals("yes", ignoreCase = true) }?.let(::AlticeStation)
                }
            }
            if (station != null) stations[station.macAddress] = station
        }
        if (recognized) return stations.values.toList()
        return if (NO_STATIONS.containsMatchIn(text) && MAC.find(text) == null) emptyList() else null
    }

    /** DHCP leases by MAC; `null` when the output is an error or not a known table. */
    fun leases(output: String): Map<String, AlticeLease>? {
        val text = clean(output) ?: return null
        var columns: List<String>? = null
        val leases = linkedMapOf<String, AlticeLease>()
        text.lineSequence().filter { '|' in it }.forEach { line ->
            val cells = cells(line)
            val keys = cells.map(::key)
            if (MAC.find(line) == null && keys.any { it in MAC_HEADERS } && keys.any { it in IP_HEADERS }) {
                columns = keys
                return@forEach
            }
            val header = columns ?: return@forEach
            if (header.size != cells.size) return@forEach
            val mac = header.indexOfFirst { it in MAC_HEADERS }.let { mac(cells[it]) } ?: return@forEach
            val ip = header.indexOfFirst { it in IP_HEADERS }.let { cells[it] }.takeIf { IPV4.matches(it) }
            val name = header.indexOfFirst { it in NAME_HEADERS }.takeIf { it >= 0 }?.let { cells[it] }?.takeIf { it !in BLANK }
            leases[mac] = AlticeLease(mac, ip, name)
        }
        if (columns != null) return leases
        return if (NO_LEASES.containsMatchIn(text) && MAC.find(text) == null) emptyMap() else null
    }

    /** `statistics/optical/show --option=all`: link status and optical levels, when the firmware has them. */
    fun optical(output: String): RouterLine? {
        val text = clean(output) ?: return null
        var isUp: Boolean? = null
        var rx: Double? = null
        var tx: Double? = null
        text.lineSequence().forEach { line ->
            when {
                "link status" in line.lowercase() -> isUp = "up" in line.substringAfter(':', line).lowercase()

                "received optical level" in line.lowercase() -> rx = NUMBER.find(line.substringAfter("Level"))?.value?.toDoubleOrNull()

                // "Transmited" is how the firmware spells it.
                TRANSMITTED.containsMatchIn(line) -> tx = NUMBER.find(line.substringAfter("Level"))?.value?.toDoubleOrNull()
            }
        }
        if (isUp == null && rx == null && tx == null) return null
        return RouterLine(accessType = RouterAccessType.FIBRE, isUp = isUp, opticalRxDbm = rx, opticalTxDbm = tx)
    }

    /** `aa-bb-cc-dd-ee-ff`, `aabb.ccdd.eeff` and the like → `AA:BB:CC:DD:EE:FF`. */
    fun mac(value: String): String? {
        val compact = value.trim().replace(":", "").replace("-", "").replace(".", "")
        if (!HEX12.matches(compact)) return null
        return compact.uppercase().chunked(2).joinToString(":")
    }

    private fun tableStation(columns: List<String>, cells: List<String>): AlticeStation? {
        val macIndex = STATION_MAC_HEADERS.firstNotNullOfOrNull { header -> columns.indexOf(header).takeIf { it >= 0 } } ?: return null
        val mac = mac(cells[macIndex]) ?: return null
        val connected = columns.indexOfFirst { it in CONNECTED_HEADERS }.takeIf { it >= 0 }?.let { cells[it].trim().lowercase() }
        if (connected != null && connected != "yes") return null
        val rssi = columns.indexOfFirst { it in RSSI_HEADERS }.takeIf { it >= 0 }
            ?.let { NUMBER.find(cells[it])?.value?.toDoubleOrNull()?.toInt() }
            ?.takeIf { it in MIN_RSSI until 0 }
        return AlticeStation(mac, rssi)
    }

    /** Without escape codes and carriage returns; `null` when the router rejected the command. */
    private fun clean(output: String): String? {
        val text = output.replace(ANSI, "").replace("\r", "")
        return text.takeUnless { ERROR.containsMatchIn(it) }
    }

    private fun cells(line: String): List<String> = line.trim().trim('|').split('|').map { it.trim() }

    private fun key(cell: String): String = cell.lowercase().filter { it.isLetterOrDigit() }

    private const val MIN_RSSI = -120
    private val ANSI = Regex("""\u001B\[[0-9;]*[A-Za-z]""")
    private val ERROR = Regex(
        listOf(
            "unknown command", "invalid command", "command not found", "permission denied", "access denied",
            "not authorized", "unsupported command", "syntax error", """^\s*usage:""", "ERR::",
        ).joinToString("|"),
        setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE),
    )
    private val MAC = Regex("""(?<![0-9a-fA-F])(?:[0-9a-fA-F]{2}[:-]){5}[0-9a-fA-F]{2}(?![0-9a-fA-F])""")
    private val HEX12 = Regex("[0-9a-fA-F]{12}")
    private val IPV4 = Regex("""\d{1,3}(?:\.\d{1,3}){3}""")
    private val NUMBER = Regex("""-?\d+(?:\.\d+)?""")
    private val TRANSMITTED = Regex("""transmit+ed optical level""", RegexOption.IGNORE_CASE)
    private val ASSOCIATION_ROW = Regex("""((?:[0-9a-fA-F]{2}[:-]){5}[0-9a-fA-F]{2})\s*\|\s*(yes|no)\s*(?:\||$)""", RegexOption.IGNORE_CASE)
    private val NO_STATIONS =
        Regex(
            """\bno (?:connected )?(?:stations|clients)\b|\b(?:station|client)s?\s*(?:count|number)?\s*[:=]\s*0\b""",
            RegexOption.IGNORE_CASE,
        )
    private val NO_LEASES = Regex("""\bno (?:dhcp )?leases\b|\bleases?\s*(?:count)?\s*[:=]\s*0\b""", RegexOption.IGNORE_CASE)

    /** Station MAC columns, most specific first (a table may also list the access point's BSSID). */
    private val STATION_MAC_HEADERS = listOf("stationmac", "clientmac", "stationaddress", "macaddress", "mac")
    private val MAC_HEADERS = setOf("mac", "macaddress", "clientmac", "stationmac", "stationaddress")
    private val IP_HEADERS = setOf("ip", "ipaddress", "ipv4address", "clientip")
    private val NAME_HEADERS = setOf("hostname", "clientname", "devicename", "host")
    private val RSSI_HEADERS = setOf("rssi", "rssidbm", "signal", "signalstrength", "signaldbm")
    private val CONNECTED_HEADERS = setOf(
        "associated", "association", "connected", "authenticated", "auth",
        "authentication", "isassociated", "isconnected", "associationstatus",
    )
    private val BLANK = setOf("", "-", "*", "N/A")
}
