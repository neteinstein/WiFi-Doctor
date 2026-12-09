package org.neteinstein.wifidoctor.core.data.router.http

/** A TCP (or TLS) connection to the router, on the Wi-Fi network. Moves bytes only; HTTP lives in [RouterHttpClient]. */
internal interface RouterSocket {
    /** SHA-256 of the certificate the router presented, in lowercase hex; `null` over plain TCP. */
    val certificateSha256: String? get() = null

    /** Sends all of [bytes]; `false` when the connection broke. */
    suspend fun write(bytes: ByteArray): Boolean

    /** Reads into [buffer]: the number of bytes read, `-1` at the end of the stream, or `null` on a timeout or error. */
    suspend fun read(buffer: ByteArray): Int?

    fun close()
}

/**
 * TLS to a router. Home routers serve their admin page with a self-signed certificate no authority
 * vouches for, so the certificate is pinned instead: [pinnedSha256] is the fingerprint it must have,
 * or `null` to accept the one presented on first use (and pin that one from then on).
 */
internal data class RouterTls(val pinnedSha256: String?)

/** The outcome of opening a connection. */
internal sealed interface RouterConnection {
    class Open(val socket: RouterSocket) : RouterConnection

    /** Nothing answered, or the handshake failed for another reason than the certificate. */
    data object Unreachable : RouterConnection

    /** TLS: the router presented another certificate than the pinned one. Nothing was sent. */
    data object CertificateMismatch : RouterConnection
}

/** Opens [RouterSocket]s, always on the Wi-Fi network (never mobile data), to IPv4 literals only. */
internal interface RouterSocketFactory {
    /** A connection to [address]:[port], over TLS when [tls] is given. */
    suspend fun connect(address: String, port: Int, tls: RouterTls? = null): RouterConnection

    /**
     * Identifies the current Wi-Fi connection; it changes when the phone joins another network, or the
     * same one again. `null` when not on Wi-Fi.
     */
    suspend fun wifiConnectionId(): Long?
}
