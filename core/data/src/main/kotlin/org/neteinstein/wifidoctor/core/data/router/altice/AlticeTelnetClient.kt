package org.neteinstein.wifidoctor.core.data.router.altice

import kotlinx.coroutines.withTimeoutOrNull
import org.neteinstein.wifidoctor.core.data.router.RouterProtocolClient
import org.neteinstein.wifidoctor.core.data.router.RouterRead
import org.neteinstein.wifidoctor.core.data.router.http.RouterConnection
import org.neteinstein.wifidoctor.core.data.router.http.RouterSocketFactory
import org.neteinstein.wifidoctor.core.model.RouterClient
import org.neteinstein.wifidoctor.core.model.RouterClientLink
import org.neteinstein.wifidoctor.core.model.RouterCredentials
import org.neteinstein.wifidoctor.core.model.RouterError
import org.neteinstein.wifidoctor.core.model.RouterInfo
import org.neteinstein.wifidoctor.core.model.RouterResult
import org.neteinstein.wifidoctor.core.model.RouterSnapshot
import org.neteinstein.wifidoctor.core.model.WifiBand

/**
 * Reads an Altice Labs FiberGateway (MEO) over its Telnet command line, with the router's admin login,
 * as the open-source clients for it do (queimadus/fgw_router, goncalox/home-assistant-fibergateway):
 * `Login:` / `Password:` prompts, then `cli>` commands. Read-only commands only. Telnet is unencrypted,
 * like the router's own web page over HTTP; one short session per poll, closed straight after.
 */
