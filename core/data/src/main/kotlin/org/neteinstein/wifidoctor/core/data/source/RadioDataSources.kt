package org.neteinstein.wifidoctor.core.data.source

import kotlinx.coroutines.flow.Flow
import org.neteinstein.wifidoctor.core.model.BluetoothStatus

/** Framework independent snapshot of an [android.bluetooth.le.ScanResult]. */
data class RawBleAdvertisement(
    val address: String,
    /** The name in the advertisement itself; many devices only send it in some packets. */
    val name: String?,
    val rssiDbm: Int,
    /** Bluetooth SIG company identifiers found in its manufacturer-specific data. */
    val companyIds: List<Int> = emptyList(),
)

interface BluetoothDataSource {
    fun status(): BluetoothStatus

    /** Scans while collected; completes immediately when scanning is not possible. */
    fun advertisements(): Flow<RawBleAdvertisement>
}

/** A successful Wi-Fi RTT measurement, as the framework reports it. */
data class RawRange(val distanceMm: Int, val distanceStdDevMm: Int)

interface WifiRangingDataSource {
    fun isAvailable(): Boolean

    fun hasPermission(): Boolean

    /** Ranges the access point [bssid] from its latest scan result; `null` on any failure. */
    suspend fun range(bssid: String): RawRange?
}
