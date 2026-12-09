package org.neteinstein.wifidoctor.core.data.repository

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.neteinstein.wifidoctor.core.data.source.EchoOutcome
import org.neteinstein.wifidoctor.core.data.source.PingDataSource

class DefaultLatencyRepositoryTest {
    private class FakePingDataSource(var icmp: EchoOutcome, var tcp: EchoOutcome = EchoOutcome.Timeout) : PingDataSource {
        val icmpSequences = mutableListOf<Int>()
        val tcpPorts = mutableListOf<Int>()

        override fun icmpEcho(host: String, sequence: Int, timeoutMillis: Int): EchoOutcome {
            icmpSequences += sequence
            return icmp
        }

        override fun tcpConnect(host: String, port: Int, timeoutMillis: Int): EchoOutcome {
            tcpPorts += port
            return tcp
        }

        var localNetworkAccess = true

        override fun hasLocalNetworkAccess(): Boolean = localNetworkAccess
    }

    @Test
    fun `uses ICMP replies and counts silence as loss`() = runTest {
        val dataSource = FakePingDataSource(EchoOutcome.Reply(4.5f))
        val repository = DefaultLatencyRepository(dataSource, StandardTestDispatcher(testScheduler))

        assertEquals(4.5f, repository.ping("192.168.1.1", 1_000))
        dataSource.icmp = EchoOutcome.Timeout
        assertNull(repository.ping("192.168.1.1", 1_000))
        dataSource.icmp = EchoOutcome.Unreachable
        assertNull(repository.ping("192.168.1.1", 1_000))

        assertEquals(listOf(1, 2, 3), dataSource.icmpSequences)
        assertEquals(emptyList(), dataSource.tcpPorts)
    }

    @Test
    fun `falls back to timing a TCP handshake for good when ICMP is unavailable`() = runTest {
        val dataSource = FakePingDataSource(EchoOutcome.Unsupported, tcp = EchoOutcome.Reply(12f))
        val repository = DefaultLatencyRepository(dataSource, StandardTestDispatcher(testScheduler))

        assertEquals(12f, repository.ping("1.1.1.1", 1_000))
        dataSource.tcp = EchoOutcome.Timeout
        assertNull(repository.ping("1.1.1.1", 1_000))

        assertEquals(1, dataSource.icmpSequences.size)
        assertEquals(listOf(DefaultLatencyRepository.TCP_PORT, DefaultLatencyRepository.TCP_PORT), dataSource.tcpPorts)
    }

    @Test
    fun `reports whether the local network is reachable`() {
        val dataSource = FakePingDataSource(EchoOutcome.Timeout)
        val repository = DefaultLatencyRepository(dataSource, Dispatchers.Unconfined)

        assertTrue(repository.hasLocalNetworkAccess())
        dataSource.localNetworkAccess = false
        assertFalse(repository.hasLocalNetworkAccess())
    }
}
