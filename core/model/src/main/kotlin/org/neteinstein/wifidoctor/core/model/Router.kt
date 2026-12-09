package org.neteinstein.wifidoctor.core.model

/** Internet providers whose routers the app knows how to read. */
enum class InternetProvider { MEO, VODAFONE, NOS }

/**
 * How a router's local admin page logs in and returns data. One client implementation per family
 * covers every model that shares the protocol, whatever the brand on the box.
 */
enum class RouterFamily {
    /** Sagemcom F@st "JSON-req" API (`/cgi/json-req`): salted MD5 or SHA-512 login, TR-181 data model. */
    SAGEMCOM_JSON,

    /** Huawei EchoLife / OptiXstar ONT web UI: `/asp/GetRandCount.asp` token, `/login.cgi`, data in JavaScript pages. */
    HUAWEI_ONT,

    /** Altice Labs FiberGateway command line over Telnet (`cli>` prompt): Wi-Fi station tables and DHCP leases. */
    ALTICE_TELNET,

    /** A router the catalogue lists so the user can find it, but whose admin protocol the app does not speak yet. */
    UNSUPPORTED,
}

/** The password hash a [RouterFamily.SAGEMCOM_JSON] firmware expects; `null` in a model means "try each". */
enum class RouterPasswordHash { MD5, SHA512 }

/** How the admin page is reached: HTTPS (with the router's own, self-signed, certificate) or plain HTTP. */
enum class RouterScheme(val defaultPort: Int) {
    HTTPS(defaultPort = 443),
    HTTP(defaultPort = 80),
}

/** One router (or fibre ONT) a provider ships, as the user would recognise it. */
data class RouterModel(
    /** Stable identifier, stored when the user asks the app to remember the login. */
    val id: String,
    val provider: InternetProvider,
    /** The name customers know it by, such as "Fiber Gateway". */
    val name: String,
    /** The hardware behind it, such as "Sagemcom F@st 5657". */
    val hardware: String,
    val family: RouterFamily,
    /** Where its admin page usually lives; the app prefers the Wi-Fi network's actual gateway. */
    val defaultAddress: String? = null,
    val defaultUsername: String? = null,
    /** Whether the admin password is printed on the router's label. */
    val passwordOnLabel: Boolean = false,
    val passwordHash: RouterPasswordHash? = null,
    /** Schemes to try, in order; the next one only when the previous cannot be connected to at all. */
    val schemes: List<RouterScheme> = listOf(RouterScheme.HTTP),
    /**
     * Whether public sources (open-source clients that log in to this very model) confirm the protocol.
     * `false` means the model is believed to share its family's protocol, untested.
     */
    val isProtocolConfirmed: Boolean = true,
) {
    val isSupported: Boolean get() = family != RouterFamily.UNSUPPORTED
}

/**
 * A router admin login. Not a data class: [toString] never prints the password, so it cannot end up
 * in a log or a crash report by accident.
 */
class RouterCredentials(val username: String, val password: String) {
    override fun equals(other: Any?): Boolean = other is RouterCredentials && other.username == username && other.password == password

    override fun hashCode(): Int = 31 * username.hashCode() + password.hashCode()

    override fun toString(): String = "RouterCredentials(username=$username, password=***)"
}

/**
 * A login the user asked the app to remember (stored encrypted, see the data layer). [address] is the
 * one the user typed, or `null` for "the Wi-Fi network's router". [ssid] is the Wi-Fi network it was
 * saved on: the app only logs in on its own again on that network, so remembered credentials are never
 * offered to a device that happens to have the same address on another network.
 */
data class SavedRouterLogin(
    val modelId: String,
    val address: String?,
    val credentials: RouterCredentials,
    val ssid: String? = null,
    /** SHA-256 of the router's HTTPS certificate, pinned when the login was saved. */
    val certificateSha256: String? = null,
)

