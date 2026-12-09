package org.neteinstein.wifidoctor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import org.neteinstein.wifidoctor.core.domain.usecase.ObserveUserPreferencesUseCase
import org.neteinstein.wifidoctor.core.model.ThemeMode
import org.neteinstein.wifidoctor.core.model.UserPreferences

sealed interface MainUiState {
    data object Loading : MainUiState

    data class Success(val preferences: UserPreferences) : MainUiState

    /** Resolves the theme; [systemInDarkTheme] is only consulted when following the system. */
    fun isDarkTheme(systemInDarkTheme: Boolean): Boolean = when ((this as? Success)?.preferences?.themeMode ?: ThemeMode.SYSTEM) {
        ThemeMode.SYSTEM -> systemInDarkTheme
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val useDynamicColor: Boolean get() = (this as? Success)?.preferences?.useDynamicColor ?: false
}

class MainViewModel(observeUserPreferences: ObserveUserPreferencesUseCase) : ViewModel() {
    /** Eagerly started so the splash screen can stay up until the theme is known (no flash of wrong theme). */
    val uiState: StateFlow<MainUiState> = observeUserPreferences()
        .map<UserPreferences, MainUiState>(MainUiState::Success)
        .stateIn(viewModelScope, SharingStarted.Eagerly, MainUiState.Loading)
}
