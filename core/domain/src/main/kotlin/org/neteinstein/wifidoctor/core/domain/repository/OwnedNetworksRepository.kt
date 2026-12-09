package org.neteinstein.wifidoctor.core.domain.repository

import kotlinx.coroutines.flow.Flow
import org.neteinstein.wifidoctor.core.model.NetworkKey
import org.neteinstein.wifidoctor.core.model.OwnedNetworks

/** The networks the user said they control, persisted across launches. */
interface OwnedNetworksRepository {
    val ownedNetworks: Flow<OwnedNetworks>

    suspend fun setOwned(key: NetworkKey, owned: Boolean)
}
