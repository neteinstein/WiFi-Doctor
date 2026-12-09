package com.neteinstein.wifidoctor.core.domain.usecase

import com.neteinstein.wifidoctor.core.domain.repository.NetworkDevicesRepository
import com.neteinstein.wifidoctor.core.domain.time.TimeProvider
import com.neteinstein.wifidoctor.core.model.DeviceObservation
import com.neteinstein.wifidoctor.core.model.DeviceScan
import com.neteinstein.wifidoctor.core.model.DeviceScanStatus
import com.neteinstein.wifidoctor.core.model.DiscoveryEvent
import com.neteinstein.wifidoctor.core.model.LocalSubnet
import com.neteinstein.wifidoctor.core.model.NetworkDevice
import com.neteinstein.wifidoctor.core.model.ipv4ToInt
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/**
 * Looks for the devices on the phone's Wi-Fi network once, emitting the list as it grows. The router
 * and this phone are always listed; everything else appears as it answers or announces itself.
 */
class ScanNetworkDevicesUseCase(private val repository: NetworkDevicesRepository, private val timeProvider: TimeProvider) {
    operator fun invoke(): Flow<DeviceScan> = flow {
        val subnet = repository.localSubnet()
        if (subnet == null) {
            emit(DeviceScan(DeviceScanStatus.NOT_ON_WIFI))
            return@flow
        }
        if (!repository.hasLocalNetworkAccess()) {
            emit(DeviceScan(DeviceScanStatus.NEEDS_LOCAL_NETWORK_ACCESS, subnet))
            return@flow
        }
        val observations = linkedMapOf<String, List<DeviceObservation>>()
        subnet.gatewayAddress?.let { observations[it] = emptyList() }
        observations[subnet.ownAddress] = emptyList()
        var scan = DeviceScan(
            status = DeviceScanStatus.SCANNING,
            subnet = subnet,
            devices = devices(observations, subnet),
            total = subnet.hostAddresses.size,
        )
        emit(scan)
        repository.discover(subnet).collect { event ->
            scan = when (event) {
                is DiscoveryEvent.Found -> {
                    val address = event.observation.address
                    observations[address] = observations[address].orEmpty() + event.observation
                    scan.copy(devices = devices(observations, subnet))
                }

                is DiscoveryEvent.Progress -> scan.copy(probed = event.probed, total = event.total)
            }
            emit(scan)
        }
        emit(scan.copy(status = DeviceScanStatus.DONE, probed = scan.total, finishedAtMillis = timeProvider.currentTimeMillis()))
    }

    /** The router first, then this phone, then everything else by address. */
    private fun devices(observations: Map<String, List<DeviceObservation>>, subnet: LocalSubnet): List<NetworkDevice> = observations
        .map { (address, found) ->
            DeviceClassifier.merge(
                address = address,
                observations = found,
                isRouter = address == subnet.gatewayAddress,
                isThisDevice = address == subnet.ownAddress,
            )
        }
        .sortedWith(
            compareByDescending<NetworkDevice> { it.isRouter }
                .thenByDescending { it.isThisDevice }
                .thenBy { ipv4ToInt(it.address)?.toUInt() ?: UInt.MAX_VALUE },
        )
}
