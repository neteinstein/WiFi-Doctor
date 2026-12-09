package com.neteinstein.wifidoctor.core.ui.component

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

/**
 * Returns an action that asks for Android 17's local network permission, which apps targeting API 37
 * need to reach any device on the Wi-Fi, the router included. Does nothing on earlier versions, where
 * local network access needs no permission. [onResult] runs once the user answered.
 */
@Composable
fun rememberLocalNetworkAccessRequest(onResult: () -> Unit = {}): () -> Unit =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.CINNAMON_BUN) {
        rememberPermissionRequest(arrayOf(Manifest.permission.ACCESS_LOCAL_NETWORK), onResult)
    } else {
        {}
    }

/**
 * Returns an action that asks for Android's "Nearby devices" permission needed to measure the
 * distance to access points with Wi-Fi RTT. Android 12L asks for precise location instead, which the
 * app already holds by then.
 */
@Composable
fun rememberWifiRangingPermissionRequest(onResult: () -> Unit = {}): () -> Unit = rememberPermissionRequest(
    permissions = arrayOf(
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.NEARBY_WIFI_DEVICES
        } else {
            Manifest.permission.ACCESS_FINE_LOCATION
        },
    ),
    onResult = onResult,
)

/** Returns an action that asks for the "Nearby devices" permission needed to listen to Bluetooth devices. */
@Composable
fun rememberBluetoothScanPermissionRequest(onResult: () -> Unit = {}): () -> Unit =
    rememberPermissionRequest(arrayOf(Manifest.permission.BLUETOOTH_SCAN), onResult)

/**
 * Returns an action that asks for [permissions]. Once Android stops showing the dialog (after the
 * user denied it twice), the action opens the app's settings instead, where they can still allow it;
 * screens re-check their permissions when they come back to the foreground.
 */
@Composable
fun rememberPermissionRequest(permissions: Array<String>, onResult: () -> Unit = {}): () -> Unit {
    val context = LocalContext.current
    val activity = LocalActivity.current
    var asked by rememberSaveable { mutableStateOf(false) }
    val currentOnResult by rememberUpdatedState(onResult)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        asked = true
        currentOnResult()
    }
    return {
        val canAsk = !asked || permissions.any { activity?.shouldShowRequestPermissionRationale(it) == true }
        if (canAsk) launcher.launch(permissions) else context.openAppSettings()
    }
}

private fun Context.openAppSettings() {
    try {
        startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    } catch (_: ActivityNotFoundException) {
        // Heavily customised builds may lack the screen; the prompt stays on screen meanwhile.
    }
}
