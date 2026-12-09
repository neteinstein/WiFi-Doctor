package org.neteinstein.wifidoctor.core.data.source

/**
 * Framework independent snapshot of an [android.net.wifi.ScanResult], so mapping logic can be
 * unit tested on the JVM.
 */
data class RawScanResult(
    val bssid: String?,
    val ssid: String?,
    val capabilities: String?,
    val frequencyMhz: Int,
    val centerFrequency0Mhz: Int,
    val centerFrequency1Mhz: Int,
    /** One of the `ScanResult.CHANNEL_WIDTH_*` constants. */
    val channelWidth: Int,
    val levelDbm: Int,
    /** One of the `ScanResult.WIFI_STANDARD_*` constants. */
    val wifiStandard: Int,
    /** How long ago the access point was last seen, in milliseconds. */
    val ageMillis: Long,
    /** Whether it answers Wi-Fi RTT ranging requests (IEEE 802.11mc or 802.11az). */
    val supportsRtt: Boolean = false,
    /** The information elements of its beacon or probe response, as broadcast. */
    val informationElements: List<RawInformationElement> = emptyList(),
)

/**
 * Framework independent snapshot of an [android.net.wifi.ScanResult.InformationElement].
 *
 * @property idExt the extension ID when [id] is 255, otherwise 0.
 * @property bytes the element body, without its ID, length and extension ID bytes.
 */
class RawInformationElement(val id: Int, val idExt: Int, val bytes: ByteArray) {
    override fun equals(other: Any?): Boolean =
        other is RawInformationElement && id == other.id && idExt == other.idExt && bytes.contentEquals(other.bytes)

    override fun hashCode(): Int = (id * HASH_PRIME + idExt) * HASH_PRIME + bytes.contentHashCode()

    override fun toString(): String = "RawInformationElement(id=$id, idExt=$idExt, ${bytes.size} bytes)"

    private companion object {
        const val HASH_PRIME = 31
    }
}

/** Framework independent snapshot of a [android.net.wifi.WifiInfo]. */
data class RawConnectionInfo(
    val ssid: String?,
    val bssid: String?,
    val frequencyMhz: Int,
    val rssiDbm: Int,
    val linkSpeedMbps: Int,
    val wifiStandard: Int,
    /** The default gateway (the router) of the Wi-Fi network, from its link properties. */
    val gatewayAddress: String? = null,
    /** Current transmit (phone to access point) link speed; negative when unknown. */
    val txLinkSpeedMbps: Int = -1,
    /** Current receive (access point to phone) link speed; negative when unknown. */
    val rxLinkSpeedMbps: Int = -1,
    /** Highest transmit link speed this connection supports; negative when unknown. */
    val maxTxLinkSpeedMbps: Int = -1,
    /** Highest receive link speed this connection supports; negative when unknown. */
    val maxRxLinkSpeedMbps: Int = -1,
)
