package com.neteinstein.wifidoctor.core.data.repository

import com.neteinstein.wifidoctor.core.data.source.EchoOutcome
import com.neteinstein.wifidoctor.core.data.source.PingDataSource
import com.neteinstein.wifidoctor.core.domain.repository.LatencyRepository
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/** ICMP ping where the device allows it, otherwise the time of a TCP handshake, which is just as telling. */
internal class DefaultLatencyRepository(private val dataSource: PingDataSource, private val ioDispatcher: CoroutineDispatcher) :
    LatencyRepository {
    private val sequence = AtomicInteger()

    @Volatile
    private var icmpSupported = true

    override suspend fun ping(host: String, timeoutMillis: Int): Float? = withContext(ioDispatcher) {
        if (icmpSupported) {
            when (val outcome = dataSource.icmpEcho(host, sequence.incrementAndGet() and SEQUENCE_MASK, timeoutMillis)) {
                is EchoOutcome.Reply -> return@withContext outcome.roundTripMillis
                EchoOutcome.Unsupported -> icmpSupported = false
                EchoOutcome.Timeout, EchoOutcome.Unreachable -> return@withContext null
            }
        }
        (dataSource.tcpConnect(host, TCP_PORT, timeoutMillis) as? EchoOutcome.Reply)?.roundTripMillis
    }

    override fun hasLocalNetworkAccess(): Boolean = dataSource.hasLocalNetworkAccess()

    internal companion object {
        /** Open on most routers (their admin page) and on public servers; a refusal is as good as a reply. */
        const val TCP_PORT = 80
        private const val SEQUENCE_MASK = 0xFFFF
    }
}
