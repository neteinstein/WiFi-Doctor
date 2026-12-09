package com.neteinstein.wifidoctor.core.domain.usecase

import com.neteinstein.wifidoctor.core.model.DeviceObservation
import com.neteinstein.wifidoctor.core.model.DeviceType
import com.neteinstein.wifidoctor.core.model.DiscoverySource
import com.neteinstein.wifidoctor.core.model.NetworkDevice

/**
 * Merges what was learnt about one address into a [NetworkDevice], and guesses its type and maker
 * from its names and the services it offers. Android hides other devices' hardware (MAC) addresses
 * from apps, so this is the only way to tell a TV from a printer.
 */
internal object DeviceClassifier {
    fun merge(address: String, observations: List<DeviceObservation>, isRouter: Boolean, isThisDevice: Boolean): NetworkDevice {
        fun pick(selector: (DeviceObservation) -> String?): String? = NAME_PRIORITY.firstNotNullOfOrNull { source ->
            observations.filter { it.source == source }.firstNotNullOfOrNull { selector(it)?.trim()?.takeIf(String::isNotEmpty) }
        }
        val name = pick { it.name }
        val hostname = HOSTNAME_PRIORITY.firstNotNullOfOrNull { source ->
            observations.filter { it.source == source }.firstNotNullOfOrNull { it.hostname?.trim()?.takeIf(String::isNotEmpty) }
        }
        val model = pick { it.model }
        val services = observations.flatMapTo(sortedSetOf()) { it.services }
        val text = listOfNotNull(name, hostname, model, pick { it.manufacturer }).joinToString(" ").lowercase()
        val manufacturer = pick { it.manufacturer } ?: inferManufacturer(text, services)
        return NetworkDevice(
            address = address,
            type = when {
                isRouter -> DeviceType.ROUTER
                isThisDevice -> DeviceType.PHONE
                else -> classify(text, services, observations.any { it.source == DiscoverySource.NETBIOS })
            },
            name = name,
            hostname = hostname,
            manufacturer = manufacturer,
            model = model,
            services = services,
            sources = observations.mapTo(sortedSetOf()) { it.source },
            latencyMillis = observations.mapNotNull { it.latencyMillis }.minOrNull(),
            isRouter = isRouter,
            isThisDevice = isThisDevice,
        )
    }

    /** First match wins, so the more specific kinds come first (an Apple TV also offers AirPlay audio). */
    fun classify(text: String, services: Set<String>, answersNetbios: Boolean): DeviceType {
        fun offers(vararg types: String) = types.any { type -> services.any { it.contains(type, ignoreCase = true) } }
        fun says(vararg words: String) = words.any { text.contains(it) }
        return when {
            offers("InternetGatewayDevice", "WANDevice", "WFADevice") -> DeviceType.ROUTER

            offers("_ipp._tcp", "_ipps._tcp", "_printer._tcp", "_pdl-datastream._tcp", "_uscan._tcp", "_scanner._tcp", "device:Printer") ||
                says("printer", "laserjet", "officejet", "deskjet", "epson", "brother", "pixma") -> DeviceType.PRINTER

            says("playstation", "ps5", "ps4", "xbox", "nintendo") -> DeviceType.GAME_CONSOLE

            // Android TVs often call themselves "android-…", like phones: their remote-control service tells them apart.
            offers("_androidtvremote2._tcp", "_lg-smart-device._tcp") -> DeviceType.TV

            says("ipad", "galaxy tab", "galaxy-tab", "tablet") -> DeviceType.TABLET

            says("iphone", "android", "galaxy", "pixel", "redmi", "oneplus", "motorola", "huawei-", "xiaomi") ||
                offers("_apple-mobdev2._tcp") -> DeviceType.PHONE

            says("apple tv", "appletv", "chromecast", "fire tv", "firetv", "roku", "shield") || offers("_amzn-wplay._tcp", "roku:ecp") ->
                DeviceType.STREAMING

            says("homepod", "sonos", "echo", "nest audio", "nest mini", "google home", "bose", "jbl", "speaker") ||
                offers("_sonos._tcp", "_spotify-connect._tcp") -> DeviceType.SPEAKER

            says(" tv", "tv ", "-tv", "television", "bravia", "webos") || offers("device:MediaRenderer") -> DeviceType.TV

            offers("_googlecast._tcp") -> DeviceType.STREAMING

            offers(
                "_rtsp._tcp",
                "_axis-video._tcp",
                "_camera._tcp",
            ) || says("camera", "cam-", "ipcam", "doorbell", "reolink", "hikvision") ->
                DeviceType.CAMERA

            offers("_hap._tcp", "_homekit._tcp", "_matter._tcp", "_matterc._udp", "_hue._tcp", "_esphomelib._tcp", "_shelly._tcp") ||
                says("hue", "shelly", "tasmota", "esp32", "esp8266", "tuya", "plug", "thermostat", "bulb") -> DeviceType.SMART_HOME

            says(
                "synology",
                "diskstation",
                "qnap",
                "nas",
                "truenas",
                "mycloud",
            ) || offers("_adisk._tcp", "_nfs._tcp", "device:MediaServer") ->
                DeviceType.STORAGE

            says("macbook", "imac", "mac-mini", "mac mini", "macpro", "desktop-", "laptop-", "thinkpad", "-pc", " pc", "windows") ||
                offers("_workstation._tcp", "_ssh._tcp", "_sftp-ssh._tcp", "_rdp._tcp", "_smb._tcp", "_afpovertcp._tcp") ||
                answersNetbios -> DeviceType.COMPUTER

            else -> DeviceType.UNKNOWN
        }
    }

