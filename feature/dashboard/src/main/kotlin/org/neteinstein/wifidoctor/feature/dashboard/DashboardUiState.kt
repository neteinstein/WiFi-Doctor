package org.neteinstein.wifidoctor.feature.dashboard

import androidx.compose.runtime.Immutable
import org.neteinstein.wifidoctor.core.domain.usecase.ChannelAdvice
import org.neteinstein.wifidoctor.core.model.BandOccupancy
import org.neteinstein.wifidoctor.core.model.ConnectedNetwork
import org.neteinstein.wifidoctor.core.model.LatencySnapshot
import org.neteinstein.wifidoctor.core.model.NetworkKey
import org.neteinstein.wifidoctor.core.model.OptimizationReport
import org.neteinstein.wifidoctor.core.model.ScanStability
import org.neteinstein.wifidoctor.core.model.WifiBand
import org.neteinstein.wifidoctor.core.ui.component.SpectrumLayer
import org.neteinstein.wifidoctor.core.ui.component.SpectrumOverlays

@Immutable
data class DashboardUiState(
    val isLoading: Boolean = true,
    val isScanning: Boolean = false,
    val isWifiEnabled: Boolean = true,
    val lastUpdatedMillis: Long? = null,
    val totalNetworks: Int = 0,
    val selectedBand: WifiBand = WifiBand.GHZ_2_4,
    val bands: List<BandSummary> = emptyList(),
    val selectedOccupancy: BandOccupancy = BandOccupancy.empty(WifiBand.GHZ_2_4),
    val isSelectedBandSupported: Boolean = true,
    val connectedNetwork: ConnectedNetwork? = null,
    val channelAdvice: ChannelAdvice? = null,
    /** Band shown by the spectrum card, or `null` for every band at once. */
    val spectrumFilter: WifiBand? = null,
    val spectrumOverlays: SpectrumOverlays = SpectrumOverlays(visible = DEFAULT_LAYERS),
    val report: OptimizationReport = OptimizationReport.EMPTY,
    /** How many scans in this spot the numbers and suggestions are averaged over. */
    val scanStability: ScanStability = ScanStability.SETTLED,
    /** The connected network, when the user has not claimed it yet: offered as a one-tap "this is mine". */
    val claimableConnectedKey: NetworkKey? = null,
    /** Live ping to the router and the internet; `null` while not connected to Wi-Fi. */
    val latency: LatencySnapshot? = null,
    /** The user paused the ping: [latency] is frozen and nothing is sent. */
    val isPingPaused: Boolean = false,
) {
    val supportedBands: Set<WifiBand> get() = bands.filter { it.isSupported }.map { it.band }.toSet()

    companion object {
        val DEFAULT_LAYERS = SpectrumLayer.entries.toSet()
    }
}

/** What the user chose to see on the spectrum card. */
internal data class SpectrumView(val filter: WifiBand? = null, val layers: Set<SpectrumLayer> = DashboardUiState.DEFAULT_LAYERS)

@Immutable
data class BandSummary(val occupancy: BandOccupancy, val isSupported: Boolean) {
    val band: WifiBand get() = occupancy.band
}

/** One-off messages surfaced as snackbars. */
enum class DashboardMessage {
    SCAN_THROTTLED,
    WIFI_DISABLED,
    PERMISSION_MISSING,
    LOCATION_DISABLED,
}
