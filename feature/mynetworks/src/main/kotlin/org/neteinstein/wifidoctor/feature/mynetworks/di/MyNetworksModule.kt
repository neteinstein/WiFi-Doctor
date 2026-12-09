package org.neteinstein.wifidoctor.feature.mynetworks.di

import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module
import org.neteinstein.wifidoctor.feature.mynetworks.MyNetworksViewModel

val myNetworksModule = module {
    viewModelOf(::MyNetworksViewModel)
}
