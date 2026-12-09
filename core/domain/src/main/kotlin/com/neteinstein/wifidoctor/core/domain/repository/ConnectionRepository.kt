package com.neteinstein.wifidoctor.core.domain.repository

import com.neteinstein.wifidoctor.core.model.ConnectedNetwork
import kotlinx.coroutines.flow.Flow

/** Information about the Wi-Fi network the device is currently connected to. */
interface ConnectionRepository {
    /** Emits `null` while the device is not connected to Wi-Fi. */
    val connectedNetwork: Flow<ConnectedNetwork?>
}
