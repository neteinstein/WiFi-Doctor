package com.neteinstein.wifidoctor.feature.settings

import com.neteinstein.wifidoctor.core.domain.usecase.ObserveUserPreferencesUseCase
import com.neteinstein.wifidoctor.core.domain.usecase.SetAutoScanUseCase
import com.neteinstein.wifidoctor.core.domain.usecase.SetDynamicColorUseCase
import com.neteinstein.wifidoctor.core.domain.usecase.SetThemeModeUseCase
import com.neteinstein.wifidoctor.core.model.ThemeMode
import com.neteinstein.wifidoctor.core.model.UserPreferences
import com.neteinstein.wifidoctor.core.testing.FakeUserPreferencesRepository
import com.neteinstein.wifidoctor.core.testing.MainDispatcherRule
import com.neteinstein.wifidoctor.core.testing.collectInBackground
import kotlin.test.assertEquals
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

class SettingsViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeUserPreferencesRepository()
    private val viewModel by lazy {
        SettingsViewModel(
            observeUserPreferences = ObserveUserPreferencesUseCase(repository),
            setThemeMode = SetThemeModeUseCase(repository),
            setDynamicColor = SetDynamicColorUseCase(repository),
            setAutoScan = SetAutoScanUseCase(repository),
        )
    }

    @Test
    fun `loads then reflects every change`() = runTest {
        assertEquals(SettingsUiState.Loading, viewModel.uiState.value)
        collectInBackground(viewModel.uiState)
        assertEquals(SettingsUiState.Success(UserPreferences()), viewModel.uiState.value)

        viewModel.onThemeModeChange(ThemeMode.DARK)
        viewModel.onDynamicColorChange(true)
        viewModel.onAutoScanChange(false)

        val expected = UserPreferences(themeMode = ThemeMode.DARK, useDynamicColor = true, autoScanEnabled = false)
        assertEquals(SettingsUiState.Success(expected), viewModel.uiState.value)
        assertEquals(expected, repository.preferences.value)
    }
}
