package org.neteinstein.wifidoctor.core.data.router.di

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import org.koin.android.ext.koin.androidContext
import org.koin.core.qualifier.named
import org.koin.dsl.module
import org.neteinstein.wifidoctor.core.data.di.IoDispatcher
import org.neteinstein.wifidoctor.core.data.router.DefaultRouterClientFactory
import org.neteinstein.wifidoctor.core.data.router.DefaultRouterRepository
import org.neteinstein.wifidoctor.core.data.router.RouterClientFactory
import org.neteinstein.wifidoctor.core.data.router.http.AndroidRouterSocketFactory
import org.neteinstein.wifidoctor.core.data.router.http.RouterSocketFactory
import org.neteinstein.wifidoctor.core.data.router.store.AndroidKeystoreCipher
import org.neteinstein.wifidoctor.core.data.router.store.DataStoreRouterLoginRepository
import org.neteinstein.wifidoctor.core.data.router.store.SecretCipher
import org.neteinstein.wifidoctor.core.domain.repository.RouterLoginRepository
import org.neteinstein.wifidoctor.core.domain.repository.RouterRepository

/** The remembered router login's own DataStore file, apart from the backed-up user preferences. */
val RouterLoginStore = named("RouterLoginStore")

/** Logging in to the user's router: one session for the whole app, and the (encrypted) remembered login. */
val routerDataModule = module {
    single<DataStore<Preferences>>(RouterLoginStore) {
        PreferenceDataStoreFactory.create(produceFile = {
            androidContext().preferencesDataStoreFile(DataStoreRouterLoginRepository.FILE_NAME)
        })
    }
    single<RouterSocketFactory> { AndroidRouterSocketFactory(androidContext(), get(IoDispatcher)) }
    single<RouterClientFactory> { DefaultRouterClientFactory(get()) }
    single<RouterRepository> { DefaultRouterRepository(get(), get(), get(), get(), get(IoDispatcher)) }
    single<SecretCipher> { AndroidKeystoreCipher() }
    single<RouterLoginRepository> { DataStoreRouterLoginRepository(get(RouterLoginStore), get(), get(IoDispatcher)) }
}
