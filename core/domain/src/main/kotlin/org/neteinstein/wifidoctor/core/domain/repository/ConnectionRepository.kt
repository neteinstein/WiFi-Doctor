package org.neteinstein.wifidoctor.core.domain.repository

import kotlinx.coroutines.flow.Flow
import org.neteinstein.wifidoctor.core.model.ConnectedNetwork

/** Information about the Wi-Fi network the device is currently connected to. */
interface ConnectionRepository {
    /** Emits `null` while the device is not connected to Wi-Fi. */
    val connectedNetwork: Flow<ConnectedNetwork?>
}
