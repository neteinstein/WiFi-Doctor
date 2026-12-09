package com.neteinstein.wifidoctor.feature.settings

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.neteinstein.wifidoctor.core.domain.usecase.ObserveUserPreferencesUseCase
import com.neteinstein.wifidoctor.core.domain.usecase.SetAutoScanUseCase
import com.neteinstein.wifidoctor.core.domain.usecase.SetDynamicColorUseCase
import com.neteinstein.wifidoctor.core.domain.usecase.SetThemeModeUseCase
import com.neteinstein.wifidoctor.core.model.ThemeMode
import com.neteinstein.wifidoctor.core.model.UserPreferences
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@Immutable
sealed interface SettingsUiState {
    data object Loading : SettingsUiState

    data class Success(val preferences: UserPreferences) : SettingsUiState
}

class SettingsViewModel(
    observeUserPreferences: ObserveUserPreferencesUseCase,
    private val setThemeMode: SetThemeModeUseCase,
    private val setDynamicColor: SetDynamicColorUseCase,
    private val setAutoScan: SetAutoScanUseCase,
) : ViewModel() {
    val uiState: StateFlow<SettingsUiState> = observeUserPreferences()
        .map<UserPreferences, SettingsUiState>(SettingsUiState::Success)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), SettingsUiState.Loading)

    fun onThemeModeChange(themeMode: ThemeMode) {
        viewModelScope.launch { setThemeMode(themeMode) }
    }

    fun onDynamicColorChange(enabled: Boolean) {
        viewModelScope.launch { setDynamicColor(enabled) }
    }

    fun onAutoScanChange(enabled: Boolean) {
        viewModelScope.launch { setAutoScan(enabled) }
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
