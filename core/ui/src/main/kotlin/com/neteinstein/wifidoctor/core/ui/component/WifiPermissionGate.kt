package com.neteinstein.wifidoctor.core.ui.component

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.Uri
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
import androidx.compose.material.icons.rounded.LocationOff
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.WifiFind
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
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
import androidx.core.location.LocationManagerCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.neteinstein.wifidoctor.core.designsystem.component.AuroraBackground
import com.neteinstein.wifidoctor.core.designsystem.component.EnterAnimation
import com.neteinstein.wifidoctor.core.designsystem.component.RadarSweep
import com.neteinstein.wifidoctor.core.designsystem.theme.WifiDoctorMotion
import com.neteinstein.wifidoctor.core.ui.R

/**
 * Runtime permissions needed to read Wi-Fi scan results. `WifiManager.getScanResults()` and `startScan()`
 * require precise location on every Android version, 13+ included; Android 12+ asks for both together.
 */
val wifiScanPermissions: Array<String> = arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)

/** What still stands between the app and Wi-Fi scan results. */
enum class ScanAccess {
    GRANTED,
    NEEDS_PERMISSION,

    /** Only approximate location was granted: Android shares no scan results with it. */
    NEEDS_PRECISE,

    /** System Location is off: Android withholds scan results even from apps with permission. */
    LOCATION_OFF,
}

private fun Context.isGranted(permission: String): Boolean =
    ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

private fun Context.scanAccess(): ScanAccess {
    val locationManager = getSystemService(LocationManager::class.java)
    return when {
        isGranted(Manifest.permission.ACCESS_FINE_LOCATION) ->
            if (locationManager == null ||
                LocationManagerCompat.isLocationEnabled(locationManager)
            ) {
                ScanAccess.GRANTED
            } else {
                ScanAccess.LOCATION_OFF
            }

        isGranted(Manifest.permission.ACCESS_COARSE_LOCATION) -> ScanAccess.NEEDS_PRECISE

        else -> ScanAccess.NEEDS_PERMISSION
    }
}

/**
 * Shows [content] once Wi-Fi scan results are readable; otherwise an explanatory screen (prominent
 * disclosure) that asks for precise location, or for Location to be turned on. Re-checks on resume and
 * whenever Location is toggled, so a change made in system settings is picked up immediately.
 */
@Composable
fun WifiPermissionGate(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val context = LocalContext.current
    var access by remember { mutableStateOf(context.scanAccess()) }
    var denials by rememberSaveable { mutableIntStateOf(0) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        access = context.scanAccess()
        if (access == ScanAccess.NEEDS_PERMISSION || access == ScanAccess.NEEDS_PRECISE) denials++
    }
    LifecycleResumeEffect(Unit) {
        access = context.scanAccess()
        onPauseOrDispose { }
    }
    DisposableEffect(context) {
        // Location can be toggled from Quick Settings without the activity ever pausing.
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                access = context.scanAccess()
            }
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(LocationManager.MODE_CHANGED_ACTION),
            ContextCompat.RECEIVER_EXPORTED,
        )
        onDispose { context.unregisterReceiver(receiver) }
    }

    AnimatedContent(
        targetState = access,
        modifier = modifier,
        transitionSpec = {
            (fadeIn(tween(WifiDoctorMotion.MEDIUM_MILLIS)) + scaleIn(initialScale = 0.96f))
                .togetherWith(fadeOut(tween(WifiDoctorMotion.SHORT_MILLIS)))
        },
        label = "permissionGate",
    ) { current ->
        if (current == ScanAccess.GRANTED) {
            content()
        } else {
            // After two denials Android stops showing the dialog, so send the user to settings instead.
            val permanentlyDenied = denials >= 2 && current != ScanAccess.LOCATION_OFF
            ScanAccessRationale(
                access = current,
                permanentlyDenied = permanentlyDenied,
                onAction = {
                    when {
                        current == ScanAccess.LOCATION_OFF -> context.openSettings(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))

                        permanentlyDenied -> context.openSettings(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
                        )

                        else -> launcher.launch(wifiScanPermissions)
                    }
                },
            )
        }
    }
}

private fun Context.openSettings(intent: Intent) {
    try {
        startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
        // Some heavily customised builds lack the screen; the gate keeps explaining what is needed.
    }
}

private val ScanAccess.titleRes: Int
    get() = when (this) {
        ScanAccess.NEEDS_PRECISE -> R.string.core_ui_permission_precise_title
        ScanAccess.LOCATION_OFF -> R.string.core_ui_location_off_title
        else -> R.string.core_ui_permission_title
    }

private val ScanAccess.messageRes: Int
    get() = when (this) {
        ScanAccess.NEEDS_PRECISE -> R.string.core_ui_permission_precise_message
        ScanAccess.LOCATION_OFF -> R.string.core_ui_location_off_message
        else -> R.string.core_ui_permission_message
    }

private val ScanAccess.actionRes: Int
    get() = when (this) {
        ScanAccess.NEEDS_PRECISE -> R.string.core_ui_permission_precise_grant
        ScanAccess.LOCATION_OFF -> R.string.core_ui_location_off_action
        else -> R.string.core_ui_permission_grant
    }

/** The explanation [WifiPermissionGate] shows until scan results are readable; public for screenshot tests. */
@Composable
fun ScanAccessRationale(access: ScanAccess, permanentlyDenied: Boolean, onAction: () -> Unit, modifier: Modifier = Modifier) {
    AuroraBackground(modifier = modifier.fillMaxSize()) {
        // The aurora is not a Surface, so text on it would otherwise fall back to black, even in the dark theme.
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
            RationaleContent(access, permanentlyDenied, onAction)
        }
    }
}

@Composable
private fun RationaleContent(access: ScanAccess, permanentlyDenied: Boolean, onAction: () -> Unit) {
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
                    imageVector = if (access == ScanAccess.LOCATION_OFF) Icons.Rounded.LocationOff else Icons.Rounded.WifiFind,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(48.dp),
                )
            }
        }
        Spacer(Modifier.height(24.dp))
        EnterAnimation(index = 1) {
            Text(
                text = stringResource(access.titleRes),
                style = MaterialTheme.typography.headlineMedium,
                textAlign = TextAlign.Center,
            )
        }
        Spacer(Modifier.height(12.dp))
        EnterAnimation(index = 2) {
            Text(
                text = stringResource(access.messageRes),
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
                Button(onClick = onAction, modifier = Modifier.widthIn(min = 220.dp).height(52.dp)) {
                    Text(stringResource(if (permanentlyDenied) R.string.core_ui_permission_open_settings else access.actionRes))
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
