package org.neteinstein.wifidoctor.core.data.router.http

import io.mockk.every
import io.mockk.mockk
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test

class PinningTrustManagerTest {
    private val certificate = mockk<X509Certificate> { every { encoded } returns byteArrayOf(1, 2, 3) }
    private val other = mockk<X509Certificate> { every { encoded } returns "abc".toByteArray() }

    @Test
    fun `fingerprints in lowercase hex SHA-256`() {
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", PinningTrustManager.sha256("abc".toByteArray()))
    }

    @Test
    fun `trusts and records the first certificate when nothing is pinned`() {
        val manager = PinningTrustManager(pinnedSha256 = null)

        manager.checkServerTrusted(arrayOf(certificate, other), "RSA")

        assertEquals(CERTIFICATE_SHA256, manager.presentedSha256)
        assertFalse(manager.isMismatch)
    }

    @Test
    fun `trusts the pinned certificate whatever the pin's case`() {
        val manager = PinningTrustManager(CERTIFICATE_SHA256.uppercase())

        manager.checkServerTrusted(arrayOf(certificate), "ECDHE_RSA")

        assertFalse(manager.isMismatch)
        assertEquals(CERTIFICATE_SHA256, manager.presentedSha256)
    }

    @Test
    fun `refuses any other certificate than the pinned one`() {
        val manager = PinningTrustManager(CERTIFICATE_SHA256)

        assertFailsWith<CertificateException> { manager.checkServerTrusted(arrayOf(other), "RSA") }

        assertTrue(manager.isMismatch)
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", manager.presentedSha256)
    }

    @Test
    fun `refuses a handshake without a certificate`() {
        val manager = PinningTrustManager(null)

        assertFailsWith<CertificateException> { manager.checkServerTrusted(null, "RSA") }
        assertFailsWith<CertificateException> { manager.checkServerTrusted(emptyArray(), "RSA") }
        assertNull(manager.presentedSha256)
        assertFalse(manager.isMismatch)
    }

    @Test
    fun `is only ever used to check the router`() {
        val manager = PinningTrustManager(null)

        assertFailsWith<CertificateException> { manager.checkClientTrusted(arrayOf(certificate), "RSA") }
        assertTrue(manager.acceptedIssuers.isEmpty())
    }

    private companion object {
        /** `hashlib.sha256(bytes([1, 2, 3])).hexdigest()`. */
        const val CERTIFICATE_SHA256 = "039058c6f2c0cb492c533b0a4d14ef77cc0f78abccced5287d84a1a2011cfb81"
    }
}
