package org.neteinstein.wifidoctor.core.data.router.huawei

import org.neteinstein.wifidoctor.core.model.RouterAccessType
import org.neteinstein.wifidoctor.core.model.RouterClient
import org.neteinstein.wifidoctor.core.model.RouterClientLink
import org.neteinstein.wifidoctor.core.model.RouterInfo
import org.neteinstein.wifidoctor.core.model.RouterLine
import org.neteinstein.wifidoctor.core.model.RouterRadio
import org.neteinstein.wifidoctor.core.model.WifiBand

/**
 * Turns Huawei ONT pages into router data. Field orders used when a page does not declare its
 * constructor come from open-source clients of these very pages (see `docs/router-support.md`).
 */
internal object HuaweiMapper {
    /** `USERDevice` / `USERDeviceNew` in `GetLanUserDevInfo.asp` and Vodafone's `getLanUserDevInfo_ptvdf.asp`. */
    val USER_DEVICE_FIELDS = listOf(
        "Domain", "IpAddr", "MacAddr", "Port", "IpType", "DevType", "DevStatus", "PortType", "Time", "HostName",
        "IPv4Enabled", "IPv6Enabled", "DeviceType", "UserDevAlias", "UserSpecifiedDeviceType", "LeaseTimeRemaining",
    )

    /** `stDeviceInfo` in Vodafone's `Status_ptvdf.asp`. */
    val VODAFONE_DEVICE_INFO_FIELDS = listOf("domain", "SerialNumber", "HardwareVersion", "SoftwareVersion", "Description", "UpTime")

    /** `stDeviceInfo` in the generic `deviceinfo.asp`. */
    val DEVICE_INFO_FIELDS = listOf(
        "domain", "SerialNumber", "HardwareVersion", "SoftwareVersion", "ModelName", "VendorID", "ReleaseTime", "Mac",
        "Description", "ManufactureInfo",
    )

    /** `stOpticInfo`: transmit and receive power come second and third on every firmware seen. */
    val OPTIC_FIELDS = listOf("domain", "TxPower", "RxPower", "Voltage", "Temperature", "Bias")

    /** `stWlanWifi` in `WlanBasic.asp`. */
    val WLAN_WIFI_FIELDS =
        listOf("domain", "name", "enable", "ssid", "mode", "channel", "power", "Country", "AutoChannelEnable", "channelWidth")

    private const val LOS_STATUS_INDEX = 14

    fun info(page: String?, fields: List<String>): RouterInfo? {
        if (page == null) return null
        val record = HuaweiJs.records(page, "stDeviceInfo", fields).firstOrNull() ?: return null
        val description = record["Description"].clean()
        val model = record["ModelName"].clean()
            ?: description?.let { MODEL.find(it)?.value }
            ?: description
        val uptime = (record["UpTime"] ?: HuaweiJs.variable(page, "dev_uptime"))?.trim()?.toLongOrNull()
        return RouterInfo(
            model = model,
            manufacturer = MANUFACTURER,
            firmware = record["SoftwareVersion"].clean(),
            uptimeSeconds = uptime?.takeIf { it >= 0 },
        )
    }

    /** Fibre levels in dBm; `--` (no light) reads as absent. Vodafone's page adds the loss-of-signal flag. */
    fun line(page: String?): RouterLine? {
        if (page == null) return null
        val arguments = HuaweiJs.calls(page, "stOpticInfo").firstOrNull() ?: return null
        val names = HuaweiJs.parameters(page, "stOpticInfo") ?: OPTIC_FIELDS
        val record = names.zip(arguments).toMap()
        val tx = (record["TxPower"] ?: record["transOpticPower"] ?: arguments.getOrNull(1)).decibels()
        val rx = (record["RxPower"] ?: record["revOpticPower"] ?: arguments.getOrNull(2)).decibels()
        val los = (record["LosStatus"] ?: arguments.getOrNull(LOS_STATUS_INDEX)?.takeIf { names.size <= LOS_STATUS_INDEX })?.trim()
        val isUp = when (los) {
            "0" -> true
            "1" -> false
            else -> null
        }
        return RouterLine(accessType = RouterAccessType.FIBRE, isUp = isUp, opticalRxDbm = rx, opticalTxDbm = tx)
    }

    /** Wi-Fi interfaces grouped into one radio per band. [bandOf] is filled with each `WLANConfiguration` index's band. */
    fun radios(page: String?, bandOf: MutableMap<Int, WifiBand>): List<RouterRadio> {
        if (page == null) return emptyList()
        val lowerLayers = HuaweiJs.records(page, "stWlan", listOf("domain", "name", "enable", "ssid"))
            .associate { it["domain"].orEmpty() to it["LowerLayers"].orEmpty() }
        val interfaces = HuaweiJs.records(page, "stWlanWifi", WLAN_WIFI_FIELDS).mapNotNull { record ->
            val domain = record["domain"].orEmpty()
            val index = INSTANCE.find(domain)?.groupValues?.get(1)?.toIntOrNull()
            val channel = record["channel"]?.trim()?.toIntOrNull()?.takeIf { it > 0 }
            val band = band(lowerLayers[domain], channel, index) ?: return@mapNotNull null
            if (index != null) bandOf[index] = band
            WlanInterface(band, record, channel)
        }
        return interfaces.groupBy { it.band }.map { (band, members) ->
            val enabled = members.filter { it.record["enable"] == "1" }
            val main = enabled.firstOrNull() ?: members.first()
            val width = main.record["channelWidth"]?.trim()
            RouterRadio(
                band = band,
                isEnabled = enabled.isNotEmpty(),
                channel = main.channel,
                isAutoChannel = main.record["AutoChannelEnable"]?.trim()?.let { it == "1" },
                widthMhz = FIXED_WIDTHS[width],
                isAutoWidth = when (width) {
                    in FIXED_WIDTHS -> false
                    in AUTO_WIDTHS -> true
                    else -> null
                },
                transmitPowerPercent = main.record["power"]?.trim()?.toIntOrNull()?.takeIf { it in 1..FULL_POWER },
                standards = standards(main.record["mode"]),
                ssids = enabled.mapNotNull { it.record["ssid"].clean() }.distinct(),
            )
        }.sortedBy { it.band }
    }

