package com.neteinstein.wifidoctor.core.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import com.neteinstein.wifidoctor.core.domain.repository.UserPreferencesRepository
import com.neteinstein.wifidoctor.core.model.ThemeMode
import com.neteinstein.wifidoctor.core.model.UserPreferences
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

internal class DataStoreUserPreferencesRepository(private val dataStore: DataStore<Preferences>) : UserPreferencesRepository {
    private val defaults = UserPreferences()

    override val preferences: Flow<UserPreferences> = dataStore.data
        .catch { error -> if (error is IOException) emit(emptyPreferences()) else throw error }
        .map { prefs ->
            UserPreferences(
                themeMode = prefs[Keys.THEME_MODE]
                    ?.let { stored -> ThemeMode.entries.firstOrNull { it.name == stored } }
                    ?: defaults.themeMode,
                useDynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: defaults.useDynamicColor,
                autoScanEnabled = prefs[Keys.AUTO_SCAN] ?: defaults.autoScanEnabled,
                pingPaused = prefs[Keys.PING_PAUSED] ?: defaults.pingPaused,
            )
        }

    override suspend fun setThemeMode(themeMode: ThemeMode) {
        dataStore.edit { it[Keys.THEME_MODE] = themeMode.name }
    }

    override suspend fun setDynamicColor(enabled: Boolean) {
        dataStore.edit { it[Keys.DYNAMIC_COLOR] = enabled }
    }

    override suspend fun setAutoScan(enabled: Boolean) {
        dataStore.edit { it[Keys.AUTO_SCAN] = enabled }
    }

    override suspend fun setPingPaused(paused: Boolean) {
        dataStore.edit { it[Keys.PING_PAUSED] = paused }
    }

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val AUTO_SCAN = booleanPreferencesKey("auto_scan")
        val PING_PAUSED = booleanPreferencesKey("ping_paused")
    }
}
