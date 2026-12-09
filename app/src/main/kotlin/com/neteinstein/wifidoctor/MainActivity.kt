package com.neteinstein.wifidoctor

import android.graphics.Color
import android.os.Bundle
import android.view.animation.AnticipateInterpolator
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.neteinstein.wifidoctor.core.designsystem.theme.WifiDoctorTheme
import com.neteinstein.wifidoctor.ui.WifiDoctorApp
import org.koin.androidx.viewmodel.ext.android.viewModel

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModel()

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)

        // Keep the splash until preferences are loaded, so the first frame already has the right theme.
        splashScreen.setKeepOnScreenCondition { viewModel.uiState.value is MainUiState.Loading }
        splashScreen.setOnExitAnimationListener { provider ->
            provider.iconView.animate()
                .scaleX(SPLASH_ICON_EXIT_SCALE)
                .scaleY(SPLASH_ICON_EXIT_SCALE)
                .setInterpolator(AnticipateInterpolator())
                .setDuration(SPLASH_EXIT_MILLIS)
                .start()
            provider.view.animate()
                .alpha(0f)
                .setDuration(SPLASH_EXIT_MILLIS)
                .withEndAction { provider.remove() }
                .start()
        }

        // Required for targetSdk 35+: draw behind the system bars and handle insets in Compose.
        enableEdgeToEdge()

        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            val darkTheme = state.isDarkTheme(isSystemInDarkTheme())

            // Keep the system bar icon colours in sync with the in-app theme (not only the system one).
            DisposableEffect(darkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { darkTheme },
                    navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { darkTheme },
                )
                onDispose { }
            }

            WifiDoctorTheme(darkTheme = darkTheme, dynamicColor = state.useDynamicColor) {
                WifiDoctorApp(versionName = BuildConfig.VERSION_NAME)
            }
        }
    }

    private companion object {
        const val SPLASH_EXIT_MILLIS = 350L
        const val SPLASH_ICON_EXIT_SCALE = 1.6f
    }
}
