package org.neteinstein.wifidoctor.core.domain.repository

import kotlinx.coroutines.flow.Flow
import org.neteinstein.wifidoctor.core.model.BluetoothSighting
import org.neteinstein.wifidoctor.core.model.BluetoothStatus

/** Listens to Bluetooth Low Energy advertisements around the phone. */
interface BluetoothRepository {
    fun status(): BluetoothStatus

    /** Every advertisement heard while collected; scanning stops when collection stops. Empty unless [status] is ready. */
    fun sightings(): Flow<BluetoothSighting>
}
