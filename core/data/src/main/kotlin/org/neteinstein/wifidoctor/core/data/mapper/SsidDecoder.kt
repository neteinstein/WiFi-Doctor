package org.neteinstein.wifidoctor.core.data.mapper

internal object SsidDecoder {
    private const val UNKNOWN_SSID = "<unknown ssid>"

    /** Strips the quotes Android wraps UTF-8 SSIDs with and normalises unknown/hidden SSIDs to "". */
    fun decode(raw: String?): String {
        val value = raw?.trim().orEmpty()
        if (value.equals(UNKNOWN_SSID, ignoreCase = true)) return ""
        return if (value.length >= 2 && value.startsWith('"') && value.endsWith('"')) {
            value.substring(1, value.length - 1)
        } else {
            value
        }
    }
}
