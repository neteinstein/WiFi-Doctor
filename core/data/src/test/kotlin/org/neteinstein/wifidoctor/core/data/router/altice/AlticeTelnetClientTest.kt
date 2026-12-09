package org.neteinstein.wifidoctor.core.data.router.altice

import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.neteinstein.wifidoctor.core.data.router.RouterRead
import org.neteinstein.wifidoctor.core.data.router.ScriptedTelnetSocket
import org.neteinstein.wifidoctor.core.data.router.http.RouterConnection
import org.neteinstein.wifidoctor.core.data.router.http.RouterSocketFactory
import org.neteinstein.wifidoctor.core.data.router.http.RouterTls
import org.neteinstein.wifidoctor.core.model.RouterAccessType
import org.neteinstein.wifidoctor.core.model.RouterClient
import org.neteinstein.wifidoctor.core.model.RouterClientLink
import org.neteinstein.wifidoctor.core.model.RouterCredentials
import org.neteinstein.wifidoctor.core.model.RouterError
import org.neteinstein.wifidoctor.core.model.RouterLine
import org.neteinstein.wifidoctor.core.model.RouterResult
import org.neteinstein.wifidoctor.core.model.WifiBand

class AlticeTelnetClientTest {
    private val credentials = RouterCredentials("meo", "secret")

    /** A FiberGateway's command line: negotiates echo, asks for the login, then answers [outputs] (`null`: hang up). */
    private class FakeFiberGateway(
        var password: String = "secret",
        val outputs: MutableMap<String, String?> = mutableMapOf(
            STATIONS_24 to """
                | MAC Address       | Associated | RSSI |
                | aa:bb:cc:dd:ee:01 | Yes        | -45  |
                | aa:bb:cc:dd:ee:02 | Yes        | -80  |
            """.trimIndent(),
            STATIONS_5 to """
                | MAC Address       | Associated | RSSI |
                | aa:bb:cc:dd:ee:10 | Yes        | -50  |
                | aa:bb:cc:dd:ee:01 | Yes        | -60  |
            """.trimIndent(),
            LEASES to """
                | MAC Address       | IP Address   | Hostname |
                | aa:bb:cc:dd:ee:01 | 192.168.1.10 | pixel    |
                | aa:bb:cc:dd:ee:10 | 192.168.1.20 | tv       |
                | aa:bb:cc:dd:ee:99 | 192.168.1.99 | printer  |
            """.trimIndent(),
            OPTICAL to "Link status : Up\nReceived Optical Level : -21.3 dBm\nTransmited Optical Level : 2.1 dBm",
        ),
        var greeting: ByteArray = byteArrayOf(-1, -3, 1) + "\r\nFiberGateway\r\nLogin: ".toByteArray(),
        var silent: Boolean = false,
    ) {
        var refused = false
        val sockets = mutableListOf<ScriptedTelnetSocket>()
        val ports = mutableListOf<Int>()

        val factory = object : RouterSocketFactory {
            override suspend fun connect(address: String, port: Int, tls: RouterTls?): RouterConnection {
                ports += port
                if (refused) return RouterConnection.Unreachable
                return RouterConnection.Open(socket().also { sockets += it })
            }

            override suspend fun wifiConnectionId(): Long = 1L
        }

        private fun socket(): ScriptedTelnetSocket {
            var stage = 0
            return ScriptedTelnetSocket(greeting, silent = silent) { line ->
                when (stage) {
                    0 -> "Password: ".also { stage = 1 }

                    1 -> if (line == password) {
                        stage = 2
                        "\r\nWelcome to the FiberGateway\r\n/cli> "
                    } else {
                        stage = 0
                        "\r\nLogin incorrect\r\nLogin: "
                    }

                    else -> when {
                        line == "quit" -> null
                        line in outputs -> outputs[line]?.let { "${it.replace("\n", "\r\n")}\r\n/cli> " }
                        silent -> ""
                        else -> "Unknown command\r\n/cli> "
                    }
                }
            }
        }
    }

    private fun client(gateway: FakeFiberGateway, timeoutMillis: Long = 1_000) =
        AlticeTelnetClient(gateway.factory, "192.168.1.254", timeoutMillis = timeoutMillis)

