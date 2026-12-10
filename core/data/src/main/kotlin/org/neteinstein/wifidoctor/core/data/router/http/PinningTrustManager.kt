package org.neteinstein.wifidoctor.core.data.router.http

import java.security.MessageDigest
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import javax.net.ssl.X509TrustManager

/**
 * Trusts a router's self-signed certificate by its fingerprint, as SSH trusts a host key: no
 * authority can vouch for a certificate a home router made for itself, so the app pins the one it saw
 * the first time ([pinnedSha256] `null`) and from then on refuses any other ([pinnedSha256] set),
 * before a single byte of the request is sent.
 */
// A custom trust manager is the point: there is no CA to validate against, and the pin is checked.
@Suppress("CustomX509TrustManager")
internal class PinningTrustManager(private val pinnedSha256: String?) : X509TrustManager {
    /** SHA-256 of the certificate the router presented, in lowercase hex. */
    @Volatile
    var presentedSha256: String? = null
        private set

    /** Whether the router presented another certificate than the pinned one. */
    @Volatile
    var isMismatch: Boolean = false
        private set

    override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
        val leaf = chain?.firstOrNull() ?: throw CertificateException("The router presented no certificate")
        val fingerprint = sha256(leaf.encoded)
        presentedSha256 = fingerprint
        if (pinnedSha256 != null && !pinnedSha256.equals(fingerprint, ignoreCase = true)) {
            isMismatch = true
            throw CertificateException("The router's certificate is not the pinned one")
        }
    }

    override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?): Unit =
        throw CertificateException("Only used to check the router")

    override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()

    companion object {
        fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    }
}
