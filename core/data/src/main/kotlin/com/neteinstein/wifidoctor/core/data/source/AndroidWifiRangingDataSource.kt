package com.neteinstein.wifidoctor.core.data.source

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.net.wifi.WifiManager
import android.net.wifi.rtt.RangingRequest
import android.net.wifi.rtt.RangingResult
import android.net.wifi.rtt.RangingResultCallback
import android.net.wifi.rtt.WifiRttManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.neteinstein.wifidoctor.core.model.ExcludeFromCoverage
import kotlin.coroutines.resume
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

/** Thin adapter over [WifiRttManager]. */
@ExcludeFromCoverage
internal class AndroidWifiRangingDataSource(private val context: Context, private val ioDispatcher: CoroutineDispatcher) :
    WifiRangingDataSource {
    private val wifiManager: WifiManager = requireNotNull(context.getSystemService(WifiManager::class.java))
    private val rttManager: WifiRttManager? =
        if (context.packageManager.hasSystemFeature(PackageManager.FEATURE_WIFI_RTT)) {
            context.getSystemService(WifiRttManager::class.java)
        } else {
            null
        }

    override fun isAvailable(): Boolean = rttManager?.isAvailable == true

    // Apps targeting 13+ range with Nearby devices; Android 12L still asks for precise location.
    override fun hasPermission(): Boolean {
        val permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.NEARBY_WIFI_DEVICES
        } else {
            Manifest.permission.ACCESS_FINE_LOCATION
        }
        return ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    }

    @SuppressLint("MissingPermission") // Callers check hasPermission(); a revoked one ends in the catch below.
    override suspend fun range(bssid: String): RawRange? {
        val manager = rttManager?.takeIf { it.isAvailable && hasPermission() } ?: return null
        return try {
            val accessPoint = wifiManager.scanResults.firstOrNull { it.BSSID.equals(bssid, ignoreCase = true) } ?: return null
            val request = RangingRequest.Builder().addAccessPoint(accessPoint).build()
            withTimeoutOrNull(TIMEOUT_MILLIS) {
                suspendCancellableCoroutine { continuation ->
                    manager.startRanging(
                        request,
                        ioDispatcher.asExecutor(),
                        object : RangingResultCallback() {
                            override fun onRangingFailure(code: Int) {
                                if (continuation.isActive) continuation.resume(null)
                            }

                            override fun onRangingResults(results: List<RangingResult>) {
                                val success = results.firstOrNull { it.status == RangingResult.STATUS_SUCCESS }
                                if (continuation.isActive) {
                                    continuation.resume(success?.let { RawRange(it.distanceMm, it.distanceStdDevMm) })
                                }
                            }
                        },
                    )
                }
            }
        } catch (_: SecurityException) {
            null
        } catch (_: IllegalArgumentException) {
            // The scan result is too old or lacks what ranging needs.
            null
        }
    }

    private companion object {
        const val TIMEOUT_MILLIS = 2_000L
    }
}
