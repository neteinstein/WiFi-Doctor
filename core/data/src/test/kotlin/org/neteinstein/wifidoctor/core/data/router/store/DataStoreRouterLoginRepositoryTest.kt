package org.neteinstein.wifidoctor.core.data.router.store

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import java.io.File
import java.util.Base64
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.neteinstein.wifidoctor.core.model.RouterCredentials
import org.neteinstein.wifidoctor.core.model.SavedRouterLogin

class DataStoreRouterLoginRepositoryTest {
    @get:Rule
    val temporaryFolder: TemporaryFolder = TemporaryFolder.builder().assureDeletion().build()

    private val login = SavedRouterLogin(
        modelId = "vodafone-smart-router-wifi6",
        address = "192.168.1.1",
        credentials = RouterCredentials("vodafone", "hunter2-secret"),
        ssid = "Casa",
        certificateSha256 = "ab".repeat(32),
    )

    /** A stand-in for the Keystore cipher: a reversible scramble with a marker, so foreign blobs fail. */
    private class FakeCipher : SecretCipher {
        var working = true
        var destroyed = 0
        var lastSealed: ByteArray? = null

        override fun encrypt(plain: ByteArray): ByteArray? {
            if (!working) return null
            return (MARKER + plain.map { (it.toInt() xor KEY).toByte() }).toByteArray().also { lastSealed = it }
        }

        override fun decrypt(sealed: ByteArray): ByteArray? {
            if (!working || sealed.size < MARKER.size || sealed.take(MARKER.size) != MARKER) return null
            return sealed.drop(MARKER.size).map { (it.toInt() xor KEY).toByte() }.toByteArray()
        }

        override fun destroyKey() {
            destroyed++
        }

        companion object {
            val MARKER = listOf<Byte>(0x7, 0x1)
            const val KEY = 0x5A
        }
    }

    private val file: File get() = File(temporaryFolder.root, "router_login.preferences_pb")

    private fun TestScope.dataStore(): DataStore<Preferences> = PreferenceDataStoreFactory.create(scope = backgroundScope) { file }

    private fun TestScope.repository(dataStore: DataStore<Preferences>, cipher: SecretCipher) =
        DataStoreRouterLoginRepository(dataStore, cipher, StandardTestDispatcher(testScheduler))

    @Test
    fun `a saved login reads back whole, and is only ever stored sealed`() = runTest {
        val cipher = FakeCipher()
        val repository = repository(dataStore(), cipher)

        assertNull(repository.savedLogin())
        repository.save(login)

        assertEquals(login, repository.savedLogin())
        val stored = String(file.readBytes(), Charsets.ISO_8859_1)
        assertFalse("hunter2-secret" in stored)
        assertFalse("vodafone" in stored)
        assertFalse(Base64.getEncoder().encodeToString("hunter2-secret".toByteArray()) in stored)
        assertEquals(true, Base64.getEncoder().encodeToString(cipher.lastSealed) in stored)
    }

    @Test
    fun `optional fields may be absent`() = runTest {
        val repository = repository(dataStore(), FakeCipher())
        val bare = SavedRouterLogin(modelId = "meo-fibergateway", address = null, credentials = RouterCredentials("meo", "pw"))

        repository.save(bare)

        assertEquals(bare, repository.savedLogin())
    }

    @Test
    fun `without a working key nothing is stored, and an older login is dropped`() = runTest {
        val cipher = FakeCipher()
        val dataStore = dataStore()
        val repository = repository(dataStore, cipher)
        repository.save(login)

        cipher.working = false
        repository.save(login.copy(credentials = RouterCredentials("vodafone", "new-password")))

        assertEquals(emptyMap(), dataStore.data.first().asMap())
        assertFalse(file.exists() && "new-password" in String(file.readBytes(), Charsets.ISO_8859_1))
    }

    @Test
    fun `a login that no longer decrypts is deleted with its key`() = runTest {
        val cipher = FakeCipher()
        val dataStore = dataStore()
        val repository = repository(dataStore, cipher)
        repository.save(login)
        cipher.working = false

        assertNull(repository.savedLogin())

        assertEquals(emptyMap(), dataStore.data.first().asMap())
        assertEquals(1, cipher.destroyed)
    }

    @Test
    fun `stored values that are not a sealed login are deleted`() = runTest {
        val cipher = FakeCipher()
        val dataStore = dataStore()
        val repository = repository(dataStore, cipher)
        val key = stringPreferencesKey("login")
        fun sealed(text: String) = Base64.getEncoder().encodeToString(cipher.encrypt(text.toByteArray())!!)

        listOf(
            "not base64 %%%",
            Base64.getEncoder().encodeToString("plain text".toByteArray()),
            sealed("not json"),
            sealed("[1, 2]"),
            sealed("""{"model": "x", "username": "u"}"""),
            sealed("""{"model": "x", "password": "p"}"""),
            sealed("""{"username": "u", "password": "p"}"""),
        ).forEach { stored ->
            dataStore.edit { it[key] = stored }

            assertNull(repository.savedLogin(), stored)
            assertNull(dataStore.data.first()[key], stored)
        }
    }

    @Test
    fun `clear deletes the login and the key`() = runTest {
        val cipher = FakeCipher()
        val dataStore = dataStore()
        val repository = repository(dataStore, cipher)
        repository.save(login)

        repository.clear()

        assertNull(repository.savedLogin())
        assertEquals(emptyMap(), dataStore.data.first().asMap())
        assertEquals(1, cipher.destroyed)
    }
}
