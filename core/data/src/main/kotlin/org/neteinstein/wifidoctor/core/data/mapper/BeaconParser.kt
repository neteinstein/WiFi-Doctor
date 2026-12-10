package org.neteinstein.wifidoctor.core.data.mapper

import org.neteinstein.wifidoctor.core.data.source.RawInformationElement
import org.neteinstein.wifidoctor.core.model.AuthKeyManagement
import org.neteinstein.wifidoctor.core.model.BeaconElement
import org.neteinstein.wifidoctor.core.model.BeaconInfo
import org.neteinstein.wifidoctor.core.model.Cipher
import org.neteinstein.wifidoctor.core.model.ElementKind
import org.neteinstein.wifidoctor.core.model.ManagementFrameProtection
import org.neteinstein.wifidoctor.core.model.RoamingFeature

/**
 * Decodes the information elements of a beacon (IEEE 802.11-2020, section 9.4.2) into [BeaconInfo].
 * Access points vary a lot in what they send and some send it malformed, so every read is bounds
 * checked: a short or odd element is kept as raw bytes and simply contributes nothing.
 */
internal object BeaconParser {
    fun parse(elements: List<RawInformationElement>): BeaconInfo {
        var info = BeaconInfo(elements = elements.map(::toBeaconElement))
        val streams = mutableListOf<Int>()
        val vendors = linkedSetOf<String>()
        for (element in elements) {
            val body = Body(element.bytes)
            info = when (kindOf(element)) {
                ElementKind.SUPPORTED_RATES, ElementKind.EXTENDED_RATES -> info.copy(
                    basicRatesMbps = info.basicRatesMbps + basicRates(body),
                )

                ElementKind.TIM -> info.copy(dtimPeriod = body.u8(1)?.takeIf { it > 0 })

                ElementKind.COUNTRY -> info.copy(countryCode = countryCode(body))

                ElementKind.BSS_LOAD -> info.copy(
                    stationCount = body.u16(0),
                    channelUtilization = body.u8(2)?.let { it / MAX_UTILIZATION },
                )

                ElementKind.TPC_REPORT -> info.copy(transmitPowerDbm = body.s8(0))

                ElementKind.RSN -> parseRsn(body, info)

                ElementKind.MOBILITY_DOMAIN -> info.copy(roaming = info.roaming + RoamingFeature.FAST_TRANSITION)

                ElementKind.RM_CAPABILITIES -> if (body.bit(0, NEIGHBOR_REPORT_BIT)) {
                    info.copy(roaming = info.roaming + RoamingFeature.NEIGHBOR_REPORTS)
                } else {
                    info
                }

                ElementKind.EXTENDED_CAPABILITIES -> if (body.bit(BSS_TRANSITION_BYTE, BSS_TRANSITION_BIT)) {
                    info.copy(roaming = info.roaming + RoamingFeature.BSS_TRANSITION)
                } else {
                    info
                }

                ElementKind.HT_CAPABILITIES -> {
                    streams += (0 until MAX_HT_STREAMS).count { (body.u8(HT_MCS_SET_OFFSET + it) ?: 0) != 0 }
                    info
                }

                ElementKind.VHT_CAPABILITIES -> {
                    body.u16(VHT_RX_MAP_OFFSET)?.let { streams += streamsInMcsMap(it) }
                    info
                }

                ElementKind.HE_CAPABILITIES -> {
                    body.u16(HE_RX_MAP_OFFSET)?.let { streams += streamsInMcsMap(it) }
                    info
                }

                ElementKind.MULTI_LINK -> info.copy(isMultiLink = true)

                ElementKind.VENDOR_SPECIFIC -> parseVendor(body, info, vendors)

                else -> info
            }
        }
        return info.copy(
            basicRatesMbps = info.basicRatesMbps.distinct().sorted(),
            maxSpatialStreams = streams.maxOrNull()?.takeIf { it > 0 },
            vendors = vendors.toList(),
        )
    }

    fun kindOf(element: RawInformationElement): ElementKind = if (element.id == ID_EXTENSION) {
        EXTENSION_KINDS[element.idExt] ?: ElementKind.OTHER
    } else {
        KINDS[element.id] ?: ElementKind.OTHER
    }

    private fun toBeaconElement(element: RawInformationElement) = BeaconElement(
        id = element.id,
        extensionId = element.idExt.takeIf { element.id == ID_EXTENSION },
        kind = kindOf(element),
        hex = element.bytes.joinToString("") { "%02x".format(it.toInt() and BYTE_MASK) },
    )

