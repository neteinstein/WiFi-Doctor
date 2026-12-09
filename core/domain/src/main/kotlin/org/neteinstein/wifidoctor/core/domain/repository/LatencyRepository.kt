package org.neteinstein.wifidoctor.core.domain.repository

interface LatencyRepository {
    /**
     * Sends one echo request to [host] (an IP address) over Wi-Fi.
     *
     * @return the round-trip time in milliseconds, or `null` when no reply arrived within [timeoutMillis].
     */
    suspend fun ping(host: String, timeoutMillis: Int): Float?

    /**
     * Whether this app may reach devices on the local network, the router included. Android 17+
     * blocks that until the user allows it; earlier versions always do.
     */
    fun hasLocalNetworkAccess(): Boolean
}
