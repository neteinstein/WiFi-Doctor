package org.neteinstein.wifidoctor.core.domain.usecase

import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.runningFold
import org.neteinstein.wifidoctor.core.domain.repository.BluetoothRepository
import org.neteinstein.wifidoctor.core.domain.time.TimeProvider
import org.neteinstein.wifidoctor.core.model.BluetoothSighting
import org.neteinstein.wifidoctor.core.model.BluetoothStatus
import org.neteinstein.wifidoctor.core.model.BluetoothTrack
import org.neteinstein.wifidoctor.core.model.NearbyBluetoothDevice
import org.neteinstein.wifidoctor.core.model.SignalReading
import org.neteinstein.wifidoctor.core.model.plusReading

class GetBluetoothStatusUseCase(private val repository: BluetoothRepository) {
    operator fun invoke(): BluetoothStatus = repository.status()
}

/**
 * The Bluetooth devices heard recently, strongest first, refreshed once a second while collected.
 * A device drops off once it has been silent for [FORGET_AFTER_MILLIS].
 */
class ObserveBluetoothDevicesUseCase(private val repository: BluetoothRepository, private val timeProvider: TimeProvider) {
    operator fun invoke(): Flow<List<NearbyBluetoothDevice>> = merge(repository.sightings().map(Event::Seen), ticks().map { Event.Tick })
        .runningFold(Accumulator()) { accumulator, event ->
            when (event) {
                is Event.Seen -> {
                    val address = event.sighting.address
                    Accumulator(accumulator.devices + (address to accumulator.devices[address].update(event.sighting)))
                }

                Event.Tick -> {
                    val now = timeProvider.currentTimeMillis()
                    Accumulator(accumulator.devices.filterValues { now - it.lastSeenMillis <= FORGET_AFTER_MILLIS }, publish = true)
                }
            }
        }
        .filter { it.publish }
        .map { accumulator -> accumulator.devices.values.sortedByDescending { it.rssiDbm } }
        .distinctUntilChanged()

    private fun NearbyBluetoothDevice?.update(sighting: BluetoothSighting) = NearbyBluetoothDevice(
        address = sighting.address,
        // Devices often send their name in only some of their advertisements: keep the last one heard.
        name = sighting.name ?: this?.name,
        manufacturer = sighting.manufacturer ?: this?.manufacturer,
        rssiDbm = sighting.rssiDbm,
        lastSeenMillis = sighting.timeMillis,
    )

    private data class Accumulator(val devices: Map<String, NearbyBluetoothDevice> = emptyMap(), val publish: Boolean = false)

    companion object {
        const val FORGET_AFTER_MILLIS = 30_000L
    }
}

/**
 * Follows one Bluetooth device's signal so the user can walk towards it. Advertisements arrive many
 * times a second and jump by several dB, so each second's worth is averaged into one reading.
 */
class TrackBluetoothDeviceUseCase(private val repository: BluetoothRepository, private val timeProvider: TimeProvider) {
    operator fun invoke(address: String): Flow<BluetoothTrack> = merge(
        repository.sightings().filter { it.address.equals(address, ignoreCase = true) }.map(Event::Seen),
        ticks().map { Event.Tick },
    )
        .runningFold(Accumulator(BluetoothTrack(address))) { accumulator, event ->
            when (event) {
                is Event.Seen -> accumulator.copy(
                    publish = false,
                    pending = accumulator.pending + event.sighting.rssiDbm,
                    track = accumulator.track.copy(
                        device = NearbyBluetoothDevice(
                            address = event.sighting.address,
                            name = event.sighting.name ?: accumulator.track.device?.name,
                            manufacturer = event.sighting.manufacturer ?: accumulator.track.device?.manufacturer,
                            rssiDbm = event.sighting.rssiDbm,
                            lastSeenMillis = event.sighting.timeMillis,
                        ),
                    ),
                )

                Event.Tick -> accumulator.flush(timeProvider.currentTimeMillis())
            }
        }
        .filter { it.publish }
        .map { it.track }
        .distinctUntilChanged()

    private fun Accumulator.flush(now: Long): Accumulator {
        val reading = pending.takeIf { it.isNotEmpty() }?.let { SignalReading(now, it.average().roundToInt()) }
        val lastSeen = track.device?.lastSeenMillis
        return Accumulator(
            track = track.copy(
                readings = track.readings.plusReading(reading),
                peakDbm = reading?.let { maxOf(it.rssiDbm, track.peakDbm ?: it.rssiDbm) } ?: track.peakDbm,
                isInRange = lastSeen == null || now - lastSeen <= OUT_OF_RANGE_AFTER_MILLIS,
            ),
            publish = true,
        )
    }

    private data class Accumulator(val track: BluetoothTrack, val pending: List<Int> = emptyList(), val publish: Boolean = false)

    companion object {
        const val OUT_OF_RANGE_AFTER_MILLIS = 10_000L
    }
}

private sealed interface Event {
    data class Seen(val sighting: BluetoothSighting) : Event

    data object Tick : Event
}

private fun ticks(intervalMillis: Long = 1_000L) = flow {
    while (true) {
        emit(Unit)
        delay(intervalMillis)
    }
}
