@file:ExcludeFromCoverage

package com.neteinstein.wifidoctor.core.ui

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import com.neteinstein.wifidoctor.core.model.ExcludeFromCoverage

/** Provided by the app's navigation host so feature screens can opt into shared element transitions. */
val LocalSharedTransitionScope = staticCompositionLocalOf<SharedTransitionScope?> { null }

/** The [AnimatedVisibilityScope] of the navigation entry currently being displayed. */
val LocalAnimatedVisibilityScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

/**
 * Applies `sharedBounds` when the navigation host provides the required scopes; a no-op otherwise
 * (e.g. in previews), so screens never crash without them.
 */
@Suppress("ModifierFactoryExtensionFunction")
@Composable
fun Modifier.sharedBoundsIfAvailable(key: Any): Modifier {
    val sharedScope = LocalSharedTransitionScope.current ?: return this
    val visibilityScope = LocalAnimatedVisibilityScope.current ?: return this
    return with(sharedScope) {
        this@sharedBoundsIfAvailable.sharedBounds(
            sharedContentState = rememberSharedContentState(key),
            animatedVisibilityScope = visibilityScope,
        )
    }
}
