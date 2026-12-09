package com.neteinstein.wifidoctor.feature.dashboard

import androidx.compose.runtime.Immutable
import com.neteinstein.wifidoctor.core.domain.usecase.ChannelAdvice
import com.neteinstein.wifidoctor.core.model.BandOccupancy
import com.neteinstein.wifidoctor.core.model.ConnectedNetwork
import com.neteinstein.wifidoctor.core.model.WifiBand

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
)

@Immutable
data class BandSummary(val occupancy: BandOccupancy, val isSupported: Boolean) {
    val band: WifiBand get() = occupancy.band
}

/** One-off messages surfaced as snackbars. */
enum class DashboardMessage {
    SCAN_THROTTLED,
    WIFI_DISABLED,
    PERMISSION_MISSING,
}
