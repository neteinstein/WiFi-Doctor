package com.neteinstein.wifidoctor.core.data.source

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import android.os.SystemClock
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import android.system.StructTimeval
import androidx.core.content.ContextCompat
import com.neteinstein.wifidoctor.core.model.ExcludeFromCoverage
import java.io.FileDescriptor
import java.io.IOException
import java.net.ConnectException
import java.net.Inet6Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/**
 * Pings through the kernel's unprivileged ICMP "ping sockets" (`SOCK_DGRAM` + `IPPROTO_ICMP`), the way
 * Android's own network diagnostics do: no root and no `ping` binary needed. The kernel fills in the
 * identifier and checksum and only hands this socket the replies meant for it.
 */
@ExcludeFromCoverage
internal class AndroidPingDataSource(private val context: Context) : PingDataSource {
    private val connectivityManager: ConnectivityManager? = context.getSystemService(ConnectivityManager::class.java)

    override fun icmpEcho(host: String, sequence: Int, timeoutMillis: Int): EchoOutcome {
        val address = resolve(host) ?: return EchoOutcome.Unreachable
        val ipv6 = address is Inet6Address
        val socket = try {
            Os.socket(
                if (ipv6) OsConstants.AF_INET6 else OsConstants.AF_INET,
                OsConstants.SOCK_DGRAM,
                if (ipv6) OsConstants.IPPROTO_ICMPV6 else OsConstants.IPPROTO_ICMP,
            )
        } catch (_: ErrnoException) {
            return EchoOutcome.Unsupported
        }
        return try {
            wifiNetwork()?.bindSocket(socket)
            Os.connect(socket, address, 0)
            echo(socket, ipv6, sequence, timeoutMillis)
        } catch (error: ErrnoException) {
            if (error.errno == OsConstants.EAGAIN) EchoOutcome.Timeout else EchoOutcome.Unreachable
        } catch (_: IOException) {
            EchoOutcome.Unreachable
        } finally {
            try {
                Os.close(socket)
            } catch (_: ErrnoException) {
                // Nothing left to release.
            }
        }
    }

    private fun echo(socket: FileDescriptor, ipv6: Boolean, sequence: Int, timeoutMillis: Int): EchoOutcome {
        val request = ByteArray(ECHO_PACKET_SIZE).apply {
            this[0] = (if (ipv6) ICMPV6_ECHO_REQUEST else ICMP_ECHO_REQUEST).toByte()
            this[SEQUENCE_OFFSET] = (sequence ushr Byte.SIZE_BITS).toByte()
            this[SEQUENCE_OFFSET + 1] = sequence.toByte()
        }
        val expectedType = (if (ipv6) ICMPV6_ECHO_REPLY else ICMP_ECHO_REPLY).toByte()
        val reply = ByteArray(REPLY_BUFFER_SIZE)
        val start = SystemClock.elapsedRealtimeNanos()
        val deadline = start + timeoutMillis * NANOS_PER_MILLI
        Os.write(socket, request, 0, request.size)
        while (true) {
            val remainingMillis = (deadline - SystemClock.elapsedRealtimeNanos()) / NANOS_PER_MILLI
            if (remainingMillis <= 0) return EchoOutcome.Timeout
            Os.setsockoptTimeval(socket, OsConstants.SOL_SOCKET, OsConstants.SO_RCVTIMEO, StructTimeval.fromMillis(remainingMillis))
            val read = Os.read(socket, reply, 0, reply.size)
            val elapsedNanos = SystemClock.elapsedRealtimeNanos() - start
            // A late reply to an earlier probe has another sequence number: keep waiting for ours.
            if (read >= ECHO_HEADER_SIZE && reply[0] == expectedType && reply.sequence() == (sequence and SEQUENCE_MASK)) {
                return EchoOutcome.Reply(elapsedNanos / NANOS_PER_MILLI.toFloat())
            }
        }
    }

    private fun ByteArray.sequence(): Int =
        ((this[SEQUENCE_OFFSET].toInt() and BYTE_MASK) shl Byte.SIZE_BITS) or (this[SEQUENCE_OFFSET + 1].toInt() and BYTE_MASK)

    override fun tcpConnect(host: String, port: Int, timeoutMillis: Int): EchoOutcome {
        val address = resolve(host) ?: return EchoOutcome.Unreachable
        return Socket().use { socket ->
            try {
                wifiNetwork()?.bindSocket(socket)
                val start = SystemClock.elapsedRealtimeNanos()
                val answered = try {
                    socket.connect(InetSocketAddress(address, port), timeoutMillis)
                    true
                } catch (error: ConnectException) {
                    // A refusal is a reset sent back by the host: it answered, which is all a ping needs.
                    (error.cause as? ErrnoException)?.errno == OsConstants.ECONNREFUSED
                }
                val elapsedNanos = SystemClock.elapsedRealtimeNanos() - start
                if (answered) EchoOutcome.Reply(elapsedNanos / NANOS_PER_MILLI.toFloat()) else EchoOutcome.Unreachable
            } catch (_: SocketTimeoutException) {
                EchoOutcome.Timeout
            } catch (_: IOException) {
                EchoOutcome.Unreachable
            }
        }
    }

    override fun hasLocalNetworkAccess(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.CINNAMON_BUN ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_LOCAL_NETWORK) == PackageManager.PERMISSION_GRANTED

    /** IP literals only, so this never performs a DNS lookup. */
    private fun resolve(host: String): InetAddress? = try {
        InetAddress.getByName(host)
    } catch (_: UnknownHostException) {
        null
    } catch (_: SecurityException) {
        null
    }

    /** The Wi-Fi network when it is the active one, so probes never measure mobile data by mistake. */
    private fun wifiNetwork(): Network? = connectivityManager?.activeNetwork?.takeIf { network ->
        connectivityManager.getNetworkCapabilities(network)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
    }

    private companion object {
        const val ICMP_ECHO_REQUEST = 8
        const val ICMP_ECHO_REPLY = 0
        const val ICMPV6_ECHO_REQUEST = 128
        const val ICMPV6_ECHO_REPLY = 129
        const val ECHO_HEADER_SIZE = 8
        const val ECHO_PACKET_SIZE = 64
        const val REPLY_BUFFER_SIZE = 512
        const val SEQUENCE_OFFSET = 6
        const val SEQUENCE_MASK = 0xFFFF
        const val BYTE_MASK = 0xFF
        const val NANOS_PER_MILLI = 1_000_000L
    }
}
