package org.neteinstein.wifidoctor.core.data.router.sagemcom

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import org.neteinstein.wifidoctor.core.model.RouterClient
import org.neteinstein.wifidoctor.core.model.RouterClientLink
import org.neteinstein.wifidoctor.core.model.RouterInfo
import org.neteinstein.wifidoctor.core.model.RouterSnapshot

/**
 * Reads the `/api/v1` REST API of newer Sagemcom firmware, following the field names the reference
 * client accepts (they vary between firmware). It exposes much less than JSON-req: the device and the
 * clients, no radios or line.
 */
internal object SagemcomRestMapper {
    private val json = Json { ignoreUnknownKeys = true }

    fun parse(text: String): JsonElement? = try {
        json.parseToJsonElement(text)
    } catch (_: SerializationException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }

    fun snapshot(device: JsonElement?, clients: List<RouterClient>): RouterSnapshot = RouterSnapshot(info = info(device), clients = clients)

    /** `/api/v1/device`: `[{"device": {"modelname": …, "running": {"version": …}, "uptime": …}}]`. */
    fun info(value: JsonElement?): RouterInfo {
        val device = first(value)?.get("device").asObject() ?: return RouterInfo(manufacturer = MANUFACTURER)
        return RouterInfo(
            model = device.text("modelname"),
            manufacturer = MANUFACTURER,
            firmware = device["running"].asObject()?.text("version"),
            uptimeSeconds = device.long("uptime")?.takeIf { it >= 0 },
        )
    }

    /** `/api/v1/home`: Wi-Fi and Ethernet client lists; `null` when it has neither (then `/api/v1/hosts` has them). */
    fun homeClients(value: JsonElement?): List<RouterClient>? {
        val home = first(value) ?: return null
        val lists = listOf(WIRELESS_LIST to RouterClientLink.WIFI, ETHERNET_LIST to RouterClientLink.ETHERNET)
            .filter { (key, _) -> home[key] is JsonArray }
        if (lists.isEmpty()) return null
        return lists.flatMap { (key, link) -> home[key].asArray().map { client(it, link) } }
    }

    /** `/api/v1/hosts`: a list of hosts, bare or under one of several keys. */
    fun hosts(value: JsonElement?): List<RouterClient> {
        val list = when (value) {
            is JsonArray -> value
            is JsonObject -> HOSTS_KEYS.firstNotNullOfOrNull { value[it] as? JsonArray }
            else -> null
        }
        return list.asArray().map { client(it, link = null) }
    }

    private fun client(entry: JsonObject, link: RouterClientLink?): RouterClient = RouterClient(
        macAddress = entry.first("macAddress", "mac_address", "phys_address")?.uppercase(),
        ipAddress = entry.first("ipAddress", "ip_address"),
        name = entry.first("friendlyname", "friendly_name", "user_host_name") ?: entry.first("hostname", "host_name", "name"),
        link = link ?: link(entry.first("interface_type", "interfaceType", "interface", "connectionType", "connection_type", "type")),
        isActive = ACTIVE_KEYS.firstNotNullOfOrNull { entry.bool(it) } ?: true,
    )

    private fun link(value: String?): RouterClientLink {
        val type = value.orEmpty().lowercase()
        return when {
            "wifi" in type || "wireless" in type || "wlan" in type -> RouterClientLink.WIFI
            "eth" in type || "lan" in type -> RouterClientLink.ETHERNET
            else -> RouterClientLink.UNKNOWN
        }
    }

    private fun first(value: JsonElement?): JsonObject? = when (value) {
        is JsonArray -> value.firstOrNull() as? JsonObject
        is JsonObject -> value
        else -> null
    }

    private fun JsonObject.first(vararg keys: String): String? = keys.firstNotNullOfOrNull { text(it) }

    private const val MANUFACTURER = "Sagemcom"
    private const val WIRELESS_LIST = "wirelessListDevice"
    private const val ETHERNET_LIST = "ethernetListDevice"
    private val HOSTS_KEYS = listOf("hosts", "Hosts", "list", "listDevice", "list_device", "devices")
    private val ACTIVE_KEYS = listOf("active", "isActive")
}
