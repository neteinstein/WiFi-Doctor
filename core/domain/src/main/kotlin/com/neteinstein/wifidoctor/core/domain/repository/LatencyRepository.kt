package com.neteinstein.wifidoctor.core.domain.repository

interface LatencyRepository {
    /**
     * Sends one echo request to [host] (an IP address) over Wi-Fi.
     *
     * @return the round-trip time in milliseconds, or `null` when no reply arrived within [timeoutMillis].
     */
    suspend fun ping(host: String, timeoutMillis: Int): Float?
}
