package org.neteinstein.wifidoctor.core.screenshottesting

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.runner.RunWith
import org.neteinstein.wifidoctor.core.designsystem.theme.WifiDoctorTheme
import org.neteinstein.wifidoctor.core.ui.LocalCurrentTimeMillis
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Newest SDK Robolectric supports; the app itself targets a newer one. */
const val ROBOLECTRIC_SDK = 36

/** Pixel 7 width, tall enough to show a whole scrolling screen in one image. */
const val PHONE = "w412dp-h2000dp-xhdpi"

/** Expanded width: two-pane layouts. */
const val TABLET = "w1280dp-h1400dp-hdpi"

/** The fixed "now" screenshots render with; use it for timestamps shown relative to now. */
const val SCREENSHOT_NOW_MILLIS = 1_765_000_000_000L

/**
 * Base class for Roborazzi screenshot tests, run on the JVM by Robolectric with native graphics.
 *
 * Goldens are stored per module in `src/test/screenshots/`. `./gradlew recordRoborazziDebug`
 * re-records them; `./gradlew verifyRoborazziDebug` (CI) fails when a render differs.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [ROBOLECTRIC_SDK], qualifiers = PHONE)
abstract class ScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    /**
     * Renders [content] in the light theme, then the dark one, and captures both
     * (`<name>_light.png`, `<name>_dark.png`). The clock is driven by hand so infinite
     * animations (aurora, radar) cannot keep the UI from settling, and every capture is taken at
     * the same animation frame.
     */
    protected fun snapshotLightAndDark(name: String, content: @Composable () -> Unit) {
        var darkTheme by mutableStateOf(false)
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            CompositionLocalProvider(LocalCurrentTimeMillis provides { SCREENSHOT_NOW_MILLIS }) {
                WifiDoctorTheme(darkTheme = darkTheme, content = content)
            }
        }
        composeRule.mainClock.advanceTimeBy(SETTLE_MILLIS)
        capture("${name}_light")

        darkTheme = true
        composeRule.mainClock.advanceTimeBy(SETTLE_MILLIS)
        capture("${name}_dark")
    }

    private fun capture(fileName: String) {
        composeRule.onRoot().captureRoboImage("$SCREENSHOT_DIR/$fileName.png")
    }

    private companion object {
        const val SCREENSHOT_DIR = "src/test/screenshots"

        /** Long enough for staggered entry animations and the theme cross-fade to finish. */
        const val SETTLE_MILLIS = 3_000L
    }
}
