package org.neteinstein.wifidoctor.core.testing

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update
import org.neteinstein.wifidoctor.core.domain.repository.BluetoothRepository
import org.neteinstein.wifidoctor.core.domain.repository.ConnectionRepository
import org.neteinstein.wifidoctor.core.domain.repository.LatencyRepository
import org.neteinstein.wifidoctor.core.domain.repository.NetworkDevicesRepository
import org.neteinstein.wifidoctor.core.domain.repository.OwnedNetworksRepository
import org.neteinstein.wifidoctor.core.domain.repository.SiteSurveyRepository
import org.neteinstein.wifidoctor.core.domain.repository.UserPreferencesRepository
import org.neteinstein.wifidoctor.core.domain.repository.WifiRangingRepository
import org.neteinstein.wifidoctor.core.domain.repository.WifiScanRepository
import org.neteinstein.wifidoctor.core.model.BluetoothSighting
import org.neteinstein.wifidoctor.core.model.BluetoothStatus
import org.neteinstein.wifidoctor.core.model.ConnectedNetwork
import org.neteinstein.wifidoctor.core.model.DiscoveryEvent
import org.neteinstein.wifidoctor.core.model.LocalSubnet
import org.neteinstein.wifidoctor.core.model.NetworkKey
import org.neteinstein.wifidoctor.core.model.OwnedNetworks
import org.neteinstein.wifidoctor.core.model.RangeMeasurement
import org.neteinstein.wifidoctor.core.model.ScanRequestResult
import org.neteinstein.wifidoctor.core.model.ScanSample
import org.neteinstein.wifidoctor.core.model.SiteSurvey
import org.neteinstein.wifidoctor.core.model.ThemeMode
import org.neteinstein.wifidoctor.core.model.UserPreferences
import org.neteinstein.wifidoctor.core.model.WifiNetwork
import org.neteinstein.wifidoctor.core.model.WifiScanState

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

    /** Delivers [networks] as the only scan so far. */
    fun emitNetworks(networks: List<WifiNetwork>, lastUpdatedMillis: Long = 1_000L) =
        scanState.update { it.copy(networks = networks, lastUpdatedMillis = lastUpdatedMillis, recentScans = emptyList()) }

    /** Delivers [networks] as one more scan after the ones already recorded, like the real repository. */
    fun recordScan(networks: List<WifiNetwork>, timeMillis: Long) = scanState.update {
        val recent = it.recentScans.ifEmpty { listOfNotNull(it.lastUpdatedMillis?.let { time -> ScanSample(time, it.networks) }) }
        it.copy(
            networks = networks,
            lastUpdatedMillis = timeMillis,
            recentScans = (recent + ScanSample(timeMillis, networks)).takeLast(WifiScanState.MAX_RECENT_SCANS),
        )
    }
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

/** Reports [events] for any subnet, then completes. */
class FakeNetworkDevicesRepository(
    var subnet: LocalSubnet? = LocalSubnet(ownAddress = "192.168.1.23", prefixLength = 24, gatewayAddress = "192.168.1.1"),
    var events: List<DiscoveryEvent> = emptyList(),
) : NetworkDevicesRepository {
    var localNetworkAccess = true
    var discoveries = 0
        private set

    override suspend fun localSubnet(): LocalSubnet? = subnet

    override fun hasLocalNetworkAccess(): Boolean = localNetworkAccess

    override fun discover(subnet: LocalSubnet): Flow<DiscoveryEvent> = flow {
        discoveries++
        events.forEach { emit(it) }
    }
}

/** Replays whatever is sent to [sightings] while collected; [collectors] counts the active scans. */
class FakeBluetoothRepository(var status: BluetoothStatus = BluetoothStatus.READY) : BluetoothRepository {
    val sightings = MutableSharedFlow<BluetoothSighting>(extraBufferCapacity = 64)
    val collectors: StateFlow<Int> get() = sightings.subscriptionCount

    override fun status(): BluetoothStatus = status

    override fun sightings(): Flow<BluetoothSighting> = sightings
}

/** Answers each ranging request with the next queued measurement, then keeps repeating the last one. */
class FakeWifiRangingRepository(
    var available: Boolean = true,
    var permission: Boolean = true,
    private val measurements: List<RangeMeasurement?> = emptyList(),
) : WifiRangingRepository {
    val ranged = mutableListOf<String>()

    override fun isRangingAvailable(): Boolean = available

    override fun hasRangingPermission(): Boolean = permission

    override suspend fun range(bssid: String): RangeMeasurement? {
        ranged += bssid
        return measurements.getOrElse(ranged.size - 1) { measurements.lastOrNull() }
    }
}

class FakeSiteSurveyRepository(initial: SiteSurvey = SiteSurvey()) : SiteSurveyRepository {
    override val survey = MutableStateFlow(initial)

    override fun update(transform: (SiteSurvey) -> SiteSurvey) = survey.update(transform)
}
