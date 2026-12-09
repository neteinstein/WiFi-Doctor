package com.neteinstein.wifidoctor.core.domain.usecase

import com.neteinstein.wifidoctor.core.domain.repository.LatencyRepository
import com.neteinstein.wifidoctor.core.model.LatencyReport
import com.neteinstein.wifidoctor.core.model.LatencySnapshot
import com.neteinstein.wifidoctor.core.model.LatencyTarget
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/**
 * Live latency: pings the router ([gatewayAddress]) and a public server side by side, once per
 * [INTERVAL_MILLIS], for as long as the flow is collected. Each emission holds the last [WINDOW] probes
 * of each, so averages, jitter and loss describe the last half minute.
 */
class ObserveLatencyUseCase(private val repository: LatencyRepository) {
    operator fun invoke(gatewayAddress: String?): Flow<LatencySnapshot> = flow {
        var router = gatewayAddress?.let { LatencyReport(LatencyTarget.ROUTER, it) }
        var internet = LatencyReport(LatencyTarget.INTERNET, INTERNET_HOST)
        emit(LatencySnapshot(router, internet))
        while (true) {
            val (routerRtt, internetRtt) = coroutineScope {
                val routerProbe = gatewayAddress?.let { async { repository.ping(it, TIMEOUT_MILLIS) } }
                val internetProbe = async { repository.ping(INTERNET_HOST, TIMEOUT_MILLIS) }
                routerProbe?.await() to internetProbe.await()
            }
            router = router?.let { it.copy(samples = (it.samples + routerRtt).takeLast(WINDOW)) }
            internet = internet.copy(samples = (internet.samples + internetRtt).takeLast(WINDOW))
            emit(LatencySnapshot(router, internet))
            delay(INTERVAL_MILLIS)
        }
    }

    companion object {
        /** Cloudflare's public DNS resolver: anycast, so it is nearby almost everywhere, and it answers ping. */
        const val INTERNET_HOST = "1.1.1.1"
        const val WINDOW = 30
        const val INTERVAL_MILLIS = 1_000L
        const val TIMEOUT_MILLIS = 1_000
    }
}
