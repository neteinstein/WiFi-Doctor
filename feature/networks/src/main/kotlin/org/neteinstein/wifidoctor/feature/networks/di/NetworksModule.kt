package org.neteinstein.wifidoctor.feature.networks.di

import org.koin.core.module.dsl.viewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module
import org.neteinstein.wifidoctor.feature.networks.detail.NetworkDetailViewModel
import org.neteinstein.wifidoctor.feature.networks.list.NetworksViewModel
import org.neteinstein.wifidoctor.feature.networks.log.ScanLogViewModel

val networksModule = module {
    viewModelOf(::NetworksViewModel)
    viewModelOf(::ScanLogViewModel)
    viewModel { (bssid: String) ->
        NetworkDetailViewModel(
            bssid = bssid,
            observeNetwork = get(),
            observeOptimizationReport = get(),
            observeConnectedNetwork = get(),
            assessSignal = get(),
            setNetworkOwned = get(),
        )
    }
}
