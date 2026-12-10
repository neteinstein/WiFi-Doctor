package org.neteinstein.wifidoctor.core.domain.usecase

import kotlin.math.abs
import kotlin.math.roundToInt
import org.neteinstein.wifidoctor.core.model.ScanLogEntry
import org.neteinstein.wifidoctor.core.model.ScanSample
import org.neteinstein.wifidoctor.core.model.ScanStability
import org.neteinstein.wifidoctor.core.model.SteadyScan
import org.neteinstein.wifidoctor.core.model.WifiScanState

/**
 * Merges the scans taken where the phone is now into one steadier picture of the surroundings.
 *
 * A single scan reads every signal a few dB off and misses some access points altogether, which is enough
 * to flip a channel suggestion from one scan to the next. Averaging the recent scans fixes that, but only
 * while the phone stays put: walking to another room changes the signals for real, so scans that no longer
 * look like the latest one are left out and the count starts again.
 */
class GetSteadyScanUseCase {
    operator fun invoke(scan: WifiScanState): SteadyScan {
        // No history (nothing recorded yet): the latest scan is all there is.
        val recent = scan.recentScans.ifEmpty { listOf(ScanSample(scan.lastUpdatedMillis ?: 0L, scan.networks)) }
        val latest = recent.last()
        val earlier = recent.asReversed().drop(1).takeWhile { latest.timeMillis - it.timeMillis <= MAX_AGE_MILLIS }
        val here = earlier.takeWhile { it.isComparableTo(latest) && !movedBetween(it, latest) }
        val window = listOf(latest) + here

        // An access point a scan missed is still there: keep it while one of the last few scans heard it.
        // The window is newest first, so each one is described by its latest sighting.
        val audible = window.take(MISSED_SCANS_TOLERATED + 1).flatMap { it.networks }.distinctBy { it.bssid }
        val readings = window.flatMap { it.networks }.groupBy({ it.bssid }, { it.rssiDbm })
        val networks = audible
            .map { network -> network.copy(rssiDbm = readings.getValue(network.bssid).average().roundToInt()) }
            .sortedWith(STRONGEST_FIRST)

        val left = earlier.getOrNull(here.size)
        return SteadyScan(networks, ScanStability(scanCount = window.size, hasMoved = left != null && left.isComparableTo(latest)))
    }

    /** A scan with no networks (Wi-Fi off, no permission) says nothing about where the phone was. */
    private fun ScanSample.isComparableTo(other: ScanSample): Boolean = networks.isNotEmpty() && other.networks.isNotEmpty()

    /**
     * Whether the signals differ too much for both scans to come from one spot. Judged on the strongest
     * access points of the latest scan: they are the nearest, so they change the most when the phone moves,
     * and one the earlier scan did not hear at all has changed as much as one that went quiet.
     */
    private fun movedBetween(earlier: ScanSample, latest: ScanSample): Boolean {
        val before = earlier.networks.associate { it.bssid to it.rssiDbm }
        val shifts = latest.networks
            .sortedByDescending { it.rssiDbm }
            .take(REFERENCE_NETWORKS)
            .map { abs(it.rssiDbm - (before[it.bssid] ?: NOT_HEARD_DBM)) }
            .sorted()
        // The median ignores the odd access point that jumps on its own (a door closing, someone walking by).
        val median = (shifts[(shifts.size - 1) / 2] + shifts[shifts.size / 2]) / 2.0
        return median >= ScanLogEntry.SIGNAL_CHANGE_DB
    }

    private companion object {
        /** The surroundings change on their own: older scans no longer describe them, moved or not. */
        const val MAX_AGE_MILLIS = 5 * 60_000L

        /** Scans in a row that may miss an access point before it counts as gone. */
        const val MISSED_SCANS_TOLERATED = 2

        /** How many of the strongest access points decide whether the phone moved. */
        const val REFERENCE_NETWORKS = 8

        /** Signal assumed for an access point a scan did not hear: about the weakest a phone reports. */
        const val NOT_HEARD_DBM = -90
    }
}
