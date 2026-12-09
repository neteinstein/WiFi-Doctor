package org.neteinstein.wifidoctor.core.domain.usecase

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.neteinstein.wifidoctor.core.model.BandOccupancy
import org.neteinstein.wifidoctor.core.model.WifiBand

/** Occupancy analysis for every band, recomputed whenever new scan results arrive. */
class ObserveBandOccupanciesUseCase(
    private val observeScanState: ObserveScanStateUseCase,
    private val calculateBandOccupancy: CalculateBandOccupancyUseCase,
) {
    operator fun invoke(): Flow<Map<WifiBand, BandOccupancy>> = observeScanState().map { state ->
        WifiBand.entries.associateWith { band -> calculateBandOccupancy(band, state.networks) }
    }
}
