package org.neteinstein.wifidoctor.core.data.router.sagemcom

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import org.neteinstein.wifidoctor.core.model.RouterAccessType
import org.neteinstein.wifidoctor.core.model.RouterClient
import org.neteinstein.wifidoctor.core.model.RouterClientLink
import org.neteinstein.wifidoctor.core.model.RouterInfo
import org.neteinstein.wifidoctor.core.model.RouterLine
import org.neteinstein.wifidoctor.core.model.RouterRadio
import org.neteinstein.wifidoctor.core.model.RouterSnapshot
import org.neteinstein.wifidoctor.core.model.WifiBand

/**
 * Reads the Broadband Forum TR-181 data model Sagemcom firmware exposes over JSON-req. Units follow
 * TR-181: optical levels in thousandths of a dBm, DSL margins and attenuation in tenths of a dB, rates
 * in kbit/s, transmit power as a percentage (-1 meaning automatic). Every field is optional.
 */
internal object SagemcomMapper {
    /** What one snapshot reads, in this order. */
    val XPATHS = listOf(
        SagemcomXpath("Device/DeviceInfo"),
        SagemcomXpath("Device/Hosts/Hosts", buildJsonObject { putJsonObject("capability-flags") { put("interface", true) } }),
        SagemcomXpath("Device/WiFi/Radios"),
        SagemcomXpath("Device/WiFi/SSIDs"),
        SagemcomXpath("Device/WiFi/AccessPoints"),
        SagemcomXpath("Device/Optical/Interfaces"),
        SagemcomXpath("Device/DSL/Lines"),
        SagemcomXpath("Device/DSL/Channels"),
    )

    private const val DEVICE_INFO = 0
    private const val HOSTS = 1
    private const val RADIOS = 2
    private const val SSIDS = 3
    private const val ACCESS_POINTS = 4
    private const val OPTICAL = 5
    private const val DSL_LINES = 6
    private const val DSL_CHANNELS = 7

    /** [values] holds one value per [XPATHS] entry, `null` where the firmware had none. */
    fun snapshot(values: List<JsonElement?>): RouterSnapshot {
        val radios = values.getOrNull(RADIOS).asArray()
        val ssids = values.getOrNull(SSIDS).asArray()
        val accessPoints = values.getOrNull(ACCESS_POINTS).asArray()
        return RouterSnapshot(
            info = info(values.getOrNull(DEVICE_INFO)),
            line = line(
                values.getOrNull(OPTICAL).asArray(),
                values.getOrNull(DSL_LINES).asArray(),
                values.getOrNull(DSL_CHANNELS).asArray(),
            ),
            radios = radios.map { radio(it, ssids) },
            clients = clients(values.getOrNull(HOSTS).asArray(), accessPoints, ssids, radios),
        )
    }

    /** `Device/DeviceInfo` comes back wrapped in its own name: `{"DeviceInfo": {…}}`. */
    fun info(value: JsonElement?): RouterInfo {
        val wrapper = value.asObject() ?: return RouterInfo()
        val info = wrapper["DeviceInfo"].asObject() ?: wrapper
        return RouterInfo(
            model = info.text("ModelNumber") ?: info.text("ProductClass") ?: info.text("ModelName"),
            manufacturer = info.text("Manufacturer") ?: MANUFACTURER,
            firmware = info.text("SoftwareVersion") ?: info.text("ExternalFirmwareVersion"),
            uptimeSeconds = info.long("UpTime")?.takeIf { it >= 0 },
        )
    }

    fun radio(radio: JsonObject, ssids: List<JsonObject>): RouterRadio {
        val configuredWidth = radio.text("OperatingChannelBandwidth")
        val reference = radio.reference()
        return RouterRadio(
            band = band(radio.text("OperatingFrequencyBand")),
            isEnabled = radio.bool("Enable"),
            channel = radio.long("Channel")?.toInt()?.takeIf { it > 0 },
            isAutoChannel = radio.bool("AutoChannelEnable"),
            widthMhz = megahertz(radio.text("CurrentOperatingChannelBandwidth")) ?: megahertz(configuredWidth),
            isAutoWidth = configuredWidth?.equals("Auto", ignoreCase = true),
            transmitPowerPercent = radio.long("TransmitPower")?.toInt()?.takeIf { it in 0..FULL_POWER },
            standards = radio.text("OperatingStandards")?.split(',', '/', ' ')?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty(),
            ssids = ssids.filter { ssid -> ssid.text("LowerLayers")?.let { refersTo(it, reference) } == true }
                .mapNotNull { it.text("SSID") }
                .distinct(),
        )
    }

