package org.neteinstein.wifidoctor.core.model

/**
 * Channel bandwidth advertised by an access point.
 *
 * [MHZ_80_PLUS_80] uses two non-contiguous 80 MHz segments, so it occupies 160 MHz in total.
 */
enum class ChannelWidth(val segmentWidthMhz: Int, val segments: Int = 1) {
    MHZ_20(segmentWidthMhz = 20),
    MHZ_40(segmentWidthMhz = 40),
    MHZ_80(segmentWidthMhz = 80),
    MHZ_160(segmentWidthMhz = 160),
    MHZ_80_PLUS_80(segmentWidthMhz = 80, segments = 2),
    MHZ_320(segmentWidthMhz = 320),
    ;

    val totalWidthMhz: Int get() = segmentWidthMhz * segments

    companion object {
        /** The contiguous width of [widthMhz] MHz, or `null` if there is none. */
        fun ofMhz(widthMhz: Int): ChannelWidth? = entries.firstOrNull { it.segments == 1 && it.segmentWidthMhz == widthMhz }
    }
}