/**
 * The router the app is logged in to. [certificateSha256] is the SHA-256 fingerprint of the HTTPS
 * certificate it presented (`null` over HTTP or Telnet): the app pins it for the whole session.
 * [isCleartextLogin] is whether the password travels unencrypted on the local network, as it does
 * from the router's own web page over HTTP or Telnet (Sagemcom's JSON-req login sends hashes only).
 */
data class RouterSession(
    val model: RouterModel,
    val address: String,
    val certificateSha256: String? = null,
    val isCleartextLogin: Boolean = false,
)

/** Why talking to the router failed, phrased by what the user can do about it. */
enum class RouterError {
    /** The phone is not on Wi-Fi, so there is no router to talk to. */
    NOT_ON_WIFI,

    /** Android 17+ blocks the local network until the user allows it. */
    NEEDS_LOCAL_NETWORK_ACCESS,

    /** The typed address is not on this Wi-Fi network: the app only ever talks to the local network. */
    ADDRESS_OUTSIDE_NETWORK,

    /** Nothing answered at the address: not this network's router, or its admin page is off. */
    UNREACHABLE,

    /** Something answered, but not in the way this model's firmware does: another model, or a firmware update changed it. */
    UNSUPPORTED_FIRMWARE,

    /** The app does not speak this model's protocol yet. */
    UNSUPPORTED_MODEL,

    WRONG_CREDENTIALS,

    /** Too many wrong passwords: the router refuses logins for a while. */
    LOCKED_OUT,

    /** The router allows only so many admin sessions at once (someone else is logged in). */
    TOO_MANY_SESSIONS,

    /** The phone joined another Wi-Fi connection since logging in: the app will not log in again on its own. */
    NETWORK_CHANGED,

    /** The router presented a different HTTPS certificate than the one pinned: possibly not the same router. */
    CERTIFICATE_CHANGED,
}

/** The outcome of a router operation: a value, or the reason there is none. */
sealed interface RouterResult<out T> {
    data class Success<out T>(val value: T) : RouterResult<T>

    data class Failure(val error: RouterError) : RouterResult<Nothing>
}

/** What the router says about itself. Every field is optional: firmware differs in what it exposes. */
data class RouterInfo(
    val model: String? = null,
    val manufacturer: String? = null,
    val firmware: String? = null,
    val uptimeSeconds: Long? = null,
)

/** How the router reaches the internet. */
enum class RouterAccessType { FIBRE, DSL, CABLE, ETHERNET }

/** The internet line, as the router measures it. */
data class RouterLine(
    val accessType: RouterAccessType? = null,
    /** `true` when the line is up, `false` when the router reports it down. */
    val isUp: Boolean? = null,
    /** Fibre: received optical power, in dBm. */
    val opticalRxDbm: Double? = null,
    /** Fibre: transmitted optical power, in dBm. */
    val opticalTxDbm: Double? = null,
    /** DSL: signal-to-noise margin, in dB. */
    val downstreamSnrMarginDb: Double? = null,
    val upstreamSnrMarginDb: Double? = null,
    /** DSL: line attenuation, in dB. */
    val downstreamAttenuationDb: Double? = null,
    val upstreamAttenuationDb: Double? = null,
    /** Synchronisation speed with the provider's equipment, in kbit/s. */
    val downstreamRateKbps: Long? = null,
    val upstreamRateKbps: Long? = null,
)

/** One of the router's Wi-Fi radios and how it is configured. */
data class RouterRadio(
    val band: WifiBand? = null,
    val isEnabled: Boolean? = null,
    val channel: Int? = null,
    val isAutoChannel: Boolean? = null,
    /** The width in use (or configured, when the router does not say which it uses). */
    val widthMhz: Int? = null,
    val isAutoWidth: Boolean? = null,
    /** Transmit power as a percentage of the maximum, `null` when unknown or automatic. */
    val transmitPowerPercent: Int? = null,
    /** Wi-Fi standards enabled, such as "b,g,n,ax" (letters of 802.11). */
    val standards: List<String> = emptyList(),
    /** Names of the Wi-Fi networks broadcast on this radio. */
    val ssids: List<String> = emptyList(),
)

