package com.neteinstein.wifidoctor.core.designsystem.component

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import com.neteinstein.wifidoctor.core.designsystem.theme.WifiDoctorMotion
import com.neteinstein.wifidoctor.core.designsystem.theme.tabularNumbers

/** A number that rolls up or down (like an odometer) whenever its value changes. */
@Composable
fun AnimatedCounter(
    value: Int,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = LocalContentColor.current,
    formatter: (Int) -> String = { it.toString() },
) {
    AnimatedContent(
        targetState = value,
        modifier = modifier,
        transitionSpec = {
            val direction = if (targetState > initialState) 1 else -1
            (
                slideInVertically(tween(WifiDoctorMotion.MEDIUM_MILLIS, easing = WifiDoctorMotion.EmphasizedDecelerate)) {
                    it * direction
                } +
                    fadeIn(tween(WifiDoctorMotion.MEDIUM_MILLIS))
                ).togetherWith(
                slideOutVertically(tween(WifiDoctorMotion.MEDIUM_MILLIS)) { -it * direction } +
                    fadeOut(tween(WifiDoctorMotion.SHORT_MILLIS)),
            ).using(SizeTransform(clip = false))
        },
        label = "animatedCounter",
    ) { target ->
        Text(text = formatter(target), style = style.tabularNumbers, color = color)
    }
}
