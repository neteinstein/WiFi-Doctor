package org.neteinstein.wifidoctor.core.data.source

import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.wifi.ScanResult
import android.net.wifi.WifiManager
import android.os.Build
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import org.neteinstein.wifidoctor.core.model.ExcludeFromCoverage
import org.neteinstein.wifidoctor.core.model.WifiBand

/**
 * Thin adapter over [WifiManager]. All decision making lives in the (unit tested) repository and mappers.
 */
@ExcludeFromCoverage
internal class AndroidWifiScanDataSource(private val context: Context, private val ioDispatcher: CoroutineDispatcher) :
    WifiScanDataSource {
    private val wifiManager: WifiManager = requireNotNull(context.getSystemService(WifiManager::class.java))
    private val locationManager: LocationManager? = context.getSystemService(LocationManager::class.java)

    override val scanResults: Flow<List<RawScanResult>> = callbackFlow {
        val callback = object : WifiManager.ScanResultsCallback() {
            override fun onScanResultsAvailable() {
                trySend(readScanResults())
            }
        }
        trySend(readScanResults())
        wifiManager.registerScanResultsCallback(ioDispatcher.asExecutor(), callback)
        awaitClose { wifiManager.unregisterScanResultsCallback(callback) }
    }.conflate().flowOn(ioDispatcher)

    override val wifiEnabled: Flow<Boolean> = callbackFlow {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                trySend(wifiManager.isWifiEnabled)
            }
        }
        trySend(wifiManager.isWifiEnabled)
        // WIFI_STATE_CHANGED_ACTION is a protected broadcast that only the platform can send.
        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(WifiManager.WIFI_STATE_CHANGED_ACTION),
            ContextCompat.RECEIVER_EXPORTED,
        )
        awaitClose { context.unregisterReceiver(receiver) }
    }.distinctUntilChanged().flowOn(ioDispatcher)

    // getScanResults() and startScan() require precise location on every Android version, 13+ included.
    override fun hasScanPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    // Android withholds scan results while Location is off, even from apps holding the permission.
    override fun isLocationEnabled(): Boolean = locationManager?.let(LocationManagerCompat::isLocationEnabled) ?: true

    override fun supportedBands(): Set<WifiBand> = buildSet {
        if (wifiManager.is24GHzBandSupported) add(WifiBand.GHZ_2_4)
        if (wifiManager.is5GHzBandSupported) add(WifiBand.GHZ_5)
        if (wifiManager.is6GHzBandSupported) add(WifiBand.GHZ_6)
    }

    @Suppress("DEPRECATION") // No replacement API exists to check "scanning always available".
    override fun canScan(): Boolean = wifiManager.isWifiEnabled || wifiManager.isScanAlwaysAvailable

    // startScan() is deprecated without replacement; it is still the only way to request a fresh scan.
    @Suppress("DEPRECATION")
    @SuppressLint("MissingPermission")
    override fun startScan(): Boolean = hasScanPermission() && wifiManager.startScan()

    override fun isScanThrottleEnabled(): Boolean = wifiManager.isScanThrottleEnabled

    @SuppressLint("MissingPermission") // Guarded by hasScanPermission().
    private fun readScanResults(): List<RawScanResult> {
        if (!hasScanPermission()) return emptyList()
        val nowElapsedMillis = SystemClock.elapsedRealtime()
        return try {
            wifiManager.scanResults.map { it.toRaw(nowElapsedMillis) }
        } catch (_: SecurityException) {
            emptyList()
        }
    }

    private fun ScanResult.toRaw(nowElapsedMillis: Long) = RawScanResult(
        bssid = BSSID,
        ssid = ssidCompat(),
        capabilities = capabilities,
        frequencyMhz = frequency,
        centerFrequency0Mhz = centerFreq0,
        centerFrequency1Mhz = centerFreq1,
        channelWidth = channelWidth,
        levelDbm = level,
        wifiStandard = wifiStandard,
        ageMillis = (nowElapsedMillis - timestamp / MICROS_PER_MILLI).coerceAtLeast(0),
        supportsRtt = is80211mcResponder || (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM && is80211azNtbResponder),
        informationElements = informationElements.map { element ->
            val buffer = element.bytes
            RawInformationElement(element.id, element.idExt, ByteArray(buffer.remaining()).also { buffer.duplicate().get(it) })
        },
    )

    private fun ScanResult.ssidCompat(): String? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        wifiSsid?.toString()
    } else {
        @Suppress("DEPRECATION")
        SSID
    }

    private companion object {
        const val MICROS_PER_MILLI = 1_000L
    }
}
