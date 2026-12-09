package org.neteinstein.wifidoctor.core.data.router

import org.neteinstein.wifidoctor.core.data.router.altice.AlticeTelnetClient
import org.neteinstein.wifidoctor.core.data.router.http.RouterHttpClient
import org.neteinstein.wifidoctor.core.data.router.http.RouterSocketFactory
import org.neteinstein.wifidoctor.core.data.router.huawei.HuaweiOntClient
import org.neteinstein.wifidoctor.core.data.router.sagemcom.SagemcomClient
import org.neteinstein.wifidoctor.core.model.RouterCredentials
import org.neteinstein.wifidoctor.core.model.RouterError
import org.neteinstein.wifidoctor.core.model.RouterFamily
import org.neteinstein.wifidoctor.core.model.RouterModel
import org.neteinstein.wifidoctor.core.model.RouterResult
import org.neteinstein.wifidoctor.core.model.RouterScheme
import org.neteinstein.wifidoctor.core.model.RouterSnapshot

/** What one read of the router gave. */
internal sealed interface RouterRead {
    /** The data, without [RouterSnapshot.fetchedAtMillis] (the repository stamps it). */
    data class Data(val snapshot: RouterSnapshot) : RouterRead

    /** The router no longer accepts the session: log in again. */
    data object SessionExpired : RouterRead

    data class Failed(val error: RouterError) : RouterRead
}

/**
 * Speaks one router family's admin protocol, for one router at one address. Credentials passed to
 * [login] are only ever sent to that router, and never logged.
 */
internal interface RouterProtocolClient {
    /** SHA-256 of the router's HTTPS certificate, once connected over HTTPS; `null` otherwise. */
    val certificateSha256: String?

    /** Whether the last successful [login] sent the password unencrypted (HTTP or Telnet). */
    val isCleartextLogin: Boolean

    suspend fun login(credentials: RouterCredentials): RouterResult<Unit>

    suspend fun read(): RouterRead

    /** Ends the session on the router; failures are ignored. */
    suspend fun logout()

    /** Releases the connection. */
    fun close()
}

/** Creates the [RouterProtocolClient] for a model's family. */
internal fun interface RouterClientFactory {
    /**
     * A client for [model] at [address], or `null` for a family the app does not speak. Over HTTPS,
     * [pinnedCertificateSha256] is the certificate the router must present (`null`: trust on first use).
     */
    fun create(model: RouterModel, address: String, pinnedCertificateSha256: String?): RouterProtocolClient?
}

internal class DefaultRouterClientFactory(private val sockets: RouterSocketFactory) : RouterClientFactory {
    override fun create(model: RouterModel, address: String, pinnedCertificateSha256: String?): RouterProtocolClient? {
        fun http(scheme: RouterScheme) = RouterHttpClient(sockets, address, scheme, pinnedSha256 = pinnedCertificateSha256)
        return when (model.family) {
            RouterFamily.SAGEMCOM_JSON -> SagemcomClient(http(model.schemes.firstOrNull() ?: RouterScheme.HTTP), model.passwordHash)

            RouterFamily.HUAWEI_ONT -> HuaweiOntClient(
                model.schemes.ifEmpty { listOf(RouterScheme.HTTP) }.map(::http),
                allowFallback = pinnedCertificateSha256 == null,
            )

            RouterFamily.ALTICE_TELNET -> AlticeTelnetClient(sockets, address)

            RouterFamily.UNSUPPORTED -> null
        }
    }
}
