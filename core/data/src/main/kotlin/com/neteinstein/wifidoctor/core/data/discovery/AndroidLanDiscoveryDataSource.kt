package com.neteinstein.wifidoctor.core.data.discovery

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.os.SystemClock
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import android.system.StructPollfd
import androidx.core.content.ContextCompat
import com.neteinstein.wifidoctor.core.model.ExcludeFromCoverage
import com.neteinstein.wifidoctor.core.model.ipv4ToInt
import java.io.ByteArrayOutputStream
import java.io.FileDescriptor
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.MulticastSocket
import java.net.NetworkInterface
import java.net.SocketTimeoutException
import java.nio.ByteBuffer
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Sockets on the Wi-Fi network for device discovery. Every socket is bound to the Wi-Fi [Network],
 * so nothing goes out over mobile data even when Wi-Fi is not the default network. All protocol
 * logic lives in the (unit tested) repository and parsers; this class only moves bytes.
 */
@ExcludeFromCoverage
internal class AndroidLanDiscoveryDataSource(private val context: Context, ioDispatcher: CoroutineDispatcher) : LanDiscoveryDataSource {
    private val connectivityManager: ConnectivityManager? = context.getSystemService(ConnectivityManager::class.java)

    /**
     * A discovery run blocks dozens of threads in socket waits at once. A view of the IO dispatcher
     * of its own (elastic on Dispatchers.IO) keeps it from starving the app's other IO work.
     */
    private val socketDispatcher = ioDispatcher.limitedParallelism(SOCKET_THREADS)

    /** The Wi-Fi network found by the last [wifiLink] call, which each scan starts with. */
    @Volatile
    private var cachedWifi: WifiNetwork? = null

    override suspend fun wifiLink(): RawWifiLink? = withContext(socketDispatcher) {
        val wifi = findWifiNetwork().also { cachedWifi = it } ?: return@withContext null
        val link = wifi.linkProperties
        RawWifiLink(
            addresses = link.linkAddresses.mapNotNull { address -> address.address.hostAddress?.let { RawLinkAddress(it, address.prefixLength) } },
            gateways = link.routes.filter { it.isDefaultRoute && it.hasGateway() }.mapNotNull { it.gateway?.hostAddress },
            dnsServers = link.dnsServers.mapNotNull { it.hostAddress },
        )
    }

    override fun hasLocalNetworkAccess(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.CINNAMON_BUN ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_LOCAL_NETWORK) == PackageManager.PERMISSION_GRANTED

    override suspend fun probe(address: String, tcpPorts: List<Int>, timeoutMillis: Int): Float? = withContext(socketDispatcher) {
        val network = wifiNetwork()?.network ?: return@withContext null
        val target = ipv4Address(address) ?: return@withContext null
        val sockets = mutableListOf<FileDescriptor>()
        try {
            val start = SystemClock.elapsedRealtimeNanos()
            val pending = mutableListOf<StructPollfd>()
            openIcmpEcho(network, target)?.let { socket ->
                sockets += socket
                pending += pollFd(socket, OsConstants.POLLIN, ICMP_TAG)
            }
            for (port in tcpPorts) {
                val socket = openSocket(network, OsConstants.SOCK_STREAM, 0) ?: continue
                sockets += socket
                when (connect(socket, target, port)) {
                    Answer.YES -> return@withContext millisSince(start)
                    Answer.NOT_YET -> pending += pollFd(socket, OsConstants.POLLOUT, port)
                    Answer.NO -> Unit
                }
            }
            val deadline = start + timeoutMillis * NANOS_PER_MILLI
            while (pending.isNotEmpty()) {
                ensureActive()
                val remainingMillis = (deadline - SystemClock.elapsedRealtimeNanos()) / NANOS_PER_MILLI
                if (remainingMillis <= 0) break
                val ready = try {
                    Os.poll(pending.toTypedArray(), remainingMillis.coerceAtMost(POLL_SLICE_MILLIS).toInt())
                } catch (error: ErrnoException) {
                    if (error.errno == OsConstants.EINTR) 0 else break
                }
                if (ready == 0) continue
                val iterator = pending.iterator()
                while (iterator.hasNext()) {
                    val entry = iterator.next()
                    if (entry.revents.toInt() == 0) continue
                    when (answer(entry, target)) {
                        Answer.YES -> return@withContext millisSince(start)
                        Answer.NO -> iterator.remove()
                        Answer.NOT_YET -> Unit
                    }
                }
            }
            null
        } finally {
            sockets.forEach(::closeQuietly)
        }
    }

