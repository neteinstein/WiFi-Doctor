package org.neteinstein.wifidoctor.core.data.router.http

import kotlin.test.assertNull
import kotlinx.coroutines.test.runTest
import org.junit.Test

class RouterSocketTest {
    @Test
    fun `a plain socket has no certificate and connections default to plain TCP`() = runTest {
        val socket = object : RouterSocket {
            override suspend fun write(bytes: ByteArray) = true

            override suspend fun read(buffer: ByteArray): Int = -1

            override fun close() = Unit
        }
        val factory = FakeRouterSocketFactory()

        assertNull(socket.certificateSha256)
        (factory as RouterSocketFactory).connect("192.168.1.1", 80)
        assertNull(factory.connects.single().tls)
    }
}
