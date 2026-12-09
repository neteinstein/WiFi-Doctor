package com.neteinstein.wifidoctor.core.domain.usecase

import com.neteinstein.wifidoctor.core.domain.repository.ConnectionRepository
import com.neteinstein.wifidoctor.core.model.ConnectedNetwork
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged

class ObserveConnectedNetworkUseCase(private val repository: ConnectionRepository) {
    operator fun invoke(): Flow<ConnectedNetwork?> = repository.connectedNetwork.distinctUntilChanged()
}