    @Test
    fun `logs in at the Login and Password prompts on port 23 and closes the session`() = runTest {
        val gateway = FakeFiberGateway()
        val client = client(gateway)

        assertEquals(RouterResult.Success(Unit), client.login(credentials))

        assertEquals(listOf(23), gateway.ports)
        val socket = gateway.sockets.single()
        assertEquals(listOf("meo", "secret"), socket.lines)
        assertTrue(socket.closed)
        assertTrue(client.isCleartextLogin)
        assertNull(client.certificateSha256)
    }

    @Test
    fun `reads both radios, the leases and the optical levels, then quits`() = runTest {
        val gateway = FakeFiberGateway()
        val client = client(gateway)
        client.login(credentials)

        val snapshot = assertIs<RouterRead.Data>(client.read()).snapshot

        assertEquals(
            listOf(
                RouterClient("AA:BB:CC:DD:EE:01", "192.168.1.10", "pixel", RouterClientLink.WIFI, WifiBand.GHZ_2_4, rssiDbm = -45),
                RouterClient("AA:BB:CC:DD:EE:02", null, null, RouterClientLink.WIFI, WifiBand.GHZ_2_4, rssiDbm = -80),
                RouterClient("AA:BB:CC:DD:EE:10", "192.168.1.20", "tv", RouterClientLink.WIFI, WifiBand.GHZ_5, rssiDbm = -50),
                RouterClient("AA:BB:CC:DD:EE:99", "192.168.1.99", "printer", isActive = false),
            ),
            snapshot.clients,
        )
        assertEquals(RouterLine(accessType = RouterAccessType.FIBRE, isUp = true, opticalRxDbm = -21.3, opticalTxDbm = 2.1), snapshot.line)
        assertEquals("Altice Labs", snapshot.info.manufacturer)
        assertEquals(listOf("meo", "secret", STATIONS_24, STATIONS_5, LEASES, OPTICAL, "quit"), gateway.sockets.last().lines)
        assertTrue(gateway.sockets.last().closed)
    }

    @Test
    fun `missing leases and optical levels leave those parts empty`() = runTest {
        val gateway = FakeFiberGateway().apply {
            outputs.remove(LEASES)
            outputs.remove(OPTICAL)
        }
        val client = client(gateway)
        client.login(credentials)

        val snapshot = assertIs<RouterRead.Data>(client.read()).snapshot

        assertEquals(listOf(null, null, null), snapshot.clients.map { it.ipAddress })
        assertNull(snapshot.line)
    }

    @Test
    fun `station commands the firmware does not know are unsupported firmware`() = runTest {
        val gateway = FakeFiberGateway().apply {
            outputs.remove(STATIONS_24)
            outputs.remove(STATIONS_5)
        }
        val client = client(gateway)
        client.login(credentials)

        assertEquals(RouterRead.Failed(RouterError.UNSUPPORTED_FIRMWARE), client.read())
    }

    @Test
    fun `a session that breaks during a command is unreachable`() = runTest {
        val gateway = FakeFiberGateway().apply { outputs[STATIONS_5] = null }
        val client = client(gateway)
        client.login(credentials)

        assertEquals(RouterRead.Failed(RouterError.UNREACHABLE), client.read())
    }

    @Test
    fun `a command that never answers is unreachable`() = runTest {
        val gateway = FakeFiberGateway(silent = true).apply { outputs.remove(STATIONS_24) }
        val client = client(gateway)
        client.login(credentials)

        assertEquals(RouterRead.Failed(RouterError.UNREACHABLE), client.read())
    }

    @Test
    fun `a wrong password is rejected, whether the router says so or hangs up`() = runTest {
        val gateway = FakeFiberGateway(password = "other")
        val client = client(gateway)

        assertEquals(RouterResult.Failure(RouterError.WRONG_CREDENTIALS), client.login(credentials))
        assertEquals(RouterRead.SessionExpired, client.read())

        val hangUp = FakeFiberGateway(password = "other")
        val silentRejection = AlticeTelnetClient(
            object : RouterSocketFactory by hangUp.factory {
                override suspend fun connect(address: String, port: Int, tls: RouterTls?): RouterConnection {
                    val socket = ScriptedTelnetSocket("Login: ".toByteArray()) { line -> if (line == "meo") "Password: " else null }
                    return RouterConnection.Open(socket)
                }
            },
            "192.168.1.254",
        )
        assertEquals(RouterResult.Failure(RouterError.WRONG_CREDENTIALS), silentRejection.login(credentials))
    }

