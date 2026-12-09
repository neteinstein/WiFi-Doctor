package com.neteinstein.wifidoctor.feature.devices.di

import com.neteinstein.wifidoctor.feature.devices.DevicesViewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

val devicesModule = module {
    viewModelOf(::DevicesViewModel)
}
