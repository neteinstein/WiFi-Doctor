package org.neteinstein.wifidoctor.core.domain.usecase

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeoutOrNull
import org.neteinstein.wifidoctor.core.domain.repository.ConnectionRepository
import org.neteinstein.wifidoctor.core.domain.repository.NetworkDevicesRepository
import org.neteinstein.wifidoctor.core.domain.repository.RouterLoginRepository
import org.neteinstein.wifidoctor.core.domain.repository.RouterRepository
import org.neteinstein.wifidoctor.core.domain.router.RouterAddressPolicy
import org.neteinstein.wifidoctor.core.domain.router.RouterCatalogue
import org.neteinstein.wifidoctor.core.model.InternetProvider
import org.neteinstein.wifidoctor.core.model.RouterCredentials
import org.neteinstein.wifidoctor.core.model.RouterError
import org.neteinstein.wifidoctor.core.model.RouterModel
import org.neteinstein.wifidoctor.core.model.RouterResult
import org.neteinstein.wifidoctor.core.model.RouterSession
import org.neteinstein.wifidoctor.core.model.RouterSnapshot
import org.neteinstein.wifidoctor.core.model.SavedRouterLogin

/** The routers the user can pick from, per provider, in the order the catalogue lists them. */
class GetRouterCatalogueUseCase {
    operator fun invoke(): Map<InternetProvider, List<RouterModel>> = RouterCatalogue.models.groupBy { it.provider }

    fun find(modelId: String): RouterModel? = RouterCatalogue.find(modelId)
}

/** A remembered login, its model, and whether the phone is on the Wi-Fi network it was saved on. */
data class SavedRouter(val model: RouterModel, val login: SavedRouterLogin, val isOnSavedNetwork: Boolean)

/**
 * The router login the user asked to remember, or `null`. [SavedRouter.isOnSavedNetwork] is only
 * `true` when the current Wi-Fi network's name is known and is the one the login was saved on: only
 * then may the app log in without the user asking.
 */
class GetSavedRouterLoginUseCase(private val logins: RouterLoginRepository, private val connection: ConnectionRepository) {
    suspend operator fun invoke(): SavedRouter? {
        val saved = logins.savedLogin() ?: return null
        val model = RouterCatalogue.find(saved.modelId) ?: return null
        val ssid = connection.currentSsid()
        return SavedRouter(model, saved, isOnSavedNetwork = ssid != null && ssid == saved.ssid)
    }
}

/** The connected Wi-Fi network's name, or `null` when unknown (Android hides it without location access). */
internal suspend fun ConnectionRepository.currentSsid(): String? =
    withTimeoutOrNull(SSID_LOOKUP_TIMEOUT_MILLIS) { connectedNetwork.first() }?.ssid

private const val SSID_LOOKUP_TIMEOUT_MILLIS = 1_000L

/**
 * Logs in to the user's router. Refuses anything that is not on the current Wi-Fi network before a
 * single byte leaves the phone, then remembers the login (encrypted) only if the user asked to.
 */
class ConnectToRouterUseCase(
    private val network: NetworkDevicesRepository,
    private val connection: ConnectionRepository,
    private val router: RouterRepository,
    private val logins: RouterLoginRepository,
) {
    /** [address] is what the user typed, or `null`/blank for the Wi-Fi network's router. */
    suspend operator fun invoke(
        model: RouterModel,
        address: String?,
        credentials: RouterCredentials,
        remember: Boolean,
    ): RouterResult<RouterSession> {
        if (!model.isSupported) return RouterResult.Failure(RouterError.UNSUPPORTED_MODEL)
        val subnet = network.localSubnet() ?: return RouterResult.Failure(RouterError.NOT_ON_WIFI)
        if (!network.hasLocalNetworkAccess()) return RouterResult.Failure(RouterError.NEEDS_LOCAL_NETWORK_ACCESS)
        val target = RouterAddressPolicy.resolve(subnet, address) ?: return RouterResult.Failure(RouterError.ADDRESS_OUTSIDE_NETWORK)
        val typed = address?.trim()?.takeIf { it.isNotEmpty() }
        val ssid = connection.currentSsid()
        // The certificate pinned with a remembered login of this very router, on this very network.
        val pin = logins.savedLogin()
            ?.takeIf { it.modelId == model.id && it.address == typed && it.ssid != null && it.ssid == ssid }
            ?.certificateSha256
        val result = router.connect(model, target, credentials, pin)
        if (result is RouterResult.Success) {
            if (remember) {
                logins.save(SavedRouterLogin(model.id, typed, credentials, ssid = ssid, certificateSha256 = result.value.certificateSha256))
            } else {
                logins.clear()
            }
        }
        return result
    }
}

/** The router the app is logged in to, if any. */
class ObserveRouterSessionUseCase(private val router: RouterRepository) {
    operator fun invoke(): StateFlow<RouterSession?> = router.session
}

/**
 * Reads the router now and then every [REFRESH_MILLIS] while collected. Stops after an answer that
 * another try cannot fix (the password changed, the router locked logins), so the app never keeps
 * knocking on a router that is refusing it.
 */
class ObserveRouterStatusUseCase(private val router: RouterRepository) {
    operator fun invoke(refreshMillis: Long = REFRESH_MILLIS): Flow<RouterResult<RouterSnapshot>> = flow {
        while (true) {
            val result = router.snapshot()
            emit(result)
            if (result is RouterResult.Failure && result.error in FINAL_ERRORS) break
            delay(refreshMillis)
        }
    }

    companion object {
        const val REFRESH_MILLIS = 30_000L

        val FINAL_ERRORS = setOf(
            RouterError.WRONG_CREDENTIALS,
            RouterError.LOCKED_OUT,
            RouterError.UNSUPPORTED_FIRMWARE,
            RouterError.UNSUPPORTED_MODEL,
            RouterError.NEEDS_LOCAL_NETWORK_ACCESS,
            RouterError.NETWORK_CHANGED,
            RouterError.ADDRESS_OUTSIDE_NETWORK,
            RouterError.CERTIFICATE_CHANGED,
        )
    }
}

/** Logs out of the router and, if asked, forgets the remembered login too. */
class DisconnectFromRouterUseCase(private val router: RouterRepository, private val logins: RouterLoginRepository) {
    suspend operator fun invoke(forgetLogin: Boolean) {
        router.disconnect()
        if (forgetLogin) logins.clear()
    }
}
