package com.neteinstein.wifidoctor.core.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.neteinstein.wifidoctor.core.domain.repository.OwnedNetworksRepository
import com.neteinstein.wifidoctor.core.model.NetworkKey
import com.neteinstein.wifidoctor.core.model.OwnedNetworks
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

/** Stores owned networks on the device only, next to the other preferences (and backed up with them). */
internal class DataStoreOwnedNetworksRepository(private val dataStore: DataStore<Preferences>) : OwnedNetworksRepository {
    override val ownedNetworks: Flow<OwnedNetworks> = dataStore.data
        .catch { error -> if (error is IOException) emit(emptyPreferences()) else throw error }
        .map { prefs ->
            val ssids = prefs[Keys.SSIDS].orEmpty().map { NetworkKey.Ssid(it) }
            val hidden = prefs[Keys.HIDDEN_BSSIDS].orEmpty().map { NetworkKey.HiddenBssid(it) }
            OwnedNetworks((ssids + hidden).toSet())
        }

    override suspend fun setOwned(key: NetworkKey, owned: Boolean) {
        val (preference, value) = when (key) {
            is NetworkKey.Ssid -> Keys.SSIDS to key.ssid
            is NetworkKey.HiddenBssid -> Keys.HIDDEN_BSSIDS to key.bssid.lowercase()
        }
        dataStore.edit { prefs ->
            val current = prefs[preference].orEmpty()
            prefs[preference] = if (owned) current + value else current - value
        }
    }

    private object Keys {
        val SSIDS = stringSetPreferencesKey("owned_ssids")
        val HIDDEN_BSSIDS = stringSetPreferencesKey("owned_hidden_bssids")
    }
}
