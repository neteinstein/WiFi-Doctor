package com.neteinstein.wifidoctor.core.model

/** What a device on the network looks like, guessed from what it announces about itself. */
enum class DeviceType {
    ROUTER,
    PHONE,
    TABLET,
    COMPUTER,
    TV,
    STREAMING,
    SPEAKER,
    PRINTER,
    CAMERA,
    GAME_CONSOLE,
    SMART_HOME,
    STORAGE,
    UNKNOWN,
}

/** How a device was found. Each way adds what it knows: that it answers, a name, a model. */
enum class DiscoverySource {
    /** It answered a ping or a connection attempt. */
    PING,

    /** It announced itself over Bonjour / multicast DNS (printers, Chromecasts, Apple devices, speakers). */
    MDNS,

    /** It answered a UPnP search (TVs, consoles, routers, media servers). */
    SSDP,

    /** It answered a NetBIOS name query (Windows PCs, file servers). */
    NETBIOS,

    /** The router's DNS server knows a name for its address. */
    DNS,
}

/**
 * One thing learnt about the device at [address] (an IPv4 address) from one [source].
 *
 * @property name a friendly name it gave itself ("Living Room TV").
 * @property hostname its network host name ("pixel-8.lan", "Office-PC").
 * @property services what it offers: Bonjour service types (`_ipp._tcp`) and UPnP device types
 *   (`urn:schemas-upnp-org:device:MediaRenderer:1`).
 * @property latencyMillis how long it took to answer a probe.
 */
data class DeviceObservation(
    val address: String,
    val source: DiscoverySource,
    val name: String? = null,
    val hostname: String? = null,
    val manufacturer: String? = null,
    val model: String? = null,
    val services: Set<String> = emptySet(),
    val latencyMillis: Float? = null,
)

/**
 * The phone's IPv4 network on Wi-Fi.
 *
 * @property prefixLength the subnet mask length (24 for 255.255.255.0).
 */
data class LocalSubnet(val ownAddress: String, val prefixLength: Int, val gatewayAddress: String?) {
    /**
     * The addresses worth probing: every host of the subnet except this phone, capped at the 254
     * addresses around it. Bigger home networks are rare, and probing thousands would take minutes.
     */
    val hostAddresses: List<String>
        get() {
            val own = ipv4ToInt(ownAddress) ?: return emptyList()
            val prefix = prefixLength.coerceIn(MIN_PREFIX, MAX_PREFIX)
            if (prefix >= MAX_PREFIX - 1) return emptyList()
            val mask = (-1 shl (MAX_PREFIX - prefix))
            val network = own and mask
            val broadcast = network or mask.inv()
            return ((network + 1) until broadcast).filter { it != own }.map(::intToIpv4)
        }

    companion object {
        private const val MIN_PREFIX = 24
        private const val MAX_PREFIX = 32
    }
}

/** Parses a dotted IPv4 address, or returns `null` for anything else. */
fun ipv4ToInt(address: String): Int? {
    val parts = address.split('.')
    if (parts.size != 4) return null
    var value = 0
    for (part in parts) {
        val octet = part.toIntOrNull()?.takeIf { it in 0..255 } ?: return null
        value = (value shl 8) or octet
    }
    return value
}

fun intToIpv4(value: Int): String = (3 downTo 0).joinToString(".") { ((value ushr (it * 8)) and 0xFF).toString() }

/**
 * A device on the network, merged from everything learnt about its [address].
 *
 * @property isRouter whether it is the network's gateway.
 * @property isThisDevice whether it is this phone.
 */
data class NetworkDevice(
    val address: String,
    val type: DeviceType,
    val name: String? = null,
    val hostname: String? = null,
    val manufacturer: String? = null,
    val model: String? = null,
    val services: Set<String> = emptySet(),
    val sources: Set<DiscoverySource> = emptySet(),
    val latencyMillis: Float? = null,
    val isRouter: Boolean = false,
    val isThisDevice: Boolean = false,
) {
    /** The best human name: the one it gave itself, else its host name without the local domain. */
    val displayName: String? get() = name ?: hostname?.trimEnd('.')?.substringBefore('.')?.takeIf { it.isNotBlank() }
}

enum class DeviceScanStatus {
    /** Not connected to a Wi-Fi network with an IPv4 address. */
    NOT_ON_WIFI,

    /** Android 17+ needs the local network permission before anything on the network can be reached. */
    NEEDS_LOCAL_NETWORK_ACCESS,
    SCANNING,
    DONE,
}

/** Something the search for devices reports as it goes. */
sealed interface DiscoveryEvent {
    data class Found(val observation: DeviceObservation) : DiscoveryEvent

    /** [probed] of [total] addresses have been tried. */
    data class Progress(val probed: Int, val total: Int) : DiscoveryEvent
}

/** The devices found so far on the phone's network, and how far the search got. */
data class DeviceScan(
    val status: DeviceScanStatus,
    val subnet: LocalSubnet? = null,
    val devices: List<NetworkDevice> = emptyList(),
    val probed: Int = 0,
    val total: Int = 0,
    val finishedAtMillis: Long? = null,
) {
    val progress: Float get() = if (total == 0) 0f else probed.toFloat() / total
}
