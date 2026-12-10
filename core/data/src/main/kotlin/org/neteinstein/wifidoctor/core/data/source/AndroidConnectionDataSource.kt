package org.neteinstein.wifidoctor.core.data.source

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiInfo
import java.net.Inet4Address
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import org.neteinstein.wifidoctor.core.model.ExcludeFromCoverage

@ExcludeFromCoverage
internal class AndroidConnectionDataSource(context: Context, private val ioDispatcher: CoroutineDispatcher) : ConnectionDataSource {
    private val connectivityManager: ConnectivityManager = requireNotNull(context.getSystemService(ConnectivityManager::class.java))

    override val connectionInfo: Flow<RawConnectionInfo?> = callbackFlow {
        var currentNetwork: Network? = null
        var wifiInfo: WifiInfo? = null
        var gateway: String? = null
        // FLAG_INCLUDE_LOCATION_INFO un-redacts SSID/BSSID when the app holds the required permission.
        val callback = object : ConnectivityManager.NetworkCallback(FLAG_INCLUDE_LOCATION_INFO) {
            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                val info = capabilities.transportInfo as? WifiInfo ?: return
                if (network != currentNetwork) gateway = null
                currentNetwork = network
                wifiInfo = info
                trySend(info.toRaw(gateway))
            }

            override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) {
                if (network != currentNetwork) return
                gateway = linkProperties.defaultGateway()
                wifiInfo?.let { trySend(it.toRaw(gateway)) }
            }

            override fun onLost(network: Network) {
                if (network == currentNetwork) {
                    currentNetwork = null
                    wifiInfo = null
                    gateway = null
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

    private fun WifiInfo.toRaw(gateway: String?) = RawConnectionInfo(
        ssid = ssid,
        bssid = bssid,
        frequencyMhz = frequency,
        rssiDbm = rssi,
        linkSpeedMbps = linkSpeed,
        wifiStandard = wifiStandard,
        gatewayAddress = gateway,
        txLinkSpeedMbps = txLinkSpeedMbps,
        rxLinkSpeedMbps = rxLinkSpeedMbps,
        maxTxLinkSpeedMbps = maxSupportedTxLinkSpeedMbps,
        maxRxLinkSpeedMbps = maxSupportedRxLinkSpeedMbps,
    )

    /** The router: the gateway of the default route, IPv4 first since nearly every home router answers on it. */
    private fun LinkProperties.defaultGateway(): String? = routes
        .filter { it.isDefaultRoute && it.hasGateway() }
        .sortedBy { if (it.gateway is Inet4Address) 0 else 1 }
        .firstNotNullOfOrNull { it.gateway?.hostAddress }
}
