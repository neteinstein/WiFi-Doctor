package com.neteinstein.wifidoctor.core.domain.repository

import com.neteinstein.wifidoctor.core.model.ThemeMode
import com.neteinstein.wifidoctor.core.model.UserPreferences
import kotlinx.coroutines.flow.Flow

interface UserPreferencesRepository {
    val preferences: Flow<UserPreferences>

    suspend fun setThemeMode(themeMode: ThemeMode)

    suspend fun setDynamicColor(enabled: Boolean)

    suspend fun setAutoScan(enabled: Boolean)

    suspend fun setPingPaused(paused: Boolean)
}
