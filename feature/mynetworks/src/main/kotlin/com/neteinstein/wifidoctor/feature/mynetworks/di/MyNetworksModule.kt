package com.neteinstein.wifidoctor.feature.mynetworks.di

import com.neteinstein.wifidoctor.feature.mynetworks.MyNetworksViewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

val myNetworksModule = module {
    viewModelOf(::MyNetworksViewModel)
}
