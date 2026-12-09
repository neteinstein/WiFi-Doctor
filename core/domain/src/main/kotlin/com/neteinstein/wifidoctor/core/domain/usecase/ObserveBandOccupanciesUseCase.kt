package com.neteinstein.wifidoctor.core.domain.usecase

import com.neteinstein.wifidoctor.core.model.BandOccupancy
import com.neteinstein.wifidoctor.core.model.WifiBand
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Occupancy analysis for every band, recomputed whenever new scan results arrive. */
class ObserveBandOccupanciesUseCase(
    private val observeScanState: ObserveScanStateUseCase,
    private val calculateBandOccupancy: CalculateBandOccupancyUseCase,
) {
    operator fun invoke(): Flow<Map<WifiBand, BandOccupancy>> = observeScanState().map { state ->
        WifiBand.entries.associateWith { band -> calculateBandOccupancy(band, state.networks) }
    }
}
