package org.neteinstein.wifidoctor.feature.dashboard.di

import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module
import org.neteinstein.wifidoctor.feature.dashboard.DashboardViewModel

val dashboardModule = module {
    viewModelOf(::DashboardViewModel)
}
