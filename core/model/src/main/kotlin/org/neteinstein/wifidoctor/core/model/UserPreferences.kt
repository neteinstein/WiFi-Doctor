package org.neteinstein.wifidoctor.core.model

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
}

data class UserPreferences(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val useDynamicColor: Boolean = false,
    val autoScanEnabled: Boolean = true,
    /** The user paused the dashboard ping; nothing is sent until they resume it, even after a restart. */
    val pingPaused: Boolean = false,
)