    @Test
    fun `a password changed since the login fails the next read`() = runTest {
        val gateway = FakeFiberGateway()
        val client = client(gateway)
        client.login(credentials)
        gateway.password = "changed"

        assertEquals(RouterRead.Failed(RouterError.WRONG_CREDENTIALS), client.read())
    }

    @Test
    fun `line breaks in the credentials are refused before connecting`() = runTest {
        val gateway = FakeFiberGateway()
        val client = client(gateway)

        assertEquals(RouterResult.Failure(RouterError.WRONG_CREDENTIALS), client.login(RouterCredentials("meo\r\nreboot", "secret")))
        assertEquals(RouterResult.Failure(RouterError.WRONG_CREDENTIALS), client.login(RouterCredentials("meo", "se\ncret")))
        assertEquals(RouterResult.Failure(RouterError.WRONG_CREDENTIALS), client.login(RouterCredentials("meo", "se\u0000cret")))
        assertEquals(emptyList(), gateway.ports)
    }

    @Test
    fun `a refused connection is unreachable`() = runTest {
        val gateway = FakeFiberGateway().apply { refused = true }

        assertEquals(RouterResult.Failure(RouterError.UNREACHABLE), client(gateway).login(credentials))
    }

    @Test
    fun `something else on the Telnet port is unsupported firmware`() = runTest {
        val noPrompt = FakeFiberGateway(greeting = "SSH-2.0-dropbear\r\n".toByteArray())
        assertEquals(RouterResult.Failure(RouterError.UNSUPPORTED_FIRMWARE), client(noPrompt).login(credentials))

        val silent = FakeFiberGateway(greeting = ByteArray(0), silent = true)
        assertEquals(RouterResult.Failure(RouterError.UNSUPPORTED_FIRMWARE), client(silent).login(credentials))
        assertTrue(silent.sockets.single().closed)

        val noPassword = AlticeTelnetClient(
            object : RouterSocketFactory by noPrompt.factory {
                override suspend fun connect(address: String, port: Int, tls: RouterTls?): RouterConnection =
                    RouterConnection.Open(ScriptedTelnetSocket("Login: ".toByteArray()) { null })
            },
            "192.168.1.254",
        )
        assertEquals(RouterResult.Failure(RouterError.UNSUPPORTED_FIRMWARE), noPassword.login(credentials))
    }

    @Test
    fun `a login line that cannot be sent is unreachable`() = runTest {
        fun client(socket: () -> ScriptedTelnetSocket) = AlticeTelnetClient(
            object : RouterSocketFactory by FakeFiberGateway().factory {
                override suspend fun connect(address: String, port: Int, tls: RouterTls?): RouterConnection =
                    RouterConnection.Open(socket())
            },
            "192.168.1.254",
        )
        val noUsername = client { ScriptedTelnetSocket("Login: ".toByteArray()).apply { failWrites = true } }
        val noPassword = client {
            lateinit var socket: ScriptedTelnetSocket
            socket = ScriptedTelnetSocket("Login: ".toByteArray()) {
                socket.failWrites = true
                "Password: "
            }
            socket
        }

        assertEquals(RouterResult.Failure(RouterError.UNREACHABLE), noUsername.login(credentials))
        assertEquals(RouterResult.Failure(RouterError.UNREACHABLE), noPassword.login(credentials))
    }

    @Test
    fun `after logout a read asks for a new login`() = runTest {
        val client = client(FakeFiberGateway())
        client.login(credentials)

        client.logout()
        client.close()

        assertEquals(RouterRead.SessionExpired, client.read())
    }

    private companion object {
        const val STATIONS_24 = "wireless/show-stationinfo --wifi-index=0"
        const val STATIONS_5 = "wireless/show-stationinfo --wifi-index=1"
        const val LEASES = "/lan/dhcp/show"
        const val OPTICAL = "statistics/optical/show --option=all"
    }
}
