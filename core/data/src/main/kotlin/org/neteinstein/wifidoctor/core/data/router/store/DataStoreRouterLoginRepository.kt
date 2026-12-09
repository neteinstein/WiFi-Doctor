package org.neteinstein.wifidoctor.core.data.router.store

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import java.util.Base64
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import org.neteinstein.wifidoctor.core.domain.repository.RouterLoginRepository
import org.neteinstein.wifidoctor.core.model.RouterCredentials
import org.neteinstein.wifidoctor.core.model.SavedRouterLogin

/** Encrypts and decrypts small secrets; `null` when it cannot (no key, a tampered or foreign blob). */
internal interface SecretCipher {
    fun encrypt(plain: ByteArray): ByteArray?

    fun decrypt(sealed: ByteArray): ByteArray?

    /** Deletes the key, so whatever it sealed can never be read again. */
    fun destroyKey()
}

/**
 * The remembered router login, only ever written encrypted by [cipher] (an Android Keystore key that
 * never leaves the device), in a DataStore file of its own that backups leave out. Nothing is stored
 * unless the user ticked "remember"; a blob that no longer decrypts (key gone, say after a restore on
 * another device) is deleted rather than kept around.
 */
internal class DataStoreRouterLoginRepository(
    private val dataStore: DataStore<Preferences>,
    private val cipher: SecretCipher,
    private val ioDispatcher: CoroutineDispatcher,
) : RouterLoginRepository {
    override suspend fun savedLogin(): SavedRouterLogin? = withContext(ioDispatcher) {
        val stored = dataStore.data.first()[LOGIN_KEY] ?: return@withContext null
        val login = decode(stored)
        if (login == null) clear()
        login
    }

    override suspend fun save(login: SavedRouterLogin) = withContext(ioDispatcher) {
        val sealed = cipher.encrypt(encode(login).toByteArray(Charsets.UTF_8))
        // Without a working key the login is not remembered: never store it in the clear.
        dataStore.edit { preferences ->
            if (sealed != null) preferences[LOGIN_KEY] = Base64.getEncoder().encodeToString(sealed) else preferences.remove(LOGIN_KEY)
        }
        Unit
    }

    /** Deletes the stored login and the key that sealed it. */
    override suspend fun clear() = withContext(ioDispatcher) {
        dataStore.edit { it.remove(LOGIN_KEY) }
        cipher.destroyKey()
    }

    private fun decode(stored: String): SavedRouterLogin? {
        val sealed = try {
            Base64.getDecoder().decode(stored)
        } catch (_: IllegalArgumentException) {
            return null
        }
        val plain = cipher.decrypt(sealed) ?: return null
        val json = try {
            Json.parseToJsonElement(String(plain, Charsets.UTF_8)) as? JsonObject
        } catch (_: SerializationException) {
            null
        } ?: return null
        fun text(key: String) = (json[key] as? JsonPrimitive)?.contentOrNull
        val modelId = text(MODEL) ?: return null
        val username = text(USERNAME) ?: return null
        val password = text(PASSWORD) ?: return null
        return SavedRouterLogin(
            modelId = modelId,
            address = text(ADDRESS),
            credentials = RouterCredentials(username, password),
            ssid = text(SSID),
            certificateSha256 = text(CERTIFICATE),
        )
    }

    private fun encode(login: SavedRouterLogin): String = buildJsonObject {
        put(MODEL, login.modelId)
        put(ADDRESS, login.address)
        put(USERNAME, login.credentials.username)
        put(PASSWORD, login.credentials.password)
        put(SSID, login.ssid)
        put(CERTIFICATE, login.certificateSha256)
    }.toString()

    companion object {
        /** The DataStore file, left out of backups by `data_extraction_rules.xml` (it is not in the include list). */
        const val FILE_NAME = "router_login"
        private val LOGIN_KEY = stringPreferencesKey("login")
        private const val MODEL = "model"
        private const val ADDRESS = "address"
        private const val USERNAME = "username"
        private const val PASSWORD = "password"
        private const val SSID = "ssid"
        private const val CERTIFICATE = "certificate"
    }
}
