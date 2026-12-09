package com.neteinstein.wifidoctor.core.model

/** IEEE 802.11 generation, with its Wi-Fi Alliance marketing number when it has one. */
enum class WifiStandard(val generation: Int?) {
    LEGACY(generation = null),
    WIFI_4(generation = 4),
    WIFI_5(generation = 5),
    WIFI_6(generation = 6),
    WIFI_7(generation = 7),
    UNKNOWN(generation = null),
}
