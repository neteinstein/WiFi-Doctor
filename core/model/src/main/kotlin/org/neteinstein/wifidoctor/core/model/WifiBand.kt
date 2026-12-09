package org.neteinstein.wifidoctor.core.model

/**
 * Wi-Fi frequency bands supported by the app, with the spectrum (in MHz) each one spans.
 */
enum class WifiBand(val startFrequencyMhz: Int, val endFrequencyMhz: Int) {
    GHZ_2_4(startFrequencyMhz = 2400, endFrequencyMhz = 2495),
    GHZ_5(startFrequencyMhz = 5150, endFrequencyMhz = 5895),
    GHZ_6(startFrequencyMhz = 5925, endFrequencyMhz = 7125),
    ;

    val spectrum: FrequencyRange get() = FrequencyRange(startFrequencyMhz, endFrequencyMhz)

    companion object {
        /** Returns the band a given (primary or center) frequency belongs to, or `null` if unknown. */
        fun fromFrequency(frequencyMhz: Int): WifiBand? = entries.firstOrNull { frequencyMhz in it.startFrequencyMhz..it.endFrequencyMhz }
    }
}
