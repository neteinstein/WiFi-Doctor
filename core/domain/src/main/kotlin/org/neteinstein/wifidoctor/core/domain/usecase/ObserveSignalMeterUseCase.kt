package org.neteinstein.wifidoctor.core.domain.usecase

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.runningFold
import org.neteinstein.wifidoctor.core.domain.repository.ConnectionRepository
import org.neteinstein.wifidoctor.core.domain.repository.WifiScanRepository
import org.neteinstein.wifidoctor.core.domain.time.TimeProvider
import org.neteinstein.wifidoctor.core.model.ConnectedNetwork
import org.neteinstein.wifidoctor.core.model.SignalMeter
import org.neteinstein.wifidoctor.core.model.SignalSample
import org.neteinstein.wifidoctor.core.model.WifiNetwork

/**
 * The connection's signal, sampled every [INTERVAL_MILLIS] with its estimated SNR and link speed, for
 * walking around the home with a live meter. Emits `null` while not connected to Wi-Fi; the history
 * starts again when the phone moves to another access point.
 */
class ObserveSignalMeterUseCase(
    private val scanRepository: WifiScanRepository,
    private val connectionRepository: ConnectionRepository,
    private val timeProvider: TimeProvider,
    private val assessSignal: AssessSignalUseCase,
) {
    operator fun invoke(): Flow<SignalMeter?> {
        val ticks = flow {
            var tick = 0L
            while (true) {
                emit(tick++)
                delay(INTERVAL_MILLIS)
            }
        }
        return combine(connectionRepository.connectedNetwork, scanRepository.scanState, ticks) { connected, scan, tick ->
            Observation(connected, scan.networks, tick)
        }
            .runningFold(Accumulator()) { accumulator, observation -> accumulator.next(observation) }
            // The fold's seed is not a reading: "not connected" before the connection was even looked at.
            .drop(1)
            .map { it.meter }
            .distinctUntilChanged()
    }

    private fun Accumulator.next(observation: Observation): Accumulator {
        val connected = observation.connected ?: return Accumulator(meter = null, lastTick = observation.tick)
        val network = observation.networks.firstOrNull { connected.bssid != null && it.bssid.equals(connected.bssid, ignoreCase = true) }
        val assessment = assessSignal(connected.rssiDbm, network, observation.networks, connected)
        val previous = meter?.takeIf { it.connected.bssid == connected.bssid }?.samples.orEmpty()
        val sample = SignalSample(
            timeMillis = timeProvider.currentTimeMillis(),
            rssiDbm = connected.rssiDbm,
            snrDb = assessment.snrDb,
            linkSpeedMbps = assessment.linkSpeedMbps,
            // One sample per tick, and one right away for a new connection.
        ).takeIf { observation.tick != lastTick || previous.isEmpty() }
        return Accumulator(
            meter = SignalMeter(
                connected = connected,
                network = network,
                assessment = assessment,
                samples = sample?.let { (previous + it).takeLast(SignalMeter.MAX_SAMPLES) } ?: previous,
            ),
            lastTick = observation.tick,
        )
    }

    private data class Observation(val connected: ConnectedNetwork?, val networks: List<WifiNetwork>, val tick: Long)

    private data class Accumulator(val meter: SignalMeter? = null, val lastTick: Long = -1)

    companion object {
        const val INTERVAL_MILLIS = 1_000L
    }
}
