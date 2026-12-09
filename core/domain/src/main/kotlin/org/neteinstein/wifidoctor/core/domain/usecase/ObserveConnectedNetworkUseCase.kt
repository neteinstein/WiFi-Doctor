package org.neteinstein.wifidoctor.core.domain.usecase

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import org.neteinstein.wifidoctor.core.domain.repository.ConnectionRepository
import org.neteinstein.wifidoctor.core.model.ConnectedNetwork

class ObserveConnectedNetworkUseCase(private val repository: ConnectionRepository) {
    operator fun invoke(): Flow<ConnectedNetwork?> = repository.connectedNetwork.distinctUntilChanged()
}
