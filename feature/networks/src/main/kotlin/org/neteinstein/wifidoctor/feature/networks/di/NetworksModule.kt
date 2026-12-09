package org.neteinstein.wifidoctor.feature.networks.di

import org.koin.core.module.dsl.viewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module
import org.neteinstein.wifidoctor.feature.networks.detail.NetworkDetailViewModel
import org.neteinstein.wifidoctor.feature.networks.list.NetworksViewModel

val networksModule = module {
    viewModelOf(::NetworksViewModel)
    viewModel { (bssid: String) ->
        NetworkDetailViewModel(bssid = bssid, observeNetwork = get(), observeOptimizationReport = get(), setNetworkOwned = get())
    }
}
