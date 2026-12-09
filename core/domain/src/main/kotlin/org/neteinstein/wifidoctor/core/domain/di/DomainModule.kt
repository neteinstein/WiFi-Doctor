package org.neteinstein.wifidoctor.core.domain.di

import org.koin.core.module.dsl.factoryOf
import org.koin.dsl.module
import org.neteinstein.wifidoctor.core.domain.usecase.CalculateBandOccupancyUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.FilterNetworksUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.GetBluetoothStatusUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.GetChannelAdviceUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.GetOptimizationReportUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.ObserveBandOccupanciesUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.ObserveBluetoothDevicesUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.ObserveConnectedNetworkUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.ObserveLatencyUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.ObserveNetworkUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.ObserveOptimizationReportUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.ObserveOwnedNetworksUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.ObservePeriodicScanUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.ObserveRangingUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.ObserveScanStateUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.ObserveTrackerScansUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.ObserveUserPreferencesUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.RequestScanUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.ScanNetworkDevicesUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.SetAutoScanUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.SetDynamicColorUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.SetNetworkOwnedUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.SetPingPausedUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.SetThemeModeUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.TrackBluetoothDeviceUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.TrackSignalUseCase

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
