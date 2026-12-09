package com.neteinstein.wifidoctor.core.domain.usecase

import com.neteinstein.wifidoctor.core.domain.repository.OwnedNetworksRepository
import com.neteinstein.wifidoctor.core.model.NetworkKey
import com.neteinstein.wifidoctor.core.model.OptimizationReport
import com.neteinstein.wifidoctor.core.model.OwnedNetworks
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

class ObserveOwnedNetworksUseCase(private val repository: OwnedNetworksRepository) {
    operator fun invoke(): Flow<OwnedNetworks> = repository.ownedNetworks.distinctUntilChanged()
}

class SetNetworkOwnedUseCase(private val repository: OwnedNetworksRepository) {
    suspend operator fun invoke(key: NetworkKey, owned: Boolean) = repository.setOwned(key, owned)
}

/** Optimisation advice for the user's networks, recomputed on every scan and whenever ownership changes. */
class ObserveOptimizationReportUseCase(
    private val observeScanState: ObserveScanStateUseCase,
    private val observeOwnedNetworks: ObserveOwnedNetworksUseCase,
    private val getOptimizationReport: GetOptimizationReportUseCase,
) {
    operator fun invoke(): Flow<OptimizationReport> = combine(observeScanState(), observeOwnedNetworks()) { scan, owned ->
        getOptimizationReport(scan.networks, owned, scan.supportedBands)
    }.distinctUntilChanged()
}
