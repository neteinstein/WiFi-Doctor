package com.neteinstein.wifidoctor.core.data.repository

import com.neteinstein.wifidoctor.core.data.mapper.ConnectionInfoMapper
import com.neteinstein.wifidoctor.core.data.source.ConnectionDataSource
import com.neteinstein.wifidoctor.core.domain.repository.ConnectionRepository
import com.neteinstein.wifidoctor.core.model.ConnectedNetwork
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

internal class DefaultConnectionRepository(
    dataSource: ConnectionDataSource,
    mapper: ConnectionInfoMapper,
    applicationScope: CoroutineScope,
) : ConnectionRepository {
    override val connectedNetwork: StateFlow<ConnectedNetwork?> = dataSource.connectionInfo
        .map { raw -> raw?.let(mapper::map) }
        .stateIn(applicationScope, SharingStarted.WhileSubscribed(DefaultWifiScanRepository.STOP_TIMEOUT_MILLIS), null)
}
