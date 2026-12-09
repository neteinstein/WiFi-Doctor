package com.neteinstein.wifidoctor.core.domain.repository

import com.neteinstein.wifidoctor.core.model.BluetoothSighting
import com.neteinstein.wifidoctor.core.model.BluetoothStatus
import kotlinx.coroutines.flow.Flow

/** Listens to Bluetooth Low Energy advertisements around the phone. */
interface BluetoothRepository {
    fun status(): BluetoothStatus

    /** Every advertisement heard while collected; scanning stops when collection stops. Empty unless [status] is ready. */
    fun sightings(): Flow<BluetoothSighting>
}
