package com.neteinstein.wifidoctor.feature.dashboard

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.core.net.toUri

/** Speedtest by Ookla; declared in `<queries>` so its launcher can be found on Android 11+. */
internal const val SPEEDTEST_PACKAGE = "org.zwanoo.android.speedtest"
internal const val SPEEDTEST_URL = "https://www.speedtest.net"

/** Waveform's test grades how much latency grows while the line is busy downloading and uploading. */
internal const val BUFFERBLOAT_TEST_URL = "https://www.waveform.com/tools/bufferbloat"

/** Opens the Speedtest app when it is installed, its website otherwise. */
internal fun Context.openSpeedTest() {
    val app = packageManager.getLaunchIntentForPackage(SPEEDTEST_PACKAGE)
    if (app == null || !tryStart(app)) openUrl(SPEEDTEST_URL)
}

internal fun Context.openUrl(url: String) {
    tryStart(Intent(Intent.ACTION_VIEW, url.toUri()))
}

private fun Context.tryStart(intent: Intent): Boolean = try {
    startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    true
} catch (_: ActivityNotFoundException) {
    false
}
