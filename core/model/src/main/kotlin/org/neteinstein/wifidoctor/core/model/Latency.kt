package org.neteinstein.wifidoctor.core.model

import kotlin.math.abs
import kotlin.math.roundToInt

/** Where a latency probe goes. */
enum class LatencyTarget {
    /** The Wi-Fi router (default gateway): the wireless link on its own. */
    ROUTER,

    /** A public server: the whole path to the internet. */
    INTERNET,
}

/** How a connection feels for calls, games and browsing, from best to worst. */
enum class LatencyQuality {
    EXCELLENT,
    GOOD,
    FAIR,
    POOR,

    /** Nothing answered. Some routers ignore ping on purpose. */
    NO_REPLY,
}

/**
 * The most recent round-trip times to [host], oldest first. A `null` sample is a probe that got no reply
 * in time.
 */
data class LatencyReport(val target: LatencyTarget, val host: String, val samples: List<Float?> = emptyList()) {
    private val replies: List<Float> get() = samples.filterNotNull()

    val averageMillis: Float? get() = replies.takeIf { it.isNotEmpty() }?.average()?.toFloat()

    val minMillis: Float? get() = replies.minOrNull()

    val maxMillis: Float? get() = replies.maxOrNull()

    /** Mean change between consecutive replies (as in RFC 3550): the wobble that makes calls stutter. */
    val jitterMillis: Float? get() = replies.zipWithNext { previous, next ->
        abs(next - previous)
    }.takeIf { it.isNotEmpty() }?.average()?.toFloat()

    val lossPercent: Int get() = if (samples.isEmpty()) {
        0
    } else {
        (
            samples.count {
                it == null
            } * PERCENT / samples.size.toFloat()
            ).roundToInt()
    }

    /** `null` until the first probe completes. */
    val quality: LatencyQuality?
        get() {
            val average = averageMillis
            return when {
                samples.isEmpty() -> null
                average == null -> LatencyQuality.NO_REPLY
                else -> maxOf(gradeLatency(average), gradeJitter(jitterMillis), gradeLoss(lossPercent))
            }
        }

    private fun gradeLatency(averageMillis: Float): LatencyQuality {
        // The router is one wireless hop away, so it is held to a much stricter standard.
        val limits = if (target == LatencyTarget.ROUTER) ROUTER_LATENCY_LIMITS else INTERNET_LATENCY_LIMITS
        return grade(averageMillis, limits)
    }

    private fun gradeJitter(jitterMillis: Float?): LatencyQuality =
        jitterMillis?.let { grade(it, JITTER_LIMITS) } ?: LatencyQuality.EXCELLENT

    private fun gradeLoss(lossPercent: Int): LatencyQuality = grade(lossPercent.toFloat(), LOSS_LIMITS)

    /** [limits] are the upper bounds of excellent, good and fair; anything above is poor. */
    private fun grade(value: Float, limits: List<Float>): LatencyQuality =
        limits.indexOfFirst { value <= it }.let { index -> if (index == -1) LatencyQuality.POOR else LatencyQuality.entries[index] }

    private companion object {
        const val PERCENT = 100
        val ROUTER_LATENCY_LIMITS = listOf(10f, 30f, 80f)
        val INTERNET_LATENCY_LIMITS = listOf(30f, 60f, 120f)
        val JITTER_LIMITS = listOf(5f, 15f, 40f)
        val LOSS_LIMITS = listOf(0f, 2f, 5f)
    }
}

/**
 * Live latency of the Wi-Fi connection. [router] is `null` when the router's address is unknown.
 *
 * @property isRouterBlocked Android blocks this app from devices on the local network, the router
 *   included, until the user allows it (Android 17+); the router is not pinged meanwhile.
 */
data class LatencySnapshot(val router: LatencyReport?, val internet: LatencyReport, val isRouterBlocked: Boolean = false) {
    val reports: List<LatencyReport> get() = listOfNotNull(router, internet)

    companion object {
        /** Before the first probe: both targets known, no samples yet. */
        fun empty(routerHost: String?, internetHost: String, isRouterBlocked: Boolean = false): LatencySnapshot = LatencySnapshot(
            router = routerHost?.let { LatencyReport(LatencyTarget.ROUTER, it) },
            internet = LatencyReport(LatencyTarget.INTERNET, internetHost),
            isRouterBlocked = isRouterBlocked && routerHost != null,
        )
    }
}
