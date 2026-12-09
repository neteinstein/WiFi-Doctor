package com.neteinstein.wifidoctor.core.data.source

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiInfo
import com.neteinstein.wifidoctor.core.model.ExcludeFromCoverage
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn

@ExcludeFromCoverage
internal class AndroidConnectionDataSource(context: Context, private val ioDispatcher: CoroutineDispatcher) : ConnectionDataSource {
    private val connectivityManager: ConnectivityManager = requireNotNull(context.getSystemService(ConnectivityManager::class.java))

    override val connectionInfo: Flow<RawConnectionInfo?> = callbackFlow {
        var currentNetwork: Network? = null
        // FLAG_INCLUDE_LOCATION_INFO un-redacts SSID/BSSID when the app holds the required permission.
        val callback = object : ConnectivityManager.NetworkCallback(FLAG_INCLUDE_LOCATION_INFO) {
            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                val info = capabilities.transportInfo as? WifiInfo ?: return
                currentNetwork = network
                trySend(info.toRaw())
            }

            override fun onLost(network: Network) {
                if (network == currentNetwork) {
                    currentNetwork = null
                    trySend(null)
                }
            }
        }
        trySend(null)
        val request = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .build()
        connectivityManager.registerNetworkCallback(request, callback)
        awaitClose { connectivityManager.unregisterNetworkCallback(callback) }
    }.conflate().distinctUntilChanged().flowOn(ioDispatcher)

    private fun WifiInfo.toRaw() = RawConnectionInfo(
        ssid = ssid,
        bssid = bssid,
        frequencyMhz = frequency,
        rssiDbm = rssi,
        linkSpeedMbps = linkSpeed,
        wifiStandard = wifiStandard,
    )
}