    /** Devices, once each: a MAC listed twice keeps its online entry. */
    fun clients(page: String?, bandOf: Map<Int, WifiBand>): List<RouterClient>? {
        if (page == null) return null
        val records = HuaweiJs.records(page, "USERDevice", USER_DEVICE_FIELDS) + HuaweiJs.records(page, "USERDeviceNew", USER_DEVICE_FIELDS)
        if (records.isEmpty()) return null
        val byMac = linkedMapOf<String, RouterClient>()
        records.forEach { record ->
            val mac = record["MacAddr"].clean()?.uppercase() ?: return@forEach
            val client = client(record, mac, bandOf)
            val existing = byMac[mac]
            if (existing == null || (!existing.isActive && client.isActive)) byMac[mac] = client
        }
        return byMac.values.toList()
    }

    private fun client(record: Map<String, String>, mac: String, bandOf: Map<Int, WifiBand>): RouterClient {
        val port = record["Port"].orEmpty().trim().uppercase()
        val portType = record["PortType"].orEmpty().trim().uppercase()
        val link = when {
            portType == "WIFI" || port.startsWith("SSID") -> RouterClientLink.WIFI
            portType == "ETH" || port.startsWith("LAN") -> RouterClientLink.ETHERNET
            else -> RouterClientLink.UNKNOWN
        }
        val ssidIndex = port.removePrefix("SSID").toIntOrNull()?.takeIf { port.startsWith("SSID") }
        return RouterClient(
            macAddress = mac,
            ipAddress = record["IpAddr"].clean(),
            name = record["UserDevAlias"].clean() ?: record["HostName"].clean(),
            link = link,
            band = ssidIndex?.let { bandOf[it] ?: conventionalBand(it) },
            isActive = record["DevStatus"].orEmpty().trim().equals("Online", ignoreCase = true),
        )
    }

    private class WlanInterface(val band: WifiBand, val record: Map<String, String>, val channel: Int?)

    /** From the radio the interface sits on, else its channel, else Huawei's numbering (SSID1–4 on 2.4 GHz, SSID5–8 on 5 GHz). */
    private fun band(lowerLayers: String?, channel: Int?, index: Int?): WifiBand? {
        RADIO.find(lowerLayers.orEmpty())?.groupValues?.get(1)?.toIntOrNull()?.let { radio ->
            return if (radio == 1) WifiBand.GHZ_2_4 else WifiBand.GHZ_5
        }
        if (channel != null) return if (channel <= MAX_2_4_CHANNEL) WifiBand.GHZ_2_4 else WifiBand.GHZ_5
        return index?.let(::conventionalBand)
    }

    private fun conventionalBand(index: Int): WifiBand? = when (index) {
        in 1..SSIDS_PER_BAND -> WifiBand.GHZ_2_4
        in SSIDS_PER_BAND + 1..2 * SSIDS_PER_BAND -> WifiBand.GHZ_5
        else -> null
    }

    /** `11bgn`, `11b/g/n/ax`, `11ax` → the 802.11 letters. */
    fun standards(mode: String?): List<String> {
        val letters = mode.orEmpty().lowercase().replace("802.", "").removePrefix("11")
        return STANDARD.findAll(letters).map { it.value }.distinct().toList()
    }

    private fun String?.clean(): String? = this?.trim()?.takeIf { it.isNotEmpty() && it != "--" && it != "N/A" }

    private fun String?.decibels(): Double? = this?.trim()?.toDoubleOrNull()

    private const val MANUFACTURER = "Huawei"
    private const val FULL_POWER = 100
    private const val MAX_2_4_CHANNEL = 14
    private const val SSIDS_PER_BAND = 4
    private val MODEL = Regex("""\b[HE][GS]\d\w*(?:-\w+)?""")
    private val INSTANCE = Regex("""WLANConfiguration\.(\d+)""")
    private val RADIO = Regex("""Radio\.(\d+)""")
    private val STANDARD = Regex("ax|ac|be|[abgn]")

    /** Huawei `channelWidth` codes: 1 = 20 MHz, 2 = 40 MHz fixed; 0, 3 and 4 automatic (20/40, 20/40/80, up to 160). */
    private val FIXED_WIDTHS = mapOf("1" to 20, "2" to 40)
    private val AUTO_WIDTHS = setOf("0", "3", "4")
}
