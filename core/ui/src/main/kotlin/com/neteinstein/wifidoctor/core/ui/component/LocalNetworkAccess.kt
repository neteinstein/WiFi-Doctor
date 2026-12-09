package com.neteinstein.wifidoctor.core.ui.component

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

/**
 * Returns an action that asks for Android 17's local network permission, which apps targeting API 37
 * need to reach any device on the Wi-Fi, the router included. Once Android stops showing the dialog
 * (after the user denied it twice), the action opens the app's settings instead. Does nothing on
 * earlier versions, where local network access needs no permission.
 */
@Composable
fun rememberLocalNetworkAccessRequest(): () -> Unit = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.CINNAMON_BUN) {
    rememberLocalNetworkPermissionRequest()
} else {
    {}
}

@RequiresApi(Build.VERSION_CODES.CINNAMON_BUN)
@Composable
private fun rememberLocalNetworkPermissionRequest(): () -> Unit {
    val context = LocalContext.current
    val activity = LocalActivity.current
    var asked by rememberSaveable { mutableStateOf(false) }
    // Nothing to do with the answer: callers re-check the permission on their own schedule.
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { asked = true }
    return {
        val permission = Manifest.permission.ACCESS_LOCAL_NETWORK
        val canAsk = !asked || activity?.shouldShowRequestPermissionRationale(permission) == true
        if (canAsk) {
            launcher.launch(permission)
        } else {
            try {
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            } catch (_: ActivityNotFoundException) {
                // Heavily customised builds may lack the screen; the prompt stays on screen meanwhile.
            }
        }
    }
}
