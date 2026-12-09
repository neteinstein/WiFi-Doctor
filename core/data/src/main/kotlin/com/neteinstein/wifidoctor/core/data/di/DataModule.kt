package com.neteinstein.wifidoctor.core.data.di

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import com.neteinstein.wifidoctor.core.data.mapper.ConnectionInfoMapper
import com.neteinstein.wifidoctor.core.data.mapper.ScanResultMapper
import com.neteinstein.wifidoctor.core.data.repository.DataStoreOwnedNetworksRepository
import com.neteinstein.wifidoctor.core.data.repository.DataStoreUserPreferencesRepository
import com.neteinstein.wifidoctor.core.data.repository.DefaultConnectionRepository
import com.neteinstein.wifidoctor.core.data.repository.DefaultLatencyRepository
import com.neteinstein.wifidoctor.core.data.repository.DefaultWifiScanRepository
import com.neteinstein.wifidoctor.core.data.source.AndroidConnectionDataSource
import com.neteinstein.wifidoctor.core.data.source.AndroidPingDataSource
import com.neteinstein.wifidoctor.core.data.source.AndroidWifiScanDataSource
import com.neteinstein.wifidoctor.core.data.source.ConnectionDataSource
import com.neteinstein.wifidoctor.core.data.source.PingDataSource
import com.neteinstein.wifidoctor.core.data.source.WifiScanDataSource
import com.neteinstein.wifidoctor.core.domain.repository.ConnectionRepository
import com.neteinstein.wifidoctor.core.domain.repository.LatencyRepository
import com.neteinstein.wifidoctor.core.domain.repository.OwnedNetworksRepository
import com.neteinstein.wifidoctor.core.domain.repository.UserPreferencesRepository
import com.neteinstein.wifidoctor.core.domain.repository.WifiScanRepository
import com.neteinstein.wifidoctor.core.domain.time.TimeProvider
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.factoryOf
import org.koin.core.qualifier.named
import org.koin.dsl.module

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
}
