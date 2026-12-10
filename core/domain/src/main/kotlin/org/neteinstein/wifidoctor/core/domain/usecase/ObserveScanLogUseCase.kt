package org.neteinstein.wifidoctor.core.domain.usecase

import kotlin.math.abs
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.runningFold
import org.neteinstein.wifidoctor.core.domain.repository.WifiScanRepository
import org.neteinstein.wifidoctor.core.model.ScanLogEntry
import org.neteinstein.wifidoctor.core.model.SignalChange
import org.neteinstein.wifidoctor.core.model.WifiScanState

/**
 * Every scan that arrives while collected, newest first, each compared with the one before it: which
 * access points appeared, which went quiet and whose signal moved. Kept in memory while collected.
 */
class ObserveScanLogUseCase(private val repository: WifiScanRepository) {
    operator fun invoke(): Flow<List<ScanLogEntry>> = repository.scanState
        .filter { it.hasResults }
        .distinctUntilChangedBy { it.lastUpdatedMillis }
        .runningFold(emptyList()) { log, state -> (listOf(entry(state, log.firstOrNull())) + log).take(ScanLogEntry.MAX_ENTRIES) }

    private fun entry(state: WifiScanState, previous: ScanLogEntry?): ScanLogEntry {
        val networks = state.networks.sortedByDescending { it.rssiDbm }
        if (previous == null) return ScanLogEntry(timeMillis = state.lastUpdatedMillis ?: 0L, networks = networks)
        val before = previous.networks.associateBy { it.bssid }
        val now = networks.associateBy { it.bssid }
        return ScanLogEntry(
            timeMillis = state.lastUpdatedMillis ?: 0L,
            networks = networks,
            appeared = networks.filter { it.bssid !in before },
            disappeared = previous.networks.filter { it.bssid !in now },
            signalChanges = networks
                .mapNotNull { network -> before[network.bssid]?.let { SignalChange(network, it.rssiDbm) } }
                .filter { abs(it.deltaDb) >= ScanLogEntry.SIGNAL_CHANGE_DB }
                .sortedByDescending { abs(it.deltaDb) },
        )
    }
}