internal class AlticeTelnetClient(
    private val sockets: RouterSocketFactory,
    private val address: String,
    private val port: Int = TELNET_PORT,
    private val timeoutMillis: Long = TIMEOUT_MILLIS,
) : RouterProtocolClient {
    private var credentials: RouterCredentials? = null

    override val certificateSha256: String? = null

    override val isCleartextLogin: Boolean = true

    override suspend fun login(credentials: RouterCredentials): RouterResult<Unit> {
        val result = session(credentials) { }
        if (result is RouterResult.Success) this.credentials = credentials
        return result
    }

    override suspend fun read(): RouterRead {
        val login = credentials ?: return RouterRead.SessionExpired
        return when (val result = session(login, ::readAll)) {
            is RouterResult.Success -> result.value
            is RouterResult.Failure -> RouterRead.Failed(result.error)
        }
    }

    override suspend fun logout() {
        credentials = null
    }

    override fun close() = Unit

    private suspend fun readAll(telnet: TelnetConnection): RouterRead {
        val stations = mutableMapOf<String, Pair<AlticeStation, WifiBand>>()
        var understood = false
        RADIOS.forEach { (index, band) ->
            val output =
                command(telnet, "wireless/show-stationinfo --wifi-index=$index") ?: return RouterRead.Failed(RouterError.UNREACHABLE)
            AlticeCli.stations(output)?.let { list ->
                understood = true
                list.forEach { station -> stations.putIfAbsent(station.macAddress, station to band) }
            }
        }
        if (!understood) return RouterRead.Failed(RouterError.UNSUPPORTED_FIRMWARE)
        val leases = command(telnet, LEASES)?.let(AlticeCli::leases).orEmpty()
        val line = command(telnet, OPTICAL)?.let(AlticeCli::optical)
        telnet.writeLine("quit")
        val clients = stations.values.map { (station, band) ->
            val lease = leases[station.macAddress]
            RouterClient(
                macAddress = station.macAddress,
                ipAddress = lease?.ipAddress,
                name = lease?.hostName,
                link = RouterClientLink.WIFI,
                band = band,
                rssiDbm = station.rssiDbm,
            )
        } + leases.values.filter { it.macAddress !in stations }.map { lease ->
            // A lease alone does not mean the device is there: it may be wired, or long gone.
            RouterClient(macAddress = lease.macAddress, ipAddress = lease.ipAddress, name = lease.hostName, isActive = false)
        }
        return RouterRead.Data(RouterSnapshot(info = RouterInfo(manufacturer = MANUFACTURER), line = line, clients = clients))
    }

    /** The command's output up to the next prompt, or `null` when the session broke. */
    private suspend fun command(telnet: TelnetConnection, command: String): String? {
        if (!telnet.writeLine(command)) return null
        return withTimeoutOrNull(timeoutMillis) { telnet.readUntil(PROMPT) }?.second
    }

    /** Opens a session, logs in, runs [block] and closes it, whatever happens. */
    private suspend fun <T> session(credentials: RouterCredentials, block: suspend (TelnetConnection) -> T): RouterResult<T> {
        // A line break would end the login line early and run the rest as a command.
        if (credentials.username.any { it in FORBIDDEN } || credentials.password.any { it in FORBIDDEN }) {
            return RouterResult.Failure(RouterError.WRONG_CREDENTIALS)
        }
        val socket = when (val connection = sockets.connect(address, port)) {
            is RouterConnection.Open -> connection.socket
            else -> return RouterResult.Failure(RouterError.UNREACHABLE)
        }
        val telnet = TelnetConnection(socket)
        return try {
            when (val login = withTimeoutOrNull(timeoutMillis) { authenticate(telnet, credentials) }) {
                is RouterResult.Success -> RouterResult.Success(block(telnet))

                is RouterResult.Failure -> login

                // Something answered on the Telnet port, but not with the FiberGateway's prompts.
                null -> RouterResult.Failure(RouterError.UNSUPPORTED_FIRMWARE)
            }
        } finally {
            telnet.close()
        }
    }

    /** Logs in: success once at the command prompt. */
    private suspend fun authenticate(telnet: TelnetConnection, credentials: RouterCredentials): RouterResult<Unit> {
        fun failure(error: RouterError) = RouterResult.Failure(error)
        telnet.readUntil(LOGIN) ?: return failure(RouterError.UNSUPPORTED_FIRMWARE)
        if (!telnet.writeLine(credentials.username)) return failure(RouterError.UNREACHABLE)
        telnet.readUntil(PASSWORD) ?: return failure(RouterError.UNSUPPORTED_FIRMWARE)
        if (!telnet.writeLine(credentials.password)) return failure(RouterError.UNREACHABLE)
        // The router hangs up, or asks again, after a wrong password.
        val (matched, _) = telnet.readUntil(PROMPT, DENIED, LOGIN) ?: return failure(RouterError.WRONG_CREDENTIALS)
        return if (matched == PROMPT) RouterResult.Success(Unit) else failure(RouterError.WRONG_CREDENTIALS)
    }

    private companion object {
        const val TELNET_PORT = 23
        const val TIMEOUT_MILLIS = 10_000L
        const val MANUFACTURER = "Altice Labs"
        const val LEASES = "/lan/dhcp/show"
        const val OPTICAL = "statistics/optical/show --option=all"

        /** Radio index 0 is 2.4 GHz, 1 is 5 GHz (GR141DG compatibility notes); other indexes are rejected. */
        val RADIOS = listOf(0 to WifiBand.GHZ_2_4, 1 to WifiBand.GHZ_5)
        val FORBIDDEN = setOf('\r', '\n', '\u0000')

        val LOGIN = Regex("""(?:login|username)\s*:\s*$""", RegexOption.IGNORE_CASE)
        val PASSWORD = Regex("""password\s*:\s*$""", RegexOption.IGNORE_CASE)
        val PROMPT = Regex("""(?:^|\n)\s*/?cli(?:/[^\n>]*)?>\s*$""", RegexOption.IGNORE_CASE)
        val DENIED = Regex(
            """login incorrect|authentication failed|invalid password|incorrect password|login failed|access denied""",
            RegexOption.IGNORE_CASE,
        )
    }
}
