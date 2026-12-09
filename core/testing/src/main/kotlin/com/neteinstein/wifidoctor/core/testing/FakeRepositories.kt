package com.neteinstein.wifidoctor.core.testing

import com.neteinstein.wifidoctor.core.domain.repository.ConnectionRepository
import com.neteinstein.wifidoctor.core.domain.repository.LatencyRepository
import com.neteinstein.wifidoctor.core.domain.repository.OwnedNetworksRepository
import com.neteinstein.wifidoctor.core.domain.repository.UserPreferencesRepository
import com.neteinstein.wifidoctor.core.domain.repository.WifiScanRepository
import com.neteinstein.wifidoctor.core.model.ConnectedNetwork
import com.neteinstein.wifidoctor.core.model.NetworkKey
import com.neteinstein.wifidoctor.core.model.OwnedNetworks
import com.neteinstein.wifidoctor.core.model.ScanRequestResult
import com.neteinstein.wifidoctor.core.model.ThemeMode
import com.neteinstein.wifidoctor.core.model.UserPreferences
import com.neteinstein.wifidoctor.core.model.WifiNetwork
import com.neteinstein.wifidoctor.core.model.WifiScanState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

class FakeWifiScanRepository(initialState: WifiScanState = WifiScanState()) : WifiScanRepository {
    override val scanState = MutableStateFlow(initialState)

    var nextScanResult: ScanRequestResult = ScanRequestResult.STARTED
    var scanThrottleEnabled = true
    var scanRequests: Int = 0
        private set

    override suspend fun requestScan(): ScanRequestResult {
        scanRequests++
        return nextScanResult
    }

    override fun isScanThrottleEnabled(): Boolean = scanThrottleEnabled

    fun emitNetworks(networks: List<WifiNetwork>, lastUpdatedMillis: Long = 1_000L) =
        scanState.update { it.copy(networks = networks, lastUpdatedMillis = lastUpdatedMillis) }
}

class FakeConnectionRepository(initial: ConnectedNetwork? = null) : ConnectionRepository {
    override val connectedNetwork = MutableStateFlow(initial)
}

class FakeUserPreferencesRepository(initial: UserPreferences = UserPreferences()) : UserPreferencesRepository {
    override val preferences = MutableStateFlow(initial)

    override suspend fun setThemeMode(themeMode: ThemeMode) = preferences.update { it.copy(themeMode = themeMode) }

    override suspend fun setDynamicColor(enabled: Boolean) = preferences.update { it.copy(useDynamicColor = enabled) }

    override suspend fun setAutoScan(enabled: Boolean) = preferences.update { it.copy(autoScanEnabled = enabled) }

    override suspend fun setPingPaused(paused: Boolean) = preferences.update { it.copy(pingPaused = paused) }
}

class FakeOwnedNetworksRepository(initial: OwnedNetworks = OwnedNetworks()) : OwnedNetworksRepository {
    override val ownedNetworks = MutableStateFlow(initial)

    override suspend fun setOwned(key: NetworkKey, owned: Boolean) =
        ownedNetworks.update { OwnedNetworks(if (owned) it.keys + key else it.keys - key) }
}

/**
 * Answers each ping with the next value queued for its host, then keeps repeating the last one;
 * a host with nothing queued never replies.
 */
class FakeLatencyRepository(private val replies: Map<String, List<Float?>> = emptyMap()) : LatencyRepository {
    val pinged = mutableListOf<String>()
    var localNetworkAccess = true
    private val answered = mutableMapOf<String, Int>()

    override suspend fun ping(host: String, timeoutMillis: Int): Float? {
        pinged += host
        val queue = replies[host].orEmpty()
        val index = answered.getOrElse(host) { 0 }
        answered[host] = index + 1
        return if (index < queue.size) queue[index] else queue.lastOrNull()
    }

    override fun hasLocalNetworkAccess(): Boolean = localNetworkAccess
}
