package com.neteinstein.wifidoctor.core.designsystem.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.neteinstein.wifidoctor.core.designsystem.theme.WifiDoctorMotion

/**
 * Staggered entrance: content fades, scales and slides up, delayed by its [index] in a list.
 */
@Composable
fun EnterAnimation(index: Int, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val state = remember { MutableTransitionState(false).apply { targetState = true } }
    val delay = index * WifiDoctorMotion.STAGGER_MILLIS
    AnimatedVisibility(
        visibleState = state,
        modifier = modifier,
        enter = fadeIn(tween(WifiDoctorMotion.MEDIUM_MILLIS, delay)) +
            slideInVertically(tween(WifiDoctorMotion.LONG_MILLIS, delay, WifiDoctorMotion.EmphasizedDecelerate)) { it / 5 } +
            scaleIn(tween(WifiDoctorMotion.LONG_MILLIS, delay, WifiDoctorMotion.EmphasizedDecelerate), initialScale = 0.94f),
    ) {
        content()
    }
}
