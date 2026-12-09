package org.neteinstein.wifidoctor.feature.settings.di

import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module
import org.neteinstein.wifidoctor.feature.settings.SettingsViewModel

val settingsModule = module {
    viewModelOf(::SettingsViewModel)
}
