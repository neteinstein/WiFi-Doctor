package org.neteinstein.wifidoctor.core.data.router

import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.neteinstein.wifidoctor.core.data.router.http.RouterConnection
import org.neteinstein.wifidoctor.core.data.router.http.RouterSocketFactory
import org.neteinstein.wifidoctor.core.data.router.http.RouterTls
import org.neteinstein.wifidoctor.core.model.InternetProvider
import org.neteinstein.wifidoctor.core.model.LocalSubnet
import org.neteinstein.wifidoctor.core.model.RouterCredentials
import org.neteinstein.wifidoctor.core.model.RouterError
import org.neteinstein.wifidoctor.core.model.RouterFamily
import org.neteinstein.wifidoctor.core.model.RouterInfo
import org.neteinstein.wifidoctor.core.model.RouterModel
import org.neteinstein.wifidoctor.core.model.RouterResult
import org.neteinstein.wifidoctor.core.model.RouterSession
import org.neteinstein.wifidoctor.core.model.RouterSnapshot
import org.neteinstein.wifidoctor.core.testing.FakeNetworkDevicesRepository

class DefaultRouterRepositoryTest {
    private val model = RouterModel("test", InternetProvider.VODAFONE, "Test router", "T1", RouterFamily.HUAWEI_ONT)
    private val credentials = RouterCredentials("vodafone", "secret")
    private val data = RouterRead.Data(RouterSnapshot(info = RouterInfo(model = "T1")))

    /** A router client that answers [logins] and [reads] in turn (the last one repeats). */
    private class FakeClient(
        var logins: List<RouterResult<Unit>> = listOf(RouterResult.Success(Unit)),
        var reads: List<RouterRead> = emptyList(),
        override val certificateSha256: String? = null,
        override val isCleartextLogin: Boolean = false,
    ) : RouterProtocolClient {
        val credentialsSent = mutableListOf<RouterCredentials>()
        var readCount = 0
        var logouts = 0
        var closes = 0

        override suspend fun login(credentials: RouterCredentials): RouterResult<Unit> {
            credentialsSent += credentials
            return logins[(credentialsSent.size - 1).coerceAtMost(logins.lastIndex)]
        }

        override suspend fun read(): RouterRead {
            val index = readCount.coerceAtMost(reads.lastIndex)
            readCount++
            return reads[index]
        }

        override suspend fun logout() {
            logouts++
        }

        override fun close() {
            closes++
        }
    }

    private class Wifi(var connectionId: Long? = 7L) : RouterSocketFactory {
        override suspend fun connect(address: String, port: Int, tls: RouterTls?): RouterConnection = RouterConnection.Unreachable

        override suspend fun wifiConnectionId(): Long? = connectionId
    }

    private class Harness(scope: TestScope, val clients: MutableList<FakeClient?> = mutableListOf(FakeClient())) {
        val network = FakeNetworkDevicesRepository()
        val wifi = Wifi()
        val created = mutableListOf<Triple<RouterModel, String, String?>>()
        var now = 1_000L
        val repository = DefaultRouterRepository(
            sockets = wifi,
            clients = { model, address, pin ->
                created += Triple(model, address, pin)
                clients.removeFirstOrNull()
            },
            network = network,
            timeProvider = { now },
            ioDispatcher = StandardTestDispatcher(scope.testScheduler),
        )
    }

    @Test
    fun `connects to an address on the Wi-Fi network and publishes the session`() = runTest {
        val client = FakeClient(certificateSha256 = "ab".repeat(32), isCleartextLogin = true)
        val harness = Harness(this, mutableListOf(client))

        val result = harness.repository.connect(model, "192.168.1.1", credentials, "ab".repeat(32))

        val session = RouterSession(model, "192.168.1.1", "ab".repeat(32), isCleartextLogin = true)
        assertEquals(RouterResult.Success(session), result)
        assertEquals(session, harness.repository.session.value)
        assertEquals(listOf(Triple<RouterModel, String, String?>(model, "192.168.1.1", "ab".repeat(32))), harness.created)
        assertEquals(listOf(credentials), client.credentialsSent)
    }

    @Test
    fun `refuses before creating a client when not on Wi-Fi or outside its subnet`() = runTest {
        val harness = Harness(this)

        val outside = RouterResult.Failure(RouterError.ADDRESS_OUTSIDE_NETWORK)
        assertEquals(outside, harness.repository.connect(model, "10.0.0.1", credentials))
        assertEquals(outside, harness.repository.connect(model, "router.lan", credentials))
        // The phone itself is not a router.
        assertEquals(outside, harness.repository.connect(model, "192.168.1.23", credentials))
        harness.network.subnet = null
        assertEquals(RouterResult.Failure(RouterError.NOT_ON_WIFI), harness.repository.connect(model, "192.168.1.1", credentials))
        harness.network.subnet = LocalSubnet(ownAddress = "192.168.1.23", prefixLength = 24, gatewayAddress = "192.168.1.1")
        harness.wifi.connectionId = null
        assertEquals(RouterResult.Failure(RouterError.NOT_ON_WIFI), harness.repository.connect(model, "192.168.1.1", credentials))

        assertTrue(harness.created.isEmpty())
        assertNull(harness.repository.session.value)
    }

    @Test
    fun `a family without a client is an unsupported model`() = runTest {
        val harness = Harness(this, mutableListOf(null))

        assertEquals(RouterResult.Failure(RouterError.UNSUPPORTED_MODEL), harness.repository.connect(model, "192.168.1.1", credentials))
    }

