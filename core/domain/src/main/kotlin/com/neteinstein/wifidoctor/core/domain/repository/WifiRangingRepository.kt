package com.neteinstein.wifidoctor.core.domain.repository

import com.neteinstein.wifidoctor.core.model.RangeMeasurement

/** Measures distances to access points with Wi-Fi RTT (IEEE 802.11mc / 802.11az). */
interface WifiRangingRepository {
    /** Whether this phone can measure distances right now (it has the hardware, and Wi-Fi is on). */
    fun isRangingAvailable(): Boolean

    /** Whether Android allows this app to measure distances (the "Nearby devices" permission). */
    fun hasRangingPermission(): Boolean

    /** Measures the distance to the access point [bssid] once; `null` when it did not answer. */
    suspend fun range(bssid: String): RangeMeasurement?
}
