package org.neteinstein.wifidoctor.core.model

/** Key management an access point accepts (the AKM suites of its RSN element). */
enum class AuthKeyManagement {
    /** WPA2 personal: a shared password. */
    PSK,

    /** WPA3 personal: Simultaneous Authentication of Equals, resistant to offline password guessing. */
    SAE,

    /** Enterprise: each user signs in through a RADIUS server (802.1X). */
    EAP,

    /** Enhanced Open: encrypted without a password. */
    OWE,

    /** 802.11r fast roaming variant of one of the above. */
    FAST_TRANSITION,
    OTHER,
}

/** Encryption used for the data on the air. */
enum class Cipher {
    WEP,
    TKIP,
    CCMP,
    GCMP,
    CCMP_256,
    GCMP_256,
    OTHER,
}

/** Protected Management Frames (802.11w): stop forged "disconnect" frames. WPA3 requires them. */
enum class ManagementFrameProtection {
    OFF,
    OPTIONAL,
    REQUIRED,
}

/** Helps phones move between access points of the same network (mesh, extenders). */
enum class RoamingFeature {
    /** 802.11k: the access point tells clients which neighbours to roam to. */
    NEIGHBOR_REPORTS,

    /** 802.11v: the access point can steer a client to a better one. */
    BSS_TRANSITION,

    /** 802.11r: re-keying in advance, so calls survive the move. */
    FAST_TRANSITION,
}

/** The kind of a beacon's information element, for the ones WiFi Doctor knows how to read. */
enum class ElementKind {
    SSID,
    SUPPORTED_RATES,
    DS_PARAMETERS,
    TIM,
    COUNTRY,
    BSS_LOAD,
    POWER_CONSTRAINT,
    TPC_REPORT,
    HT_CAPABILITIES,
    RSN,
    EXTENDED_RATES,
    MOBILITY_DOMAIN,
    HT_OPERATION,
    RM_CAPABILITIES,
    EXTENDED_CAPABILITIES,
    VHT_CAPABILITIES,
    VHT_OPERATION,
    TRANSMIT_POWER_ENVELOPE,
    VENDOR_SPECIFIC,
    HE_CAPABILITIES,
    HE_OPERATION,
    EHT_OPERATION,
    MULTI_LINK,
    EHT_CAPABILITIES,
    OTHER,
}

/**
 * One information element of the access point's beacon (or probe response), as broadcast.
 *
 * @property id the element ID; [extensionId] is set for extension elements (ID 255).
 * @property hex the element body, as hexadecimal bytes.
 */
data class BeaconElement(val id: Int, val extensionId: Int?, val kind: ElementKind, val hex: String) {
    val length: Int get() = hex.length / 2
}

/**
 * What an access point says about itself in its beacon, decoded from the raw information elements
 * Android passes through with each scan result. Every field is `null` (or empty) when the access
 * point does not advertise it.
 *
 * @property stationCount how many devices are connected to it right now (BSS Load element).
 * @property channelUtilization the share of time it hears the channel busy, `0f..1f` (BSS Load). It
 *   counts every transmission it can detect: other networks, its own clients, and strong non-Wi-Fi
 *   noise.
 * @property countryCode the regulatory domain it follows, e.g. "PT".
 * @property dtimPeriod how many beacons between deliveries of buffered broadcast traffic.
 * @property maxSpatialStreams the most MIMO streams it can receive with.
 * @property transmitPowerDbm the power it says it transmits at (TPC report).
 * @property vendors chip and equipment makers named in its vendor elements (e.g. "Broadcom").
 */
data class BeaconInfo(
    val stationCount: Int? = null,
    val channelUtilization: Float? = null,
    val countryCode: String? = null,
    val dtimPeriod: Int? = null,
    val basicRatesMbps: List<Float> = emptyList(),
    val maxSpatialStreams: Int? = null,
    val transmitPowerDbm: Int? = null,
    val authKeyManagement: Set<AuthKeyManagement> = emptySet(),
    val pairwiseCiphers: Set<Cipher> = emptySet(),
    val groupCipher: Cipher? = null,
    val managementFrameProtection: ManagementFrameProtection? = null,
    val roaming: Set<RoamingFeature> = emptySet(),
    val hasWps: Boolean = false,
    val hasWmm: Boolean = false,
    val isMultiLink: Boolean = false,
    val vendors: List<String> = emptyList(),
    val elements: List<BeaconElement> = emptyList(),
) {
    /** WPA3 and WPA2 both accepted, so older devices can still join. */
    val isTransitionMode: Boolean get() = AuthKeyManagement.SAE in authKeyManagement && AuthKeyManagement.PSK in authKeyManagement

    /** TKIP or WEP: broken encryption that also caps speed at 54 Mbps. */
    val usesLegacyCipher: Boolean get() = pairwiseCiphers.any { it == Cipher.TKIP || it == Cipher.WEP }

    /** Lowest mandatory rate: an old 1 or 2 Mbps rate wastes airtime on every beacon. */
    val lowestBasicRateMbps: Float? get() = basicRatesMbps.minOrNull()
}
