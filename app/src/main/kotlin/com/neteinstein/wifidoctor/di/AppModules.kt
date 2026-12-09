package com.neteinstein.wifidoctor.di

import com.neteinstein.wifidoctor.MainViewModel
import com.neteinstein.wifidoctor.core.data.di.dataModule
import com.neteinstein.wifidoctor.core.domain.di.domainModule
import com.neteinstein.wifidoctor.feature.dashboard.di.dashboardModule
import com.neteinstein.wifidoctor.feature.devices.di.devicesModule
import com.neteinstein.wifidoctor.feature.mynetworks.di.myNetworksModule
import com.neteinstein.wifidoctor.feature.networks.di.networksModule
import com.neteinstein.wifidoctor.feature.settings.di.settingsModule
import com.neteinstein.wifidoctor.feature.tracker.di.signalTrackerModule
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

val appModule = module {
    viewModelOf(::MainViewModel)
}

/** Every Koin module of the app, in dependency order. */
val appModules = listOf(
    dataModule,
    domainModule,
    dashboardModule,
    networksModule,
    myNetworksModule,
    settingsModule,
    signalTrackerModule,
    devicesModule,
    appModule,
)
