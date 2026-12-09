package com.neteinstein.wifidoctor.core.domain.usecase

import com.neteinstein.wifidoctor.core.domain.repository.UserPreferencesRepository
import com.neteinstein.wifidoctor.core.model.ThemeMode
import com.neteinstein.wifidoctor.core.model.UserPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged

class ObserveUserPreferencesUseCase(private val repository: UserPreferencesRepository) {
    operator fun invoke(): Flow<UserPreferences> = repository.preferences.distinctUntilChanged()
}

class SetThemeModeUseCase(private val repository: UserPreferencesRepository) {
    suspend operator fun invoke(themeMode: ThemeMode) = repository.setThemeMode(themeMode)
}

class SetDynamicColorUseCase(private val repository: UserPreferencesRepository) {
    suspend operator fun invoke(enabled: Boolean) = repository.setDynamicColor(enabled)
}

class SetAutoScanUseCase(private val repository: UserPreferencesRepository) {
    suspend operator fun invoke(enabled: Boolean) = repository.setAutoScan(enabled)
}

class SetPingPausedUseCase(private val repository: UserPreferencesRepository) {
    suspend operator fun invoke(paused: Boolean) = repository.setPingPaused(paused)
}
