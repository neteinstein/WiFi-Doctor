package com.neteinstein.wifidoctor.feature.dashboard.di

import com.neteinstein.wifidoctor.feature.dashboard.DashboardViewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

val dashboardModule = module {
    viewModelOf(::DashboardViewModel)
}
