package com.neteinstein.wifidoctor.core.domain.di

import com.neteinstein.wifidoctor.core.domain.usecase.CalculateBandOccupancyUseCase
import com.neteinstein.wifidoctor.core.domain.usecase.FilterNetworksUseCase
import com.neteinstein.wifidoctor.core.domain.usecase.GetBluetoothStatusUseCase
import com.neteinstein.wifidoctor.core.domain.usecase.GetChannelAdviceUseCase
import com.neteinstein.wifidoctor.core.domain.usecase.GetOptimizationReportUseCase
import com.neteinstein.wifidoctor.core.domain.usecase.ObserveBandOccupanciesUseCase
import com.neteinstein.wifidoctor.core.domain.usecase.ObserveBluetoothDevicesUseCase
import com.neteinstein.wifidoctor.core.domain.usecase.ObserveConnectedNetworkUseCase
import com.neteinstein.wifidoctor.core.domain.usecase.ObserveLatencyUseCase
import com.neteinstein.wifidoctor.core.domain.usecase.ObserveNetworkUseCase
import com.neteinstein.wifidoctor.core.domain.usecase.ObserveOptimizationReportUseCase
import com.neteinstein.wifidoctor.core.domain.usecase.ObserveOwnedNetworksUseCase
import com.neteinstein.wifidoctor.core.domain.usecase.ObservePeriodicScanUseCase
import com.neteinstein.wifidoctor.core.domain.usecase.ObserveRangingUseCase
import com.neteinstein.wifidoctor.core.domain.usecase.ObserveScanStateUseCase
import com.neteinstein.wifidoctor.core.domain.usecase.ObserveTrackerScansUseCase
import com.neteinstein.wifidoctor.core.domain.usecase.ObserveUserPreferencesUseCase
import com.neteinstein.wifidoctor.core.domain.usecase.RequestScanUseCase
import com.neteinstein.wifidoctor.core.domain.usecase.ScanNetworkDevicesUseCase
import com.neteinstein.wifidoctor.core.domain.usecase.SetAutoScanUseCase
import com.neteinstein.wifidoctor.core.domain.usecase.SetDynamicColorUseCase
import com.neteinstein.wifidoctor.core.domain.usecase.SetNetworkOwnedUseCase
import com.neteinstein.wifidoctor.core.domain.usecase.SetPingPausedUseCase
import com.neteinstein.wifidoctor.core.domain.usecase.SetThemeModeUseCase
import com.neteinstein.wifidoctor.core.domain.usecase.TrackBluetoothDeviceUseCase
import com.neteinstein.wifidoctor.core.domain.usecase.TrackSignalUseCase
import org.koin.core.module.dsl.factoryOf
import org.koin.dsl.module

/** Use cases are stateless, so a new instance per injection is cheap and safe. */
val domainModule = module {
    factoryOf(::ObserveScanStateUseCase)
    factoryOf(::RequestScanUseCase)
    factoryOf(::ObservePeriodicScanUseCase)
    factoryOf(::ObserveConnectedNetworkUseCase)
    factoryOf(::ObserveNetworkUseCase)
    factoryOf(::CalculateBandOccupancyUseCase)
    factoryOf(::ObserveBandOccupanciesUseCase)
    factoryOf(::GetChannelAdviceUseCase)
    factoryOf(::FilterNetworksUseCase)
    factoryOf(::ObserveUserPreferencesUseCase)
    factoryOf(::SetThemeModeUseCase)
    factoryOf(::SetDynamicColorUseCase)
    factoryOf(::SetAutoScanUseCase)
    factoryOf(::SetPingPausedUseCase)
    factoryOf(::ObserveOwnedNetworksUseCase)
    factoryOf(::SetNetworkOwnedUseCase)
    factoryOf(::GetOptimizationReportUseCase)
    factoryOf(::ObserveOptimizationReportUseCase)
    factoryOf(::ObserveLatencyUseCase)
    factoryOf(::TrackSignalUseCase)
    factoryOf(::ObserveTrackerScansUseCase)
    factoryOf(::ObserveRangingUseCase)
    factoryOf(::GetBluetoothStatusUseCase)
    factoryOf(::ObserveBluetoothDevicesUseCase)
    factoryOf(::TrackBluetoothDeviceUseCase)
    factoryOf(::ScanNetworkDevicesUseCase)
}
