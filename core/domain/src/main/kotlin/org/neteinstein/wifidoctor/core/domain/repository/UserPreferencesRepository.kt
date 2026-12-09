package org.neteinstein.wifidoctor.core.domain.repository

import kotlinx.coroutines.flow.Flow
import org.neteinstein.wifidoctor.core.model.ThemeMode
import org.neteinstein.wifidoctor.core.model.UserPreferences

interface UserPreferencesRepository {
    val preferences: Flow<UserPreferences>

    suspend fun setThemeMode(themeMode: ThemeMode)

    suspend fun setDynamicColor(enabled: Boolean)

    suspend fun setAutoScan(enabled: Boolean)

    suspend fun setPingPaused(paused: Boolean)
}
