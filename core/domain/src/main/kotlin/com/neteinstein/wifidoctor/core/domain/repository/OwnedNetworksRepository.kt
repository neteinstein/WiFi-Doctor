package com.neteinstein.wifidoctor.core.domain.repository

import com.neteinstein.wifidoctor.core.model.NetworkKey
import com.neteinstein.wifidoctor.core.model.OwnedNetworks
import kotlinx.coroutines.flow.Flow

/** The networks the user said they control, persisted across launches. */
interface OwnedNetworksRepository {
    val ownedNetworks: Flow<OwnedNetworks>

    suspend fun setOwned(key: NetworkKey, owned: Boolean)
}