    fun clients(
        hosts: List<JsonObject>,
        accessPoints: List<JsonObject>,
        ssids: List<JsonObject>,
        radios: List<JsonObject>,
    ): List<RouterClient> {
        val stations = stations(accessPoints, ssids, radios)
        return hosts.map { host ->
            val mac = host.text("PhysAddress")?.uppercase()
            val station = mac?.let(stations::get)
            val layer1 = host.text("Layer1Interface").orEmpty()
            // Only an SSID reference leads to a radio: an Ethernet port's `[@uid='1']` is not SSID 1.
            val radioOfSsid = layer1.takeIf { SSID_REFERENCE in it.lowercase() }
                ?.let { ssids.select(it) }
                ?.text("LowerLayers")
                ?.let { radios.select(it) }
            RouterClient(
                macAddress = mac,
                ipAddress = host.text("IPAddress"),
                name = host.text("UserFriendlyName") ?: host.text("UserHostName") ?: host.text("HostName"),
                link = link(host.text("InterfaceType"), layer1, station != null),
                band = station?.band ?: band(radioOfSsid?.text("OperatingFrequencyBand")),
                rssiDbm = station?.rssiDbm,
                downlinkRateKbps = station?.downlinkKbps,
                uplinkRateKbps = station?.uplinkKbps,
                isActive = host.bool("Active") ?: (station != null),
            )
        }
    }

    /** Fibre when an optical interface is there, else DSL when a line is; `null` for a router that reports neither. */
    fun line(optical: List<JsonObject>, dslLines: List<JsonObject>, dslChannels: List<JsonObject>): RouterLine? {
        optical.firstOrNull { it.bool("Enable") != false }?.let { fibre ->
            val isUp = status(fibre.text("Status"))
            val hasSignal = isUp != false
            return RouterLine(
                accessType = RouterAccessType.FIBRE,
                isUp = isUp,
                opticalRxDbm = fibre.long("OpticalSignalLevel")?.takeIf { hasSignal }?.let(::dbm),
                opticalTxDbm = fibre.long("TransmitOpticalLevel")?.takeIf { hasSignal }?.let(::dbm),
            )
        }
        val dsl = dslLines.firstOrNull { it.bool("Enable") != false && it.text("Status") != NOT_PRESENT } ?: return null
        val channel = dslChannels.firstOrNull { it.bool("Enable") != false }
        val isUp = status(dsl.text("Status"))
        return RouterLine(
            accessType = RouterAccessType.DSL,
            isUp = isUp,
            downstreamSnrMarginDb = dsl.tenths("DownstreamNoiseMargin")?.takeIf { isUp != false },
            upstreamSnrMarginDb = dsl.tenths("UpstreamNoiseMargin")?.takeIf { isUp != false },
            downstreamAttenuationDb = dsl.tenths("DownstreamAttenuation")?.takeIf { isUp != false },
            upstreamAttenuationDb = dsl.tenths("UpstreamAttenuation")?.takeIf { isUp != false },
            downstreamRateKbps = channel?.long("DownstreamCurrRate")?.takeIf { it > 0 },
            upstreamRateKbps = channel?.long("UpstreamCurrRate")?.takeIf { it > 0 },
        )
    }

    private class Station(val band: WifiBand?, val rssiDbm: Int?, val downlinkKbps: Long?, val uplinkKbps: Long?)

