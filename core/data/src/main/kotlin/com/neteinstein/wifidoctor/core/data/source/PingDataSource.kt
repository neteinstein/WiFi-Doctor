package com.neteinstein.wifidoctor.core.data.source

/** Result of one probe. */
sealed interface EchoOutcome {
    data class Reply(val roundTripMillis: Float) : EchoOutcome

    /** Nothing came back in time. */
    data object Timeout : EchoOutcome

    /** The host could not be reached at all, e.g. no route to it. */
    data object Unreachable : EchoOutcome

    /** This kind of probe cannot be sent on this device. */
    data object Unsupported : EchoOutcome
}

/** Blocking network probes; call them off the main thread. */
interface PingDataSource {
    /** One ICMP echo request ("ping") to the IP address [host]. */
    fun icmpEcho(host: String, sequence: Int, timeoutMillis: Int): EchoOutcome

    /** Times a TCP handshake with [host]; a refused connection still proves the host answered. */
    fun tcpConnect(host: String, port: Int, timeoutMillis: Int): EchoOutcome

    /** `false` while Android blocks this app from the local network (Android 17+, until the user allows it). */
    fun hasLocalNetworkAccess(): Boolean
}
