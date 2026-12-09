package com.neteinstein.wifidoctor.core.model

/** Strongest security protocol advertised by an access point. */
enum class WifiSecurity {
    OPEN,
    OWE,
    WEP,
    WPA,
    WPA2,
    WPA3,
    ENTERPRISE,
    ;

    val isSecure: Boolean get() = this != OPEN && this != WEP
}