    /** Associated Wi-Fi stations by MAC address, with the band of the radio behind their access point. */
    private fun stations(accessPoints: List<JsonObject>, ssids: List<JsonObject>, radios: List<JsonObject>): Map<String, Station> =
        buildMap {
            accessPoints.forEach { accessPoint ->
                val ssid = accessPoint.text("SSIDReference")?.let { ssids.select(it) }
                val band = band(ssid?.text("LowerLayers")?.let { radios.select(it) }?.text("OperatingFrequencyBand"))
                accessPoint["AssociatedDevices"].asArray().forEach { device ->
                    val mac = device.text("MACAddress")?.uppercase() ?: return@forEach
                    if (device.bool("Active") == false) return@forEach
                    put(
                        mac,
                        Station(
                            band = band,
                            // 0 dBm is what firmware reports when it has no measurement.
                            rssiDbm = device.long("SignalStrength")?.toInt()?.takeIf { it in MIN_RSSI until 0 },
                            downlinkKbps = device.long("LastDataDownlinkRate")?.takeIf { it > 0 },
                            uplinkKbps = device.long("LastDataUplinkRate")?.takeIf { it > 0 },
                        ),
                    )
                }
            }
        }

    private fun link(interfaceType: String?, layer1: String, isStation: Boolean): RouterClientLink {
        val type = interfaceType.orEmpty().lowercase()
        return when {
            WIFI_HINTS.any { it in type } -> RouterClientLink.WIFI
            "ethernet" in type -> RouterClientLink.ETHERNET
            isStation || "wifi" in layer1.lowercase() -> RouterClientLink.WIFI
            "ethernet" in layer1.lowercase() -> RouterClientLink.ETHERNET
            else -> RouterClientLink.UNKNOWN
        }
    }

    fun band(value: String?): WifiBand? = when (value?.replace(" ", "")?.lowercase()) {
        "2.4ghz" -> WifiBand.GHZ_2_4
        "5ghz" -> WifiBand.GHZ_5
        "6ghz" -> WifiBand.GHZ_6
        else -> null
    }

    /** "80MHz" → 80; "Auto", "20/40MHz" and the like → `null`. */
    fun megahertz(value: String?): Int? = value?.trim()?.removeSuffix("MHz")?.toIntOrNull()?.takeIf { it > 0 }

    /** TR-181 `Dbm1000`: thousandths of a dBm. */
    fun dbm(value: Long): Double = value / DBM1000

    private fun status(value: String?): Boolean? = when (value?.lowercase()) {
        "up" -> true
        "down", "lowerlayerdown", "dormant", "error", "notpresent" -> false
        else -> null
    }

    /**
     * Whether a TR-181 reference such as `Device/WiFi/Radios/Radio[@uid='1']`, `Device.WiFi.Radio.1` or
     * `Device/WiFi/SSIDs/SSID[Alias='WL_PRIV']` points at the object identified by [target].
     */
    private fun refersTo(reference: String, target: Pair<String?, String?>): Boolean {
        val (uid, alias) = target
        val selector = selector(reference) ?: return false
        return when (selector.first) {
            "uid" -> selector.second == uid
            else -> selector.second == alias
        }
    }

    /** `uid` or `Alias` selector of a reference: `("uid", "1")`, `("Alias", "WL_PRIV")`. */
    private fun selector(reference: String): Pair<String, String>? {
        val last = reference.split(',').first().trim()
        UID_SELECTOR.find(last)?.let { return "uid" to it.groupValues[1] }
        ALIAS_SELECTOR.find(last)?.let { return "Alias" to it.groupValues[1] }
        DOTTED_INDEX.find(last)?.let { return "uid" to it.groupValues[1] }
        return null
    }

    private fun JsonObject.reference(): Pair<String?, String?> = text("uid") to text("Alias")

    private fun List<JsonObject>.select(reference: String): JsonObject? = firstOrNull { refersTo(reference, it.reference()) }

    private const val MANUFACTURER = "Sagemcom"
    private const val NOT_PRESENT = "NotPresent"
    private const val SSID_REFERENCE = "ssid"
    private const val FULL_POWER = 100
    private const val MIN_RSSI = -120
    private const val DBM1000 = 1_000.0
    private val WIFI_HINTS = listOf("wifi", "wi-fi", "wireless", "wlan", "802.11")
    private val UID_SELECTOR = Regex("""\[@uid='?(\d+)'?]$""")
    private val ALIAS_SELECTOR = Regex("""\[@?Alias='([^']*)']$""")
    private val DOTTED_INDEX = Regex("""\.(\d+)\.?$""")
}
