package org.neteinstein.wifidoctor.core.data.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.neteinstein.wifidoctor.core.data.mapper.BluetoothCompanies
import org.neteinstein.wifidoctor.core.data.source.BluetoothDataSource
import org.neteinstein.wifidoctor.core.data.source.WifiRangingDataSource
import org.neteinstein.wifidoctor.core.domain.repository.BluetoothRepository
import org.neteinstein.wifidoctor.core.domain.repository.WifiRangingRepository
import org.neteinstein.wifidoctor.core.domain.time.TimeProvider
import org.neteinstein.wifidoctor.core.model.BluetoothSighting
import org.neteinstein.wifidoctor.core.model.BluetoothStatus
import org.neteinstein.wifidoctor.core.model.RangeMeasurement

class DefaultBluetoothRepository(private val dataSource: BluetoothDataSource, private val timeProvider: TimeProvider) :
    BluetoothRepository {
    override fun status(): BluetoothStatus = dataSource.status()

    override fun sightings(): Flow<BluetoothSighting> = dataSource.advertisements().map { advertisement ->
        BluetoothSighting(
            address = advertisement.address.uppercase(),
            name = advertisement.name?.trim()?.takeIf { it.isNotEmpty() },
            rssiDbm = advertisement.rssiDbm,
            timeMillis = timeProvider.currentTimeMillis(),
            manufacturer = advertisement.companyIds.firstNotNullOfOrNull(BluetoothCompanies::name),
        )
    }
}

class DefaultWifiRangingRepository(private val dataSource: WifiRangingDataSource, private val timeProvider: TimeProvider) :
    WifiRangingRepository {
    override fun isRangingAvailable(): Boolean = dataSource.isAvailable()

    override fun hasRangingPermission(): Boolean = dataSource.hasPermission()

    override suspend fun range(bssid: String): RangeMeasurement? = dataSource.range(bssid)?.let {
        RangeMeasurement(
            distanceMeters = it.distanceMm.coerceAtLeast(0) / MM_PER_METER,
            errorMeters = it.distanceStdDevMm.coerceAtLeast(0) / MM_PER_METER,
            timeMillis = timeProvider.currentTimeMillis(),
        )
    }

    private companion object {
        const val MM_PER_METER = 1_000.0
    }
}