    @Test
    fun `a failed login closes the client and keeps no session`() = runTest {
        val client = FakeClient(logins = listOf(RouterResult.Failure(RouterError.WRONG_CREDENTIALS)))
        val harness = Harness(this, mutableListOf(client))

        assertEquals(RouterResult.Failure(RouterError.WRONG_CREDENTIALS), harness.repository.connect(model, "192.168.1.1", credentials))

        assertEquals(1, client.closes)
        assertNull(harness.repository.session.value)
        assertEquals(RouterResult.Failure(RouterError.UNREACHABLE), harness.repository.snapshot())
    }

    @Test
    fun `a snapshot is stamped with the time it was read`() = runTest {
        val harness = Harness(this, mutableListOf(FakeClient(reads = listOf(data))))
        harness.repository.connect(model, "192.168.1.1", credentials)
        harness.now = 42_000L

        assertEquals(RouterResult.Success(data.snapshot.copy(fetchedAtMillis = 42_000L)), harness.repository.snapshot())
    }

    @Test
    fun `another Wi-Fi connection ends the session without sending anything`() = runTest {
        val client = FakeClient(reads = listOf(data))
        val harness = Harness(this, mutableListOf(client))
        harness.repository.connect(model, "192.168.1.1", credentials)
        harness.wifi.connectionId = 8L

        assertEquals(RouterResult.Failure(RouterError.NETWORK_CHANGED), harness.repository.snapshot())

        assertEquals(0, client.readCount)
        assertEquals(0, client.logouts)
        assertEquals(1, client.closes)
        assertNull(harness.repository.session.value)
    }

    @Test
    fun `an expired session is logged in again once`() = runTest {
        val client = FakeClient(reads = listOf(RouterRead.SessionExpired, data))
        val harness = Harness(this, mutableListOf(client))
        harness.repository.connect(model, "192.168.1.1", credentials)

        assertEquals(RouterResult.Success(data.snapshot.copy(fetchedAtMillis = 1_000L)), harness.repository.snapshot())

        assertEquals(listOf(credentials, credentials), client.credentialsSent)
        assertTrue(harness.repository.session.value != null)
    }

    @Test
    fun `a session dropped again straight after the new login is unsupported firmware`() = runTest {
        val client = FakeClient(reads = listOf(RouterRead.SessionExpired))
        val harness = Harness(this, mutableListOf(client))
        harness.repository.connect(model, "192.168.1.1", credentials)

        assertEquals(RouterResult.Failure(RouterError.UNSUPPORTED_FIRMWARE), harness.repository.snapshot())

        assertEquals(2, client.credentialsSent.size)
        assertNull(harness.repository.session.value)
    }

    @Test
    fun `a new login that is rejected ends the session and is not retried`() = runTest {
        val client = FakeClient(
            logins = listOf(RouterResult.Success(Unit), RouterResult.Failure(RouterError.WRONG_CREDENTIALS)),
            reads = listOf(RouterRead.SessionExpired),
        )
        val harness = Harness(this, mutableListOf(client))
        harness.repository.connect(model, "192.168.1.1", credentials)

        assertEquals(RouterResult.Failure(RouterError.WRONG_CREDENTIALS), harness.repository.snapshot())
        assertEquals(RouterResult.Failure(RouterError.UNREACHABLE), harness.repository.snapshot())

        assertEquals(2, client.credentialsSent.size)
        assertEquals(0, client.logouts)
        assertNull(harness.repository.session.value)
    }

    @Test
    fun `read errors that make the session useless end it, others keep it`() = runTest {
        listOf(RouterError.WRONG_CREDENTIALS, RouterError.LOCKED_OUT, RouterError.CERTIFICATE_CHANGED, RouterError.UNSUPPORTED_FIRMWARE)
            .forEach { error ->
                val harness = Harness(this, mutableListOf(FakeClient(reads = listOf(RouterRead.Failed(error)))))
                harness.repository.connect(model, "192.168.1.1", credentials)

                assertEquals(RouterResult.Failure(error), harness.repository.snapshot())
                assertNull(harness.repository.session.value, "$error")
            }

        val harness = Harness(this, mutableListOf(FakeClient(reads = listOf(RouterRead.Failed(RouterError.UNREACHABLE), data))))
        harness.repository.connect(model, "192.168.1.1", credentials)
        assertEquals(RouterResult.Failure(RouterError.UNREACHABLE), harness.repository.snapshot())
        assertTrue(harness.repository.session.value != null)
        assertTrue(harness.repository.snapshot() is RouterResult.Success)
    }

    @Test
    fun `disconnect logs out and closes, once`() = runTest {
        val client = FakeClient()
        val harness = Harness(this, mutableListOf(client))
        harness.repository.connect(model, "192.168.1.1", credentials)

        harness.repository.disconnect()
        harness.repository.disconnect()

        assertEquals(1, client.logouts)
        assertEquals(1, client.closes)
        assertNull(harness.repository.session.value)
    }

    @Test
    fun `connecting again ends the previous session first`() = runTest {
        val first = FakeClient()
        val second = FakeClient()
        val harness = Harness(this, mutableListOf(first, second))
        harness.repository.connect(model, "192.168.1.1", credentials)

        val result = harness.repository.connect(model, "192.168.1.254", credentials)

        assertEquals(RouterResult.Success(RouterSession(model, "192.168.1.254")), result)
        assertEquals(1, first.logouts)
        assertEquals(1, first.closes)
        assertEquals(0, second.closes)
    }
}
