package org.neteinstein.wifidoctor.core.domain.repository

import kotlinx.coroutines.flow.StateFlow
import org.neteinstein.wifidoctor.core.model.RouterCredentials
import org.neteinstein.wifidoctor.core.model.RouterModel
import org.neteinstein.wifidoctor.core.model.RouterResult
import org.neteinstein.wifidoctor.core.model.RouterSession
import org.neteinstein.wifidoctor.core.model.RouterSnapshot
import org.neteinstein.wifidoctor.core.model.SavedRouterLogin

/**
 * Logs in to the user's own router on the local network and reads what it knows. One session at a
 * time; its credentials live in memory only, for as long as the app process does.
 */
interface RouterRepository {
    /** The router the app is logged in to, or `null`. */
    val session: StateFlow<RouterSession?>

    /**
     * Logs in to [model] at [address] (an IPv4 address on the Wi-Fi network, already checked by the
     * caller). Replaces any previous session. Over HTTPS, [pinnedCertificateSha256] is the fingerprint
     * the router's certificate must have (from a remembered login); `null` trusts the first one seen
     * and pins it for the session.
     */
    suspend fun connect(
        model: RouterModel,
        address: String,
        credentials: RouterCredentials,
        pinnedCertificateSha256: String? = null,
    ): RouterResult<RouterSession>

    /**
     * Reads everything the router exposes. Logs in again, once, when the router dropped the session.
     * Fails with [org.neteinstein.wifidoctor.core.model.RouterError.UNREACHABLE] when there is no session.
     */
    suspend fun snapshot(): RouterResult<RouterSnapshot>

    /** Logs out (best effort) and forgets the session and its credentials. */
    suspend fun disconnect()
}

/** The login the user asked the app to remember, kept encrypted on the device. */
interface RouterLoginRepository {
    suspend fun savedLogin(): SavedRouterLogin?

    suspend fun save(login: SavedRouterLogin)

    suspend fun clear()
}