/** How a client reaches the router. */
enum class RouterClientLink { WIFI, ETHERNET, UNKNOWN }

/** A device the router knows. */
data class RouterClient(
    val macAddress: String? = null,
    val ipAddress: String? = null,
    val name: String? = null,
    val link: RouterClientLink = RouterClientLink.UNKNOWN,
    val band: WifiBand? = null,
    /** Signal of the client as the router hears it, in dBm. */
    val rssiDbm: Int? = null,
    /** Rate of the last frames sent to the client, in kbit/s. */
    val downlinkRateKbps: Long? = null,
    /** Rate of the last frames received from the client, in kbit/s. */
    val uplinkRateKbps: Long? = null,
    val isActive: Boolean = true,
)

/** Everything read from the router in one go. */
data class RouterSnapshot(
    val info: RouterInfo = RouterInfo(),
    val line: RouterLine? = null,
    val radios: List<RouterRadio> = emptyList(),
    val clients: List<RouterClient> = emptyList(),
    val fetchedAtMillis: Long = 0L,
) {
    /** Clients currently connected, Wi-Fi ones first by signal. */
    val activeClients: List<RouterClient>
        get() = clients.filter { it.isActive }
            .sortedWith(compareBy<RouterClient> { it.link != RouterClientLink.WIFI }.thenByDescending { it.rssiDbm ?: Int.MIN_VALUE })
}

/** How much a [RouterCheck] matters. */
enum class RouterCheckSeverity { PROBLEM, WARNING, INFO, GOOD }

/** Things worth checking on the router, mostly about slow Wi-Fi; the UI words each one. */
enum class RouterCheckKind {
    /** The router reports no internet line: the problem is the line, not the Wi-Fi. */
    LINE_DOWN,

    /** Fibre received power outside the range the receiver handles well. */
    OPTICAL_POWER_OUT_OF_RANGE,

    /** Fibre received power still works but is close to the limit. */
    OPTICAL_POWER_MARGINAL,

    /** DSL noise margin so low the line drops or slows down. */
    DSL_LOW_SNR_MARGIN,

    /** Only 2.4 GHz is on, while the router has a 5 GHz radio. */
    BAND_5_GHZ_OFF,

    /** 2.4 GHz runs at 40 MHz: overlaps most of the band. */
    WIDE_2_4_GHZ_CHANNEL,

    /** 5 GHz runs at 20 MHz: a quarter of the usual speed. */
    NARROW_5_GHZ_CHANNEL,

    /** A fixed channel: the router won't move away from new neighbours. */
    FIXED_CHANNEL,

    /** A 5 GHz DFS channel: radar detection makes the router switch channel, dropping clients for a moment. */
    DFS_CHANNEL,

    /** Transmit power turned down. */
    LOW_TRANSMIT_POWER,

    /** 802.11b compatibility left on: old, slow devices slow everyone down. */
    LEGACY_802_11B,

    /** Clients that hear the router weakly. */
    WEAK_CLIENTS,

    /** Clients close to the router that still use 2.4 GHz although 5 GHz is on. */
    CLOSE_CLIENTS_ON_2_4_GHZ,

    /** Many devices on Wi-Fi at once. */
    MANY_CLIENTS,

    /** The router has been running for a long time without a restart. */
    LONG_UPTIME,

    /** Nothing above applies. */
    ALL_GOOD,
}

/**
 * One finding about the router. [value] is the number the message quotes (a channel, a width, a
 * power, a margin, a count of days or devices, depending on [kind]); [names] are the devices it is about.
 */
data class RouterCheck(
    val kind: RouterCheckKind,
    val severity: RouterCheckSeverity,
    val band: WifiBand? = null,
    val value: Double? = null,
    val names: List<String> = emptyList(),
)