    /** Rates marked basic (bit 7) are the ones every client must support; each step is 500 kb/s. */
    private fun basicRates(body: Body): List<Float> = (0 until body.size)
        .mapNotNull { body.u8(it) }
        .filter { it and BASIC_RATE_FLAG != 0 && it != BSS_MEMBERSHIP_SELECTOR }
        .map { (it and RATE_MASK) * HALF_MBPS }

    private fun countryCode(body: Body): String? {
        val code = listOfNotNull(body.u8(0), body.u8(1)).map { it.toChar() }.joinToString("")
        return code.takeIf { it.length == 2 && it.all(Char::isLetter) && it != "XX" }?.uppercase()
    }

    /** VHT and HE MCS maps use two bits per stream count; 3 means "not supported". */
    private fun streamsInMcsMap(map: Int): Int = (0 until MAX_MAP_STREAMS).count {
        (map shr (it * 2)) and MCS_NOT_SUPPORTED !=
            MCS_NOT_SUPPORTED
    }

    private fun parseRsn(body: Body, info: BeaconInfo): BeaconInfo {
        val reader = body.reader(offset = RSN_VERSION_SIZE)
        val group = reader.suite()?.let(::cipherOf)
        val pairwise = reader.suites().map(::cipherOf).toSet()
        val akms = reader.suites().flatMap(::akmsOf).toSet()
        val capabilities = reader.u16()
        val mfp = capabilities?.let {
            when {
                it and MFP_REQUIRED != 0 -> ManagementFrameProtection.REQUIRED
                it and MFP_CAPABLE != 0 -> ManagementFrameProtection.OPTIONAL
                else -> ManagementFrameProtection.OFF
            }
        }
        return info.copy(
            groupCipher = group,
            pairwiseCiphers = pairwise,
            authKeyManagement = akms,
            managementFrameProtection = mfp,
            roaming = if (AuthKeyManagement.FAST_TRANSITION in akms) info.roaming + RoamingFeature.FAST_TRANSITION else info.roaming,
        )
    }

    private fun parseVendor(body: Body, info: BeaconInfo, vendors: MutableSet<String>): BeaconInfo {
        val oui = (0 until OUI_SIZE).mapNotNull { body.u8(it) }.takeIf { it.size == OUI_SIZE } ?: return info
        val ouiValue = oui.fold(0) { acc, byte -> (acc shl Byte.SIZE_BITS) or byte }
        if (ouiValue == MICROSOFT_OUI) {
            return when (body.u8(OUI_SIZE)) {
                MICROSOFT_WMM -> info.copy(hasWmm = true)
                MICROSOFT_WPS -> info.copy(hasWps = true)
                else -> info
            }
        }
        VENDOR_OUIS[ouiValue]?.let(vendors::add)
        return info
    }

    private fun cipherOf(suite: Suite): Cipher = if (suite.oui != IEEE_OUI) {
        Cipher.OTHER
    } else {
        when (suite.type) {
            1, 5 -> Cipher.WEP
            2 -> Cipher.TKIP
            4 -> Cipher.CCMP
            8 -> Cipher.GCMP
            9 -> Cipher.GCMP_256
            10 -> Cipher.CCMP_256
            else -> Cipher.OTHER
        }
    }

    /** AKM suite selectors, IEEE 802.11-2020 table 9-151. */
    private fun akmsOf(suite: Suite): List<AuthKeyManagement> {
        if (suite.oui != IEEE_OUI) return listOf(AuthKeyManagement.OTHER)
        return when (suite.type) {
            1, 5, 11, 12 -> listOf(AuthKeyManagement.EAP)
            3, 13 -> listOf(AuthKeyManagement.EAP, AuthKeyManagement.FAST_TRANSITION)
            2, 6 -> listOf(AuthKeyManagement.PSK)
            4 -> listOf(AuthKeyManagement.PSK, AuthKeyManagement.FAST_TRANSITION)
            8, 24 -> listOf(AuthKeyManagement.SAE)
            9, 25 -> listOf(AuthKeyManagement.SAE, AuthKeyManagement.FAST_TRANSITION)
            18 -> listOf(AuthKeyManagement.OWE)
            else -> listOf(AuthKeyManagement.OTHER)
        }
    }

    /** A cipher or AKM suite selector: an organisation's OUI and a type number. */
    private data class Suite(val oui: Int, val type: Int)

    private class Body(private val bytes: ByteArray) {
        val size: Int get() = bytes.size

        fun u8(index: Int): Int? = bytes.getOrNull(index)?.toInt()?.and(BYTE_MASK)

        fun s8(index: Int): Int? = bytes.getOrNull(index)?.toInt()

        /** Little endian, as every multi-byte field of an information element. */
        fun u16(index: Int): Int? {
            val low = u8(index) ?: return null
            val high = u8(index + 1) ?: return null
            return low or (high shl Byte.SIZE_BITS)
        }

