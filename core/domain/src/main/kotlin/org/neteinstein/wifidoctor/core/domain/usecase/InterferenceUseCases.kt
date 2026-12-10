package org.neteinstein.wifidoctor.core.domain.usecase

import kotlin.math.roundToInt
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.transformWhile
import kotlinx.coroutines.withTimeoutOrNull
import org.neteinstein.wifidoctor.core.domain.repository.WifiScanRepository
import org.neteinstein.wifidoctor.core.model.ApplianceComparison
import org.neteinstein.wifidoctor.core.model.ApplianceImpact
import org.neteinstein.wifidoctor.core.model.InterferenceClue
import org.neteinstein.wifidoctor.core.model.InterferenceReport
import org.neteinstein.wifidoctor.core.model.InterferenceSource
import org.neteinstein.wifidoctor.core.model.InterferenceVerdict
import org.neteinstein.wifidoctor.core.model.LinkSample
import org.neteinstein.wifidoctor.core.model.LinkSampling
import org.neteinstein.wifidoctor.core.model.SignalMeter
import org.neteinstein.wifidoctor.core.model.WifiActivity

/**
 * Samples the connection once a second for [DEFAULT_SAMPLES] seconds while the phone lies still.
 * Asks for a scan first, so the access point's latest view of how busy its channel is comes in.
 */
class SampleLinkUseCase(private val observeSignalMeter: ObserveSignalMeterUseCase, private val scanRepository: WifiScanRepository) {
    operator fun invoke(sampleCount: Int = DEFAULT_SAMPLES): Flow<LinkSampling> = flow {
        emit(LinkSampling.Running(progress = 0f, samples = emptyList()))
        scanRepository.requestScan()
        // The connection is reported a moment after collection starts: only give up after a grace period.
        val connected = withTimeoutOrNull(CONNECTION_GRACE_MILLIS) { observeSignalMeter().filterNotNull().first() } != null
        if (!connected) {
            emit(LinkSampling.NotConnected)
            return@flow
        }
        emitAll(
            observeSignalMeter()
                .dropWhile { it == null }
                .transformWhile { meter ->
                    when {
                        meter == null -> {
                            emit(LinkSampling.NotConnected)
                            false
                        }

                        meter.samples.size >= sampleCount -> {
                            emit(LinkSampling.Done(meter.toLinkSample()))
                            false
                        }

                        else -> {
                            emit(LinkSampling.Running(meter.samples.size / sampleCount.toFloat(), meter.samples))
                            true
                        }
                    }
                },
        )
    }

    private fun SignalMeter.toLinkSample() = LinkSample(
        samples = samples,
        band = network?.band ?: connected.band,
        channelUtilization = network?.beacon?.channelUtilization,
        stationCount = network?.beacon?.stationCount,
        coChannelNetworks = assessment.sharingNetworks,
        expectedLinkSpeedMbps = assessment.expectedLinkSpeedMbps,
    )

    companion object {
        const val DEFAULT_SAMPLES = 20
        const val CONNECTION_GRACE_MILLIS = 3_000L
    }
}

/**
 * Looks for clues of non-Wi-Fi interference in a [LinkSample]. A phone cannot see that radio energy
 * itself, so the check reasons from its effects: a channel busier than the networks around explain, a
 * link much slower than its signal allows, and a signal that wobbles or dips while the phone is still.
 */
class AnalyzeInterferenceUseCase {
    operator fun invoke(sample: LinkSample): InterferenceReport {
        val clues = buildList {
            val utilization = sample.channelUtilization
            if (utilization != null &&
                utilization >= BUSY_UTILIZATION &&
                sample.coChannelNetworks <= FEW_NETWORKS &&
                (sample.stationCount ?: 0) <= FEW_CLIENTS
            ) {
                add(InterferenceClue.BusyChannel(utilization, sample.coChannelNetworks))
            }
            val linkSpeed = sample.medianLinkSpeedMbps
            val expected = sample.expectedLinkSpeedMbps
            val average = sample.averageDbm
            // A weak signal explains a slow link on its own; only a strong one is suspicious.
            if (linkSpeed != null && expected != null && expected > 0 && average != null &&
                average >= WifiActivity.BROWSING.minimumRssiDbm && linkSpeed < expected * SLOW_LINK_RATIO
            ) {
                add(InterferenceClue.SlowLink(linkSpeed, expected))
            }
            sample.stabilityDb?.takeIf { it >= UNSTABLE_DB }?.let { add(InterferenceClue.UnstableSignal(it)) }
            sample.drops.takeIf { it >= MIN_DROPS }?.let { add(InterferenceClue.SignalDrops(it)) }
        }
        val score = clues.sumOf { it.weight }
        val verdict = when {
            score >= LIKELY_SCORE -> InterferenceVerdict.LIKELY
            score > 0 -> InterferenceVerdict.POSSIBLE
            else -> InterferenceVerdict.NONE_DETECTED
        }
        return InterferenceReport(
            band = sample.band,
            verdict = verdict,
            clues = clues.sortedByDescending { it.weight },
            suspects = sample.band?.let(InterferenceSource::on).orEmpty(),
            sample = sample,
        )
    }

    private companion object {
        const val BUSY_UTILIZATION = 0.5f
        const val FEW_NETWORKS = 2
        const val FEW_CLIENTS = 5
        const val SLOW_LINK_RATIO = 0.5
        const val UNSTABLE_DB = 4f
        const val MIN_DROPS = 2
        const val LIKELY_SCORE = 3
    }
}

/** Compares the link with an appliance off and on: a big change points straight at that appliance. */
class CompareApplianceTestUseCase {
    operator fun invoke(baseline: LinkSample, withAppliance: LinkSample): ApplianceComparison {
        val before = baseline.medianLinkSpeedMbps
        val after = withAppliance.medianLinkSpeedMbps
        val linkChange = if (before != null && after != null &&
            before > 0
        ) {
            ((after - before) * PERCENT / before.toFloat()).roundToInt()
        } else {
            null
        }
        val stabilityChange = baseline.stabilityDb?.let { b -> withAppliance.stabilityDb?.let { it - b } }
        val utilizationChange = baseline.channelUtilization?.let { b ->
            withAppliance.channelUtilization?.let { ((it - b) * PERCENT).roundToInt() }
        }
        val extraDrops = withAppliance.drops - baseline.drops
        val impact = when {
            (linkChange ?: 0) <= -STRONG_SLOWDOWN || (utilizationChange ?: 0) >= STRONG_BUSY_POINTS || extraDrops >= STRONG_DROPS ->
                ApplianceImpact.STRONG

            (linkChange ?: 0) <= -SOME_SLOWDOWN ||
                (utilizationChange ?: 0) >= SOME_BUSY_POINTS ||
                (stabilityChange ?: 0f) >= SOME_WOBBLE_DB ||
                extraDrops >= SOME_DROPS -> ApplianceImpact.SOME

            else -> ApplianceImpact.NONE
        }
        return ApplianceComparison(
            baseline = baseline,
            withAppliance = withAppliance,
            impact = impact,
            linkSpeedChangePercent = linkChange,
            stabilityChangeDb = stabilityChange,
            utilizationChangePoints = utilizationChange,
        )
    }

    private companion object {
        const val PERCENT = 100
        const val STRONG_SLOWDOWN = 40
        const val SOME_SLOWDOWN = 20
        const val STRONG_BUSY_POINTS = 25
        const val SOME_BUSY_POINTS = 10
        const val SOME_WOBBLE_DB = 2f
        const val STRONG_DROPS = 3
        const val SOME_DROPS = 2
    }
}
