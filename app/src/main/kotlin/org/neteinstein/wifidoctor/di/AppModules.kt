package org.neteinstein.wifidoctor.di

import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module
import org.neteinstein.wifidoctor.MainViewModel
import org.neteinstein.wifidoctor.core.data.di.dataModule
import org.neteinstein.wifidoctor.core.data.router.di.routerDataModule
import org.neteinstein.wifidoctor.core.domain.di.domainModule
import org.neteinstein.wifidoctor.core.domain.di.routerDomainModule
import org.neteinstein.wifidoctor.feature.dashboard.di.dashboardModule
import org.neteinstein.wifidoctor.feature.devices.di.devicesModule
import org.neteinstein.wifidoctor.feature.mynetworks.di.myNetworksModule
import org.neteinstein.wifidoctor.feature.networks.di.networksModule
import org.neteinstein.wifidoctor.feature.router.di.routerModule
import org.neteinstein.wifidoctor.feature.settings.di.settingsModule
import org.neteinstein.wifidoctor.feature.signal.di.signalModule
import org.neteinstein.wifidoctor.feature.survey.di.surveyModule
import org.neteinstein.wifidoctor.feature.tracker.di.signalTrackerModule

val appModule = module {
    viewModelOf(::MainViewModel)
}

/** Every Koin module of the app, in dependency order. */
val appModules = listOf(
    dataModule,
    routerDataModule,
    domainModule,
    routerDomainModule,
    dashboardModule,
    networksModule,
    myNetworksModule,
    settingsModule,
    signalTrackerModule,
    devicesModule,
    signalModule,
    surveyModule,
    routerModule,
    appModule,
)