    fun inferManufacturer(text: String, services: Set<String>): String? {
        fun offers(type: String) = services.any { it.contains(type, ignoreCase = true) }
        return MANUFACTURER_HINTS.firstOrNull { (words, _) -> words.any(text::contains) }?.second
            ?: when {
                offers("_companion-link._tcp") || offers("_airplay._tcp") || offers("_apple-mobdev2._tcp") -> "Apple"
                offers("_googlecast._tcp") -> "Google"
                offers("_amzn-wplay._tcp") -> "Amazon"
                offers("_sonos._tcp") -> "Sonos"
                offers("roku:ecp") -> "Roku"
                else -> null
            }
    }

    /** UPnP descriptions name the device on purpose; Bonjour names come next; DNS names last. */
    private val NAME_PRIORITY = listOf(DiscoverySource.SSDP, DiscoverySource.MDNS, DiscoverySource.NETBIOS, DiscoverySource.DNS)
    private val HOSTNAME_PRIORITY = listOf(DiscoverySource.MDNS, DiscoverySource.DNS, DiscoverySource.NETBIOS)

    private val MANUFACTURER_HINTS = listOf(
        listOf("iphone", "ipad", "macbook", "imac", "mac-mini", "mac mini", "apple", "homepod") to "Apple",
        listOf("pixel", "chromecast", "nest", "google") to "Google",
        listOf("galaxy", "samsung") to "Samsung",
        listOf("echo", "fire tv", "firetv", "kindle", "amazon") to "Amazon",
        listOf("sonos") to "Sonos",
        listOf("playstation", "ps5", "ps4", "bravia", "sony") to "Sony",
        listOf("xbox", "surface") to "Microsoft",
        listOf("nintendo") to "Nintendo",
        listOf("redmi", "xiaomi") to "Xiaomi",
        listOf("huawei") to "Huawei",
        listOf("oneplus") to "OnePlus",
        listOf("motorola") to "Motorola",
        listOf("laserjet", "officejet", "deskjet", "hp ") to "HP",
        listOf("epson") to "Epson",
        listOf("brother") to "Brother",
        listOf("pixma", "canon") to "Canon",
        listOf("synology", "diskstation") to "Synology",
        listOf("qnap") to "QNAP",
        listOf("roku") to "Roku",
        listOf("shield", "nvidia") to "NVIDIA",
        listOf("philips hue", "hue bridge") to "Philips Hue",
        listOf("shelly") to "Shelly",
        listOf("webos", "lg ") to "LG",
        listOf("bose") to "Bose",
    )
}
