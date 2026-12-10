package org.neteinstein.wifidoctor.core.data.router

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.neteinstein.wifidoctor.core.data.router.http.RouterSocketFactory
import org.neteinstein.wifidoctor.core.domain.repository.NetworkDevicesRepository
import org.neteinstein.wifidoctor.core.domain.repository.RouterRepository
import org.neteinstein.wifidoctor.core.domain.router.RouterAddressPolicy
import org.neteinstein.wifidoctor.core.domain.time.TimeProvider
import org.neteinstein.wifidoctor.core.model.RouterCredentials
import org.neteinstein.wifidoctor.core.model.RouterError
import org.neteinstein.wifidoctor.core.model.RouterModel
import org.neteinstein.wifidoctor.core.model.RouterResult
import org.neteinstein.wifidoctor.core.model.RouterSession
import org.neteinstein.wifidoctor.core.model.RouterSnapshot

/**
 * Holds the one router session, in memory only. Before anything is sent it checks again that the
 * address is on the current Wi-Fi network, and it ties the session to that Wi-Fi connection: once the
 * phone has joined another network (or the same one again), it ends the session instead of sending the
 * credentials anywhere on its own. When the router drops the session it logs in again once; after a
 * rejected password it stops, so a router that locks out after a few failures is never hammered.
 */
internal class DefaultRouterRepository(
    private val sockets: RouterSocketFactory,
    private val clients: RouterClientFactory,
    private val network: NetworkDevicesRepository,
    private val timeProvider: TimeProvider,
    private val ioDispatcher: CoroutineDispatcher,
) : RouterRepository {
    private class Active(
        val session: RouterSession,
        val client: RouterProtocolClient,
        val credentials: RouterCredentials,
        val wifiConnectionId: Long,
    )

    private val mutex = Mutex()
    private var active: Active? = null
    private val currentSession = MutableStateFlow<RouterSession?>(null)

    override val session: StateFlow<RouterSession?> = currentSession.asStateFlow()

    override suspend fun connect(
        model: RouterModel,
        address: String,
        credentials: RouterCredentials,
        pinnedCertificateSha256: String?,
    ): RouterResult<RouterSession> = withContext(ioDispatcher) {
        mutex.withLock {
            end()
            val subnet = network.localSubnet() ?: return@withLock RouterResult.Failure(RouterError.NOT_ON_WIFI)
            if (!RouterAddressPolicy.isAllowed(subnet, address)) return@withLock RouterResult.Failure(RouterError.ADDRESS_OUTSIDE_NETWORK)
            val wifiConnectionId = sockets.wifiConnectionId() ?: return@withLock RouterResult.Failure(RouterError.NOT_ON_WIFI)
            val client = clients.create(model, address, pinnedCertificateSha256)
                ?: return@withLock RouterResult.Failure(RouterError.UNSUPPORTED_MODEL)
            when (val login = client.login(credentials)) {
                is RouterResult.Failure -> {
                    client.close()
                    login
                }

                is RouterResult.Success -> {
                    val session = RouterSession(model, address, client.certificateSha256, client.isCleartextLogin)
                    active = Active(session, client, credentials, wifiConnectionId)
                    currentSession.value = session
                    RouterResult.Success(session)
                }
            }
        }
    }

    override suspend fun snapshot(): RouterResult<RouterSnapshot> = withContext(ioDispatcher) {
        mutex.withLock {
            val current = active ?: return@withLock RouterResult.Failure(RouterError.UNREACHABLE)
            if (sockets.wifiConnectionId() != current.wifiConnectionId) {
                end(logout = false)
                return@withLock RouterResult.Failure(RouterError.NETWORK_CHANGED)
            }
            val result = when (val read = current.client.read()) {
                RouterRead.SessionExpired -> readAgain(current)
                else -> read.toResult()
            }
            if (result is RouterResult.Failure && result.error in SESSION_ENDING_ERRORS) end(logout = false)
            result
        }
    }

    override suspend fun disconnect() = withContext(ioDispatcher) {
        mutex.withLock { end() }
    }

    /** One new login after the router dropped the session, then one more read. */
    private suspend fun readAgain(current: Active): RouterResult<RouterSnapshot> {
        val login = current.client.login(current.credentials)
        if (login is RouterResult.Failure) return login
        return current.client.read().toResult()
    }

    private fun RouterRead.toResult(): RouterResult<RouterSnapshot> = when (this) {
        is RouterRead.Data -> RouterResult.Success(snapshot.copy(fetchedAtMillis = timeProvider.currentTimeMillis()))

        is RouterRead.Failed -> RouterResult.Failure(error)

        // Logged in again, and dropped again straight away: not the protocol this firmware speaks.
        RouterRead.SessionExpired -> RouterResult.Failure(RouterError.UNSUPPORTED_FIRMWARE)
    }

    /** Forgets the session and its credentials; logs out first unless the router may not be the same one any more. */
    private suspend fun end(logout: Boolean = true) {
        val current = active ?: return
        active = null
        currentSession.value = null
        if (logout) current.client.logout()
        current.client.close()
    }

    private companion object {
        /** Answers after which the session is of no use: the user has to log in again. */
        val SESSION_ENDING_ERRORS = setOf(
            RouterError.WRONG_CREDENTIALS,
            RouterError.LOCKED_OUT,
            RouterError.CERTIFICATE_CHANGED,
            RouterError.UNSUPPORTED_FIRMWARE,
        )
    }
}
