package org.neteinstein.wifidoctor.core.domain.repository

import kotlinx.coroutines.flow.Flow
import org.neteinstein.wifidoctor.core.model.DiscoveryEvent
import org.neteinstein.wifidoctor.core.model.LocalSubnet

/** Finds the other devices on the phone's Wi-Fi network. */
interface NetworkDevicesRepository {
    /** The Wi-Fi network's IPv4 subnet, or `null` when not connected to Wi-Fi (or it has no IPv4 address). */
    suspend fun localSubnet(): LocalSubnet?

    /**
     * Whether this app may reach devices on the local network. Android 17+ blocks that until the
     * user allows it; earlier versions always do.
     */
    fun hasLocalNetworkAccess(): Boolean

    /**
     * Probes every address of [subnet] and listens for devices that announce themselves, reporting
     * each finding and the progress as it goes. Completes once every probe has had its answer.
     */
    fun discover(subnet: LocalSubnet): Flow<DiscoveryEvent>
}
