package com.neteinstein.wifidoctor.core.domain.usecase

import com.neteinstein.wifidoctor.core.domain.repository.ConnectionRepository
import com.neteinstein.wifidoctor.core.domain.repository.WifiScanRepository
import com.neteinstein.wifidoctor.core.domain.time.TimeProvider
import com.neteinstein.wifidoctor.core.model.ConnectedNetwork
import com.neteinstein.wifidoctor.core.model.SignalReading
import com.neteinstein.wifidoctor.core.model.SignalTrack
import com.neteinstein.wifidoctor.core.model.WifiNetwork
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.runningFold

/**
 * Follows one access point's signal so the user can walk towards it.
 *
 * While the phone is connected to that access point, it reads the connection's signal every
 * [LIVE_INTERVAL_MILLIS]. Otherwise each new scan result adds a reading; [ObserveTrackerScansUseCase]
 * keeps those coming as often as Android allows.
 */
class TrackSignalUseCase(
    private val scanRepository: WifiScanRepository,
    private val connectionRepository: ConnectionRepository,
    private val timeProvider: TimeProvider,
) {
    operator fun invoke(bssid: String): Flow<SignalTrack> {
        val observations = combine(scanRepository.scanState, connectionRepository.connectedNetwork) { scan, connected ->
            Observation(
                network = scan.networks.firstOrNull { it.bssid.equals(bssid, ignoreCase = true) },
                connected = connected?.takeIf { it.bssid.equals(bssid, ignoreCase = true) },
            )
        }
        val ticks = flow {
            var tick = 0L
            while (true) {
                emit(tick++)
                delay(LIVE_INTERVAL_MILLIS)
            }
        }
        return combine(observations, ticks, ::Pair)
            .runningFold(Accumulator(SignalTrack(bssid))) { accumulator, (observation, tick) -> accumulator.next(observation, tick) }
            .map { it.track }
            .distinctUntilChanged()
    }

    private fun Accumulator.next(observation: Observation, tick: Long): Accumulator {
        val network = observation.network
        val connected = observation.connected
        val reading = when {
            // The connection's signal is fresher than any scan: sample it once per tick.
            connected != null -> SignalReading(timeProvider.currentTimeMillis(), connected.rssiDbm).takeIf { tick != lastTick }

            // Cached scan results repeat; only a newer sighting is a new reading.
            network != null -> SignalReading(network.lastSeenMillis, network.rssiDbm).takeIf {
                network.lastSeenMillis != lastScanSeenMillis
            }

            else -> null
        }
        return Accumulator(
            track = track.copy(
                network = network ?: track.network,
                connected = connected,
                readings = reading?.let { (track.readings + it).takeLast(SignalTrack.MAX_READINGS) } ?: track.readings,
                peakDbm = reading?.let { maxOf(it.rssiDbm, track.peakDbm ?: it.rssiDbm) } ?: track.peakDbm,
                isInRange = network != null || connected != null,
            ),
            lastTick = tick,
            lastScanSeenMillis = network?.lastSeenMillis ?: lastScanSeenMillis,
        )
    }

    private data class Observation(val network: WifiNetwork?, val connected: ConnectedNetwork?)

    private data class Accumulator(val track: SignalTrack, val lastTick: Long = -1, val lastScanSeenMillis: Long? = null)

    companion object {
        const val LIVE_INTERVAL_MILLIS = 1_000L
    }
}