        fun bit(index: Int, bit: Int): Boolean = ((u8(index) ?: 0) shr bit) and 1 == 1

        fun reader(offset: Int) = Reader(this, offset)
    }

    private class Reader(private val body: Body, private var position: Int) {
        fun u16(): Int? = body.u16(position)?.also { position += 2 }

        fun suite(): Suite? {
            val bytes = (0 until SUITE_SIZE).mapNotNull { body.u8(position + it) }
            if (bytes.size < SUITE_SIZE) return null
            position += SUITE_SIZE
            return Suite(oui = (bytes[0] shl 16) or (bytes[1] shl 8) or bytes[2], type = bytes[3])
        }

        /** A count followed by that many suites. */
        fun suites(): List<Suite> {
            val count = u16() ?: return emptyList()
            return (0 until count).mapNotNull { suite() }
        }
    }

    private const val BYTE_MASK = 0xFF
    private const val ID_EXTENSION = 255
    private const val MAX_UTILIZATION = 255f
    private const val BASIC_RATE_FLAG = 0x80
    private const val RATE_MASK = 0x7F
    private const val HALF_MBPS = 0.5f

    /** Not a rate: "membership selector" values such as 0xFF (HT PHY) mark required features. */
    private const val BSS_MEMBERSHIP_SELECTOR = 0xFF
    private const val NEIGHBOR_REPORT_BIT = 1
    private const val BSS_TRANSITION_BYTE = 2
    private const val BSS_TRANSITION_BIT = 3
    private const val HT_MCS_SET_OFFSET = 3
    private const val MAX_HT_STREAMS = 4
    private const val VHT_RX_MAP_OFFSET = 4

    /** HE MAC (6 bytes) and PHY (11 bytes) capabilities come first. */
    private const val HE_RX_MAP_OFFSET = 17
    private const val MAX_MAP_STREAMS = 8
    private const val MCS_NOT_SUPPORTED = 0b11
    private const val RSN_VERSION_SIZE = 2
    private const val MFP_REQUIRED = 1 shl 6
    private const val MFP_CAPABLE = 1 shl 7
    private const val SUITE_SIZE = 4
    private const val OUI_SIZE = 3
    private const val IEEE_OUI = 0x000FAC
    private const val MICROSOFT_OUI = 0x0050F2
    private const val MICROSOFT_WMM = 2
    private const val MICROSOFT_WPS = 4

    private val KINDS = mapOf(
        0 to ElementKind.SSID,
        1 to ElementKind.SUPPORTED_RATES,
        3 to ElementKind.DS_PARAMETERS,
        5 to ElementKind.TIM,
        7 to ElementKind.COUNTRY,
        11 to ElementKind.BSS_LOAD,
        32 to ElementKind.POWER_CONSTRAINT,
        35 to ElementKind.TPC_REPORT,
        45 to ElementKind.HT_CAPABILITIES,
        48 to ElementKind.RSN,
        50 to ElementKind.EXTENDED_RATES,
        54 to ElementKind.MOBILITY_DOMAIN,
        61 to ElementKind.HT_OPERATION,
        70 to ElementKind.RM_CAPABILITIES,
        127 to ElementKind.EXTENDED_CAPABILITIES,
        191 to ElementKind.VHT_CAPABILITIES,
        192 to ElementKind.VHT_OPERATION,
        195 to ElementKind.TRANSMIT_POWER_ENVELOPE,
        221 to ElementKind.VENDOR_SPECIFIC,
    )

    private val EXTENSION_KINDS = mapOf(
        35 to ElementKind.HE_CAPABILITIES,
        36 to ElementKind.HE_OPERATION,
        106 to ElementKind.EHT_OPERATION,
        107 to ElementKind.MULTI_LINK,
        108 to ElementKind.EHT_CAPABILITIES,
    )

    /** Chip and equipment makers that commonly sign their beacons with a vendor element. */
    private val VENDOR_OUIS = mapOf(
        0x001018 to "Broadcom",
        0x00904C to "Broadcom",
        0x00037F to "Qualcomm Atheros",
        0x8CFDF0 to "Qualcomm",
        0x000CE7 to "MediaTek",
        0x000C43 to "MediaTek",
        0x00E04C to "Realtek",
        0x0017F2 to "Apple",
        0x004096 to "Cisco",
        0x000B86 to "Aruba",
        0x001392 to "Ruckus",
        0x002686 to "Quantenna",
        0x005043 to "Marvell",
        0x00E0FC to "Huawei",
        0xF4F5E8 to "Google",
        0x00156D to "Ubiquiti",
    )
}
