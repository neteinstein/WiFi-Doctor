package org.neteinstein.wifidoctor.feature.tracker.di

import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module
import org.neteinstein.wifidoctor.feature.tracker.SignalTrackerViewModel

val signalTrackerModule = module {
    viewModel { params ->
        SignalTrackerViewModel(
            initialBssid = params.getOrNull(),
            observeScanState = get(),
            observeConnectedNetwork = get(),
            trackSignal = get(),
            observeTrackerScans = get(),
            requestScan = get(),
            observeRanging = get(),
            getBluetoothStatus = get(),
            observeBluetoothDevices = get(),
            trackBluetoothDevice = get(),
        )
    }
}
