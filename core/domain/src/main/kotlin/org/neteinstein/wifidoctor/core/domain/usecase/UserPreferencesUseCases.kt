package org.neteinstein.wifidoctor.core.domain.usecase

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import org.neteinstein.wifidoctor.core.domain.repository.UserPreferencesRepository
import org.neteinstein.wifidoctor.core.model.ThemeMode
import org.neteinstein.wifidoctor.core.model.UserPreferences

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
