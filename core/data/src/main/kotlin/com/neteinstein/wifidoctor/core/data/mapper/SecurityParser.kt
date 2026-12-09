package com.neteinstein.wifidoctor.core.data.mapper

import com.neteinstein.wifidoctor.core.model.WifiSecurity

/**
 * Derives the strongest advertised security from `ScanResult.capabilities`,
 * e.g. `[RSN-PSK+SAE-CCMP][ESS]` → WPA3 (transition mode).
 */
internal object SecurityParser {
    fun parse(capabilities: String?): WifiSecurity {
        val caps = capabilities.orEmpty().uppercase()
        return when {
            "EAP" in caps || "802.1X" in caps -> WifiSecurity.ENTERPRISE
            "SAE" in caps -> WifiSecurity.WPA3
            "OWE" in caps -> WifiSecurity.OWE
            "RSN" in caps || "WPA2" in caps -> WifiSecurity.WPA2
            "WPA" in caps -> WifiSecurity.WPA
            "WEP" in caps -> WifiSecurity.WEP
            else -> WifiSecurity.OPEN
        }
    }
}
