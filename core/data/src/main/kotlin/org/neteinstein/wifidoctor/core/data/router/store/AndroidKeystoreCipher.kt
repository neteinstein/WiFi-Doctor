package org.neteinstein.wifidoctor.core.data.router.store

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.ProviderException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import org.neteinstein.wifidoctor.core.model.ExcludeFromCoverage

/**
 * AES-256-GCM with a key generated inside the Android Keystore: the key material never leaves it (on
 * hardware-backed devices, never leaves the secure hardware), so the stored blob is useless anywhere
 * else, backups included. Output is the 12-byte IV followed by the ciphertext and its tag.
 */
@ExcludeFromCoverage
internal class AndroidKeystoreCipher(private val alias: String = KEY_ALIAS) : SecretCipher {
    override fun encrypt(plain: ByteArray): ByteArray? = keystore {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key(create = true))
        cipher.iv + cipher.doFinal(plain)
    }

    override fun decrypt(sealed: ByteArray): ByteArray? {
        if (sealed.size <= IV_BYTES) return null
        return keystore {
            val key = key(create = false) ?: return@keystore null
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, sealed, 0, IV_BYTES))
            cipher.doFinal(sealed, IV_BYTES, sealed.size - IV_BYTES)
        }
    }

    override fun destroyKey() {
        keystore { keyStore().deleteEntry(alias) }
    }

    /** Runs [block], mapping the many ways the Keystore can fail (a wiped or broken keystore) to `null`. */
    private inline fun <T> keystore(block: () -> T?): T? = try {
        block()
    } catch (_: GeneralSecurityException) {
        null
    } catch (_: IOException) {
        null
    } catch (_: ProviderException) {
        null
    }

    private fun keyStore(): KeyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }

    private fun key(create: Boolean): SecretKey? {
        (keyStore().getKey(alias, null) as? SecretKey)?.let { return it }
        if (!create) return null
        val spec = KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(KEY_BITS)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE).apply { init(spec) }.generateKey()
    }

    private companion object {
        const val KEY_ALIAS = "wifidoctor_router_login"
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_BYTES = 12
        const val TAG_BITS = 128
        const val KEY_BITS = 256
    }
}
