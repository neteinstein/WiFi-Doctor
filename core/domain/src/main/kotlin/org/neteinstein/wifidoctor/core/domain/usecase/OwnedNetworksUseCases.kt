package org.neteinstein.wifidoctor.core.domain.usecase

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import org.neteinstein.wifidoctor.core.domain.repository.OwnedNetworksRepository
import org.neteinstein.wifidoctor.core.model.NetworkKey
import org.neteinstein.wifidoctor.core.model.OptimizationReport
import org.neteinstein.wifidoctor.core.model.OwnedNetworks

class ObserveOwnedNetworksUseCase(private val repository: OwnedNetworksRepository) {
    operator fun invoke(): Flow<OwnedNetworks> = repository.ownedNetworks.distinctUntilChanged()
}

class SetNetworkOwnedUseCase(private val repository: OwnedNetworksRepository) {
    suspend operator fun invoke(key: NetworkKey, owned: Boolean) = repository.setOwned(key, owned)
}

/**
 * Optimisation advice for the user's networks, recomputed on every scan and whenever ownership changes.
 * Based on the steady scan, like every other screen that shows advice, so they all say the same thing.
 */
class ObserveOptimizationReportUseCase(
    private val observeScanState: ObserveScanStateUseCase,
    private val observeOwnedNetworks: ObserveOwnedNetworksUseCase,
    private val getSteadyScan: GetSteadyScanUseCase,
    private val getOptimizationReport: GetOptimizationReportUseCase,
) {
    operator fun invoke(): Flow<OptimizationReport> = combine(observeScanState(), observeOwnedNetworks()) { scan, owned ->
        getOptimizationReport(getSteadyScan(scan).networks, owned, scan.supportedBands)
    }.distinctUntilChanged()
}
