package com.neteinstein.wifidoctor.core.data.source

import com.neteinstein.wifidoctor.core.model.WifiBand
import kotlinx.coroutines.flow.Flow

interface WifiScanDataSource {
    /** Emits the cached results immediately on collection, then every time the OS publishes new ones. */
    val scanResults: Flow<List<RawScanResult>>

    /** Emits whether the Wi-Fi radio is on, starting with the current value. */
    val wifiEnabled: Flow<Boolean>

    fun hasScanPermission(): Boolean

    /** Whether system Location is on; Wi-Fi scan results are withheld while it is off. */
    fun isLocationEnabled(): Boolean

    fun supportedBands(): Set<WifiBand>

    fun canScan(): Boolean

    /** @return `false` when the request was rejected, typically because of scan throttling. */
    fun startScan(): Boolean

    fun isScanThrottleEnabled(): Boolean
}

interface ConnectionDataSource {
    /** Emits `null` while the device is not associated with a Wi-Fi access point. */
    val connectionInfo: Flow<RawConnectionInfo?>
}
