package com.neteinstein.wifidoctor.core.ui.component

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.WifiFind
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.neteinstein.wifidoctor.core.designsystem.component.AuroraBackground
import com.neteinstein.wifidoctor.core.designsystem.component.EnterAnimation
import com.neteinstein.wifidoctor.core.designsystem.component.RadarSweep
import com.neteinstein.wifidoctor.core.designsystem.theme.WifiDoctorMotion
import com.neteinstein.wifidoctor.core.ui.R

/** Runtime permissions required to read Wi-Fi scan results on the running Android version. */
val wifiScanPermissions: Array<String>
    get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        arrayOf(Manifest.permission.NEARBY_WIFI_DEVICES)
    } else {
        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
    }

private fun Context.hasWifiScanPermission(): Boolean = wifiScanPermissions.first().let { permission ->
    ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED
}

/**
 * Shows [content] once the Wi-Fi scanning permission is granted; otherwise an explanatory
 * onboarding screen (prominent disclosure) that requests it. Re-checks on resume, so granting the
 * permission from system settings is picked up immediately.
 */
@Composable
fun WifiPermissionGate(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(context.hasWifiScanPermission()) }
    var denials by rememberSaveable { mutableIntStateOf(0) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        granted = context.hasWifiScanPermission()
        if (!granted) denials++
    }
    LifecycleResumeEffect(Unit) {
        granted = context.hasWifiScanPermission()
        onPauseOrDispose { }
    }

    AnimatedContent(
        targetState = granted,
        modifier = modifier,
        transitionSpec = {
            (fadeIn(tween(WifiDoctorMotion.MEDIUM_MILLIS)) + scaleIn(initialScale = 0.96f))
                .togetherWith(fadeOut(tween(WifiDoctorMotion.SHORT_MILLIS)))
        },
        label = "permissionGate",
    ) { isGranted ->
        if (isGranted) {
            content()
        } else {
            // After two denials Android stops showing the dialog, so send the user to settings instead.
            val permanentlyDenied = denials >= 2
            PermissionRationale(
                permanentlyDenied = permanentlyDenied,
                onGrant = {
                    if (permanentlyDenied) context.openAppSettings() else launcher.launch(wifiScanPermissions)
                },
            )
        }
    }
}

private fun Context.openAppSettings() {
    startActivity(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )
}

@Composable
private fun PermissionRationale(permanentlyDenied: Boolean, onGrant: () -> Unit, modifier: Modifier = Modifier) {
    AuroraBackground(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 28.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            EnterAnimation(index = 0) {
                Box(contentAlignment = Alignment.Center) {
                    RadarSweep(isScanning = true, modifier = Modifier.size(200.dp))
                    Icon(
                        imageVector = Icons.Rounded.WifiFind,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(48.dp),
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
            EnterAnimation(index = 1) {
                Text(
                    text = stringResource(R.string.core_ui_permission_title),
                    style = MaterialTheme.typography.headlineMedium,
                    textAlign = TextAlign.Center,
                )
            }
            Spacer(Modifier.height(12.dp))
            EnterAnimation(index = 2) {
                Text(
                    text = stringResource(
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            R.string.core_ui_permission_message_nearby
                        } else {
                            R.string.core_ui_permission_message_location
                        },
                    ),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.widthIn(max = 480.dp),
                )
            }
            Spacer(Modifier.height(24.dp))
            Column(modifier = Modifier.widthIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                BenefitRow(index = 3, icon = Icons.Rounded.WifiFind, text = stringResource(R.string.core_ui_permission_point_scan))
                BenefitRow(index = 4, icon = Icons.Rounded.GraphicEq, text = stringResource(R.string.core_ui_permission_point_spectrum))
                BenefitRow(index = 5, icon = Icons.Rounded.Router, text = stringResource(R.string.core_ui_permission_point_channel))
            }
            Spacer(Modifier.height(32.dp))
            EnterAnimation(index = 6) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (permanentlyDenied) {
                        Text(
                            text = stringResource(R.string.core_ui_permission_denied),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                    Button(onClick = onGrant, modifier = Modifier.widthIn(min = 220.dp).height(52.dp)) {
                        Text(
                            stringResource(
                                if (permanentlyDenied) R.string.core_ui_permission_open_settings else R.string.core_ui_permission_grant,
                            ),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BenefitRow(index: Int, icon: ImageVector, text: String) {
    EnterAnimation(index = index) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text(text = text, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
