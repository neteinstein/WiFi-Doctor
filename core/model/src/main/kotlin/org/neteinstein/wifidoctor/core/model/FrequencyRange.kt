package org.neteinstein.wifidoctor.core.model

/**
 * A closed range of radio spectrum, in MHz.
 */
data class FrequencyRange(val startMhz: Int, val endMhz: Int) {
    init {
        require(endMhz >= startMhz) { "endMhz ($endMhz) must be >= startMhz ($startMhz)" }
    }

    val widthMhz: Int get() = endMhz - startMhz

    val centerMhz: Int get() = (startMhz + endMhz) / 2

    operator fun contains(frequencyMhz: Int): Boolean = frequencyMhz in startMhz..endMhz

    /** Number of MHz shared with [other]; 0 when the ranges do not overlap (touching edges do not count). */
    fun overlapMhz(other: FrequencyRange): Int = (minOf(endMhz, other.endMhz) - maxOf(startMhz, other.startMhz)).coerceAtLeast(0)

    fun overlaps(other: FrequencyRange): Boolean = overlapMhz(other) > 0

    companion object {
        fun centeredAt(centerMhz: Int, widthMhz: Int): FrequencyRange = FrequencyRange(centerMhz - widthMhz / 2, centerMhz + widthMhz / 2)
    }
}
