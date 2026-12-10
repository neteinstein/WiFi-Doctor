package org.neteinstein.wifidoctor.core.data.router.http

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.neteinstein.wifidoctor.core.model.ExcludeFromCoverage
import org.neteinstein.wifidoctor.core.model.ipv4ToInt

/**
 * TCP and TLS sockets to the router, bound to the Wi-Fi [Network] (never mobile data, even when Wi-Fi
 * is not the default network), to IPv4 literals only: no name is ever resolved. Only moves bytes; the
 * protocols and the pin check are unit tested elsewhere.
 */
@ExcludeFromCoverage
internal class AndroidRouterSocketFactory(context: Context, private val ioDispatcher: CoroutineDispatcher) : RouterSocketFactory {
    private val connectivityManager: ConnectivityManager? = context.getSystemService(ConnectivityManager::class.java)

    override suspend fun connect(address: String, port: Int, tls: RouterTls?): RouterConnection = withContext(ioDispatcher) {
        val network = wifiNetwork() ?: return@withContext RouterConnection.Unreachable
        val target = ipv4(address) ?: return@withContext RouterConnection.Unreachable
        val plain = try {
            network.socketFactory.createSocket().apply {
                tcpNoDelay = true
                connect(InetSocketAddress(target, port), CONNECT_TIMEOUT_MILLIS)
            }
        } catch (_: IOException) {
            return@withContext RouterConnection.Unreachable
        }
        if (tls == null) return@withContext RouterConnection.Open(JavaRouterSocket(plain, certificateSha256 = null, ioDispatcher))
        val trust = PinningTrustManager(tls.pinnedSha256)
        try {
            val context = SSLContext.getInstance("TLS").apply { init(null, arrayOf(trust), null) }
            val secure = context.socketFactory.createSocket(plain, address, port, true) as SSLSocket
            secure.soTimeout = CONNECT_TIMEOUT_MILLIS
            secure.startHandshake()
            RouterConnection.Open(JavaRouterSocket(secure, trust.presentedSha256, ioDispatcher))
        } catch (_: Exception) {
            // Any handshake failure: a changed certificate, or no TLS on that port.
            plain.closeQuietly()
            if (trust.isMismatch) RouterConnection.CertificateMismatch else RouterConnection.Unreachable
        }
    }

    override suspend fun wifiConnectionId(): Long? = withContext(ioDispatcher) { wifiNetwork()?.networkHandle }

    /** The Wi-Fi network: the default one when it is Wi-Fi, else any connected Wi-Fi network. */
    private fun wifiNetwork(): Network? {
        val manager = connectivityManager ?: return null
        fun Network.isWifi(): Boolean {
            val capabilities = manager.getNetworkCapabilities(this) ?: return false
            return capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
                capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
        }
        manager.activeNetwork?.takeIf { it.isWifi() }?.let { return it }
        @Suppress("DEPRECATION") // The only synchronous way to list networks; a callback would do for one lookup.
        return manager.allNetworks.firstOrNull { it.isWifi() }
    }

    private fun ipv4(address: String): InetAddress? {
        val value = ipv4ToInt(address) ?: return null
        return InetAddress.getByAddress(
            ByteArray(IPV4_BYTES) { index ->
                (value ushr ((IPV4_BYTES - 1 - index) * Byte.SIZE_BITS)).toByte()
            },
        )
    }

    private companion object {
        const val CONNECT_TIMEOUT_MILLIS = 5_000
        const val IPV4_BYTES = 4
    }
}

/** A blocking socket used from the IO dispatcher, read in short slices so cancellation is honoured. */
@ExcludeFromCoverage
private class JavaRouterSocket(
    private val socket: Socket,
    override val certificateSha256: String?,
    private val ioDispatcher: CoroutineDispatcher,
) : RouterSocket {
    override suspend fun write(bytes: ByteArray): Boolean = withContext(ioDispatcher) {
        try {
            socket.getOutputStream().apply {
                write(bytes)
                flush()
            }
            true
        } catch (_: IOException) {
            false
        }
    }

    override suspend fun read(buffer: ByteArray): Int? = withContext(ioDispatcher) {
        try {
            socket.soTimeout = READ_SLICE_MILLIS
            val input = socket.getInputStream()
            var count: Int? = null
            while (count == null) {
                count = try {
                    input.read(buffer)
                } catch (_: SocketTimeoutException) {
                    currentCoroutineContext().ensureActive()
                    null
                }
            }
            count
        } catch (_: IOException) {
            null
        }
    }

    override fun close() = socket.closeQuietly()

    private companion object {
        const val READ_SLICE_MILLIS = 500
    }
}

private fun Socket.closeQuietly() {
    try {
        close()
    } catch (_: IOException) {
        // Already closed.
    }
}
