package org.neteinstein.wifidoctor.feature.signal.di

import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module
import org.neteinstein.wifidoctor.feature.signal.InterferenceViewModel
import org.neteinstein.wifidoctor.feature.signal.SignalMeterViewModel

val signalModule = module {
    viewModelOf(::SignalMeterViewModel)
    viewModelOf(::InterferenceViewModel)
}
