package org.neteinstein.wifidoctor.core.data.di

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.factoryOf
import org.koin.core.qualifier.named
import org.koin.dsl.module
import org.neteinstein.wifidoctor.core.data.discovery.AndroidLanDiscoveryDataSource
import org.neteinstein.wifidoctor.core.data.discovery.DefaultNetworkDevicesRepository
import org.neteinstein.wifidoctor.core.data.discovery.LanDiscoveryDataSource
import org.neteinstein.wifidoctor.core.data.mapper.ConnectionInfoMapper
import org.neteinstein.wifidoctor.core.data.mapper.ScanResultMapper
import org.neteinstein.wifidoctor.core.data.repository.DataStoreOwnedNetworksRepository
import org.neteinstein.wifidoctor.core.data.repository.DataStoreUserPreferencesRepository
import org.neteinstein.wifidoctor.core.data.repository.DefaultBluetoothRepository
import org.neteinstein.wifidoctor.core.data.repository.DefaultConnectionRepository
import org.neteinstein.wifidoctor.core.data.repository.DefaultLatencyRepository
import org.neteinstein.wifidoctor.core.data.repository.DefaultWifiRangingRepository
import org.neteinstein.wifidoctor.core.data.repository.DefaultWifiScanRepository
import org.neteinstein.wifidoctor.core.data.repository.InMemorySiteSurveyRepository
import org.neteinstein.wifidoctor.core.data.source.AndroidBluetoothDataSource
import org.neteinstein.wifidoctor.core.data.source.AndroidConnectionDataSource
import org.neteinstein.wifidoctor.core.data.source.AndroidPingDataSource
import org.neteinstein.wifidoctor.core.data.source.AndroidWifiRangingDataSource
import org.neteinstein.wifidoctor.core.data.source.AndroidWifiScanDataSource
import org.neteinstein.wifidoctor.core.data.source.BluetoothDataSource
import org.neteinstein.wifidoctor.core.data.source.ConnectionDataSource
import org.neteinstein.wifidoctor.core.data.source.PingDataSource
import org.neteinstein.wifidoctor.core.data.source.WifiRangingDataSource
import org.neteinstein.wifidoctor.core.data.source.WifiScanDataSource
import org.neteinstein.wifidoctor.core.domain.repository.BluetoothRepository
import org.neteinstein.wifidoctor.core.domain.repository.ConnectionRepository
import org.neteinstein.wifidoctor.core.domain.repository.LatencyRepository
import org.neteinstein.wifidoctor.core.domain.repository.NetworkDevicesRepository
import org.neteinstein.wifidoctor.core.domain.repository.OwnedNetworksRepository
import org.neteinstein.wifidoctor.core.domain.repository.SiteSurveyRepository
import org.neteinstein.wifidoctor.core.domain.repository.UserPreferencesRepository
import org.neteinstein.wifidoctor.core.domain.repository.WifiRangingRepository
import org.neteinstein.wifidoctor.core.domain.repository.WifiScanRepository
import org.neteinstein.wifidoctor.core.domain.time.TimeProvider

val IoDispatcher = named("IoDispatcher")
val ApplicationScope = named("ApplicationScope")

val dataModule = module {
    single<CoroutineDispatcher>(IoDispatcher) { Dispatchers.IO }
    single<CoroutineScope>(ApplicationScope) { CoroutineScope(SupervisorJob() + Dispatchers.Default) }
    single<TimeProvider> { TimeProvider.System }

    single<DataStore<Preferences>> {
        PreferenceDataStoreFactory.create(produceFile = { androidContext().preferencesDataStoreFile("user_preferences") })
    }

    single<WifiScanDataSource> { AndroidWifiScanDataSource(androidContext(), get(IoDispatcher)) }
    single<ConnectionDataSource> { AndroidConnectionDataSource(androidContext(), get(IoDispatcher)) }
    single<PingDataSource> { AndroidPingDataSource(androidContext()) }

    factoryOf(::ScanResultMapper)
    factoryOf(::ConnectionInfoMapper)

    single<WifiScanRepository> {
        DefaultWifiScanRepository(
            dataSource = get(),
            mapper = get(),
            timeProvider = get(),
            applicationScope = get(ApplicationScope),
            ioDispatcher = get(IoDispatcher),
        )
    }
    single<ConnectionRepository> { DefaultConnectionRepository(get(), get(), get(ApplicationScope)) }
    single<UserPreferencesRepository> { DataStoreUserPreferencesRepository(get()) }
    single<OwnedNetworksRepository> { DataStoreOwnedNetworksRepository(get()) }
    single<LatencyRepository> { DefaultLatencyRepository(get(), get(IoDispatcher)) }
    single<LanDiscoveryDataSource> { AndroidLanDiscoveryDataSource(androidContext(), get(IoDispatcher)) }
    single<NetworkDevicesRepository> { DefaultNetworkDevicesRepository(get(), get(IoDispatcher)) }

    single<BluetoothDataSource> { AndroidBluetoothDataSource(androidContext()) }
    single<BluetoothRepository> { DefaultBluetoothRepository(get(), get()) }
    single<WifiRangingDataSource> { AndroidWifiRangingDataSource(androidContext(), get(IoDispatcher)) }
    single<WifiRangingRepository> { DefaultWifiRangingRepository(get(), get()) }
    single<SiteSurveyRepository> { InMemorySiteSurveyRepository() }
}
