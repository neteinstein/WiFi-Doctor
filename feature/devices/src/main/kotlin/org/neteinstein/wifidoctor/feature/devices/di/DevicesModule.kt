package org.neteinstein.wifidoctor.feature.devices.di

import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module
import org.neteinstein.wifidoctor.feature.devices.DevicesViewModel

val devicesModule = module {
    viewModelOf(::DevicesViewModel)
}
