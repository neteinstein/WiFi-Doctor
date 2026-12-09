package com.neteinstein.wifidoctor

import com.neteinstein.wifidoctor.core.domain.usecase.ObserveUserPreferencesUseCase
import com.neteinstein.wifidoctor.core.model.ThemeMode
import com.neteinstein.wifidoctor.core.model.UserPreferences
import com.neteinstein.wifidoctor.core.testing.FakeUserPreferencesRepository
import com.neteinstein.wifidoctor.core.testing.MainDispatcherRule
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test

class MainViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `exposes preferences eagerly`() {
        val repository = FakeUserPreferencesRepository(UserPreferences(themeMode = ThemeMode.DARK, useDynamicColor = true))
        val viewModel = MainViewModel(ObserveUserPreferencesUseCase(repository))

        val state = viewModel.uiState.value
        assertEquals(MainUiState.Success(repository.preferences.value), state)
        assertTrue(state.useDynamicColor)
    }

    @Test
    fun `resolves the theme`() {
        fun state(mode: ThemeMode) = MainUiState.Success(UserPreferences(themeMode = mode))

        assertTrue(state(ThemeMode.SYSTEM).isDarkTheme(systemInDarkTheme = true))
        assertFalse(state(ThemeMode.SYSTEM).isDarkTheme(systemInDarkTheme = false))
        assertTrue(state(ThemeMode.DARK).isDarkTheme(systemInDarkTheme = false))
        assertFalse(state(ThemeMode.LIGHT).isDarkTheme(systemInDarkTheme = true))
        assertTrue(MainUiState.Loading.isDarkTheme(systemInDarkTheme = true))
        assertFalse(MainUiState.Loading.useDynamicColor)
    }
}