    override fun exchangeUdp(address: String, port: Int, payloads: List<ByteArray>, listenMillis: Int, multicastTtl: Int): Flow<RawDatagram> =
        flow {
            val wifi = wifiNetwork() ?: return@flow
            val target = ipv4Address(address) ?: return@flow
            val socket = try {
                if (target.isMulticastAddress) MulticastSocket() else DatagramSocket()
            } catch (_: IOException) {
                return@flow
            }
            socket.use {
                try {
                    wifi.network.bindSocket(socket)
                    if (socket is MulticastSocket) {
                        socket.timeToLive = multicastTtl
                        wifi.linkProperties.interfaceName?.let(NetworkInterface::getByName)?.let { socket.networkInterface = it }
                    }
                    payloads.forEach { socket.send(DatagramPacket(it, it.size, target, port)) }
                } catch (_: IOException) {
                    return@flow
                }
                val deadline = SystemClock.elapsedRealtime() + listenMillis
                val buffer = ByteArray(MAX_DATAGRAM_BYTES)
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val remainingMillis = deadline - SystemClock.elapsedRealtime()
                    if (remainingMillis <= 0) break
                    val packet = DatagramPacket(buffer, buffer.size)
                    try {
                        socket.soTimeout = remainingMillis.coerceAtMost(POLL_SLICE_MILLIS).toInt()
                        socket.receive(packet)
                    } catch (_: SocketTimeoutException) {
                        continue
                    } catch (_: IOException) {
                        break
                    }
                    val source = packet.address?.hostAddress ?: continue
                    emit(RawDatagram(source, packet.data.copyOfRange(packet.offset, packet.offset + packet.length)))
                }
            }
        }.flowOn(socketDispatcher)

    override suspend fun exchangeTcp(address: String, port: Int, request: ByteArray, timeoutMillis: Int, maxBytes: Int): ByteArray? =
        withContext(socketDispatcher) {
            val network = wifiNetwork()?.network ?: return@withContext null
            val target = ipv4Address(address) ?: return@withContext null
            val deadline = SystemClock.elapsedRealtime() + timeoutMillis
            try {
                network.socketFactory.createSocket().use { socket ->
                    socket.connect(InetSocketAddress(target, port), timeoutMillis)
                    socket.getOutputStream().apply {
                        write(request)
                        flush()
                    }
                    val input = socket.getInputStream()
                    val response = ByteArrayOutputStream()
                    val buffer = ByteArray(READ_BUFFER_BYTES)
                    while (response.size() < maxBytes) {
                        ensureActive()
                        val remainingMillis = deadline - SystemClock.elapsedRealtime()
                        if (remainingMillis <= 0) break
                        socket.soTimeout = remainingMillis.coerceAtMost(POLL_SLICE_MILLIS).toInt()
                        val read = try {
                            input.read(buffer, 0, minOf(buffer.size, maxBytes - response.size()))
                        } catch (_: SocketTimeoutException) {
                            continue
                        }
                        if (read < 0) break
                        response.write(buffer, 0, read)
                    }
                    response.toByteArray()
                }
            } catch (_: IOException) {
                null
            }
        }

    private suspend fun wifiNetwork(): WifiNetwork? = cachedWifi ?: findWifiNetwork().also { cachedWifi = it }

    /** The Wi-Fi network: the default one when it is Wi-Fi, else (Wi-Fi without internet, say) any Wi-Fi network with IPv4. */
    private suspend fun findWifiNetwork(): WifiNetwork? {
        val manager = connectivityManager ?: return null
        manager.activeNetwork?.let { network ->
            val capabilities = manager.getNetworkCapabilities(network)
            val isWifi = capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true &&
                capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
            val linkProperties = manager.getLinkProperties(network)
            if (isWifi && linkProperties != null) return WifiNetwork(network, linkProperties)
        }
        return withTimeoutOrNull(NETWORK_LOOKUP_TIMEOUT_MILLIS) {
            callbackFlow {
                val callback = object : ConnectivityManager.NetworkCallback() {
                    override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) {
                        trySend(WifiNetwork(network, linkProperties))
                    }
                }
                val request = NetworkRequest.Builder()
                    .clearCapabilities()
                    .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                    .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
                    .build()
                manager.registerNetworkCallback(request, callback)
                awaitClose { manager.unregisterNetworkCallback(callback) }
            }.first { wifi -> wifi.linkProperties.linkAddresses.any { it.address is Inet4Address } }
        }
    }

    /** A non-blocking IPv4 socket bound to [network], or `null` if the system refuses one. */
    private fun openSocket(network: Network, type: Int, protocol: Int): FileDescriptor? {
        val socket = try {
            Os.socket(OsConstants.AF_INET, type or OsConstants.SOCK_NONBLOCK, protocol)
        } catch (_: ErrnoException) {
            return null
        }
        return try {
            network.bindSocket(socket)
            socket
        } catch (_: IOException) {
            closeQuietly(socket)
            null
        }
    }

    /** Sends a zero-filled echo request on an unprivileged ICMP "ping socket"; the kernel sets its identifier and checksum. */
    private fun openIcmpEcho(network: Network, target: InetAddress): FileDescriptor? {
        val socket = openSocket(network, OsConstants.SOCK_DGRAM, OsConstants.IPPROTO_ICMP) ?: return null
        return try {
            Os.connect(socket, target, 0)
            Os.write(socket, ByteArray(ECHO_PACKET_SIZE).also { it[0] = ICMP_ECHO_REQUEST.toByte() }, 0, ECHO_PACKET_SIZE)
            socket
        } catch (_: ErrnoException) {
            closeQuietly(socket)
            null
        } catch (_: IOException) {
            closeQuietly(socket)
            null
        }
    }

    /**
     * Starts (or, called again once [Os.poll] flags the socket, checks) a non-blocking connection. A
     * second `connect()` reports the outcome: EISCONN once connected, else the error that ended it.
     */
    private fun connect(socket: FileDescriptor, target: InetAddress, port: Int): Answer = try {
        Os.connect(socket, target, port)
        Answer.YES
    } catch (error: ErrnoException) {
        when (error.errno) {
            OsConstants.EINPROGRESS, OsConstants.EALREADY -> Answer.NOT_YET
            // Connected, or refused: a refusal is a reset sent back by the host, so it is there.
            OsConstants.EISCONN, OsConstants.ECONNREFUSED -> Answer.YES
            else -> Answer.NO
        }
    } catch (_: IOException) {
        Answer.NO
    }

    /** What a socket that [Os.poll] flagged says: an echo reply, or a connection accepted or refused, prove the host is up. */
    private fun answer(entry: StructPollfd, target: InetAddress): Answer {
        val port = entry.userData as? Int ?: return readEchoReply(entry.fd)
        return connect(entry.fd, target, port)
    }

    private fun readEchoReply(socket: FileDescriptor): Answer = try {
        val reply = ByteArray(REPLY_BUFFER_SIZE)
        if (Os.read(socket, reply, 0, reply.size) > 0 && reply[0] == ICMP_ECHO_REPLY.toByte()) Answer.YES else Answer.NOT_YET
    } catch (error: ErrnoException) {
        if (error.errno == OsConstants.EAGAIN) Answer.NOT_YET else Answer.NO
    } catch (_: IOException) {
        Answer.NO
    }

    private fun pollFd(socket: FileDescriptor, events: Int, tag: Any) = StructPollfd().apply {
        fd = socket
        this.events = events.toShort()
        userData = tag
    }

    private fun closeQuietly(socket: FileDescriptor) {
        try {
            Os.close(socket)
        } catch (_: ErrnoException) {
            // Nothing left to release.
        }
    }

    private fun millisSince(startNanos: Long): Float = (SystemClock.elapsedRealtimeNanos() - startNanos) / NANOS_PER_MILLI.toFloat()

    /** Only IPv4 literals: building the address from its bytes guarantees no DNS lookup. */
    private fun ipv4Address(address: String): InetAddress? =
        ipv4ToInt(address)?.let { InetAddress.getByAddress(ByteBuffer.allocate(Int.SIZE_BYTES).putInt(it).array()) }

    private class WifiNetwork(val network: Network, val linkProperties: LinkProperties)

    private enum class Answer { YES, NO, NOT_YET }

    private companion object {
        /** Probes (40 at once), name queries (8 hosts × 3), the two multicast listeners and description fetches. */
        const val SOCKET_THREADS = 96
        const val POLL_SLICE_MILLIS = 250L
        const val NETWORK_LOOKUP_TIMEOUT_MILLIS = 1_000L
        const val NANOS_PER_MILLI = 1_000_000L

        /** The largest multicast DNS message (RFC 6762 §17). */
        const val MAX_DATAGRAM_BYTES = 9_000
        const val READ_BUFFER_BYTES = 8_192
        const val ECHO_PACKET_SIZE = 64
        const val REPLY_BUFFER_SIZE = 512
        const val ICMP_ECHO_REQUEST = 8
        const val ICMP_ECHO_REPLY = 0
        const val ICMP_TAG = "icmp"
    }
}
