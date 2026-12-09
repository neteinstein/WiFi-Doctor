package com.neteinstein.wifidoctor.feature.networks.di

import com.neteinstein.wifidoctor.feature.networks.detail.NetworkDetailViewModel
import com.neteinstein.wifidoctor.feature.networks.list.NetworksViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

val networksModule = module {
    viewModelOf(::NetworksViewModel)
    viewModel { (bssid: String) ->
        NetworkDetailViewModel(bssid = bssid, observeNetwork = get(), observeOptimizationReport = get(), setNetworkOwned = get())
    }
}
