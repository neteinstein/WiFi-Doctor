@file:ExcludeFromCoverage

package org.neteinstein.wifidoctor.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.delay
import org.neteinstein.wifidoctor.core.model.ExcludeFromCoverage

private const val TICK_MILLIS = 1_000L
private const val SECONDS_PER_MINUTE = 60
private const val JUST_NOW_SECONDS = 5

/**
 * Wall clock read by time-relative UI. Screenshot tests provide a fixed one so renders are stable.
 */
val LocalCurrentTimeMillis = staticCompositionLocalOf<() -> Long> { System::currentTimeMillis }

/** "Updated 12 seconds ago", refreshed every second while visible. */
@Composable
fun rememberLastUpdatedLabel(lastUpdatedMillis: Long?): String? {
    if (lastUpdatedMillis == null) return null
    val clock = LocalCurrentTimeMillis.current
    var now by remember { mutableLongStateOf(clock()) }
    LaunchedEffect(lastUpdatedMillis, clock) {
        while (true) {
            now = clock()
            delay(TICK_MILLIS)
        }
    }
    val seconds = ((now - lastUpdatedMillis) / TICK_MILLIS).toInt().coerceAtLeast(0)
    return when {
        seconds < JUST_NOW_SECONDS -> stringResource(R.string.core_ui_updated_just_now)
        seconds < SECONDS_PER_MINUTE -> pluralStringResource(R.plurals.core_ui_updated_seconds_ago, seconds, seconds)
        else -> (seconds / SECONDS_PER_MINUTE).let { pluralStringResource(R.plurals.core_ui_updated_minutes_ago, it, it) }
    }
}
