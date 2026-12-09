package org.neteinstein.wifidoctor.core.testing

import kotlinx.coroutines.flow.MutableStateFlow
import org.neteinstein.wifidoctor.core.domain.repository.RouterLoginRepository
import org.neteinstein.wifidoctor.core.domain.repository.RouterRepository
import org.neteinstein.wifidoctor.core.domain.router.RouterCatalogue
import org.neteinstein.wifidoctor.core.model.RouterAccessType
import org.neteinstein.wifidoctor.core.model.RouterClient
import org.neteinstein.wifidoctor.core.model.RouterClientLink
import org.neteinstein.wifidoctor.core.model.RouterCredentials
import org.neteinstein.wifidoctor.core.model.RouterError
import org.neteinstein.wifidoctor.core.model.RouterInfo
import org.neteinstein.wifidoctor.core.model.RouterLine
import org.neteinstein.wifidoctor.core.model.RouterModel
import org.neteinstein.wifidoctor.core.model.RouterRadio
import org.neteinstein.wifidoctor.core.model.RouterResult
import org.neteinstein.wifidoctor.core.model.RouterSession
import org.neteinstein.wifidoctor.core.model.RouterSnapshot
import org.neteinstein.wifidoctor.core.model.SavedRouterLogin
import org.neteinstein.wifidoctor.core.model.WifiBand

/**
 * A router that accepts [acceptedCredentials] and answers [snapshots] in turn (the last one repeats).
 * Records every login attempt, so tests can check the app never retries a rejected password.
 */
class FakeRouterRepository(
    var acceptedCredentials: RouterCredentials = RouterCredentials("admin", "secret"),
    var snapshots: List<RouterResult<RouterSnapshot>> = listOf(RouterResult.Success(sampleRouterSnapshot())),
    var connectError: RouterError? = null,
    var certificateSha256: String? = null,
) : RouterRepository {
    override val session = MutableStateFlow<RouterSession?>(null)

    val logins = mutableListOf<Pair<String, RouterCredentials>>()
    val pins = mutableListOf<String?>()
    var reads = 0
        private set
    var disconnects = 0
        private set

    override suspend fun connect(
        model: RouterModel,
        address: String,
        credentials: RouterCredentials,
        pinnedCertificateSha256: String?,
    ): RouterResult<RouterSession> {
        logins += address to credentials
        pins += pinnedCertificateSha256
        connectError?.let { return RouterResult.Failure(it) }
        if (credentials != acceptedCredentials) return RouterResult.Failure(RouterError.WRONG_CREDENTIALS)
        return RouterResult.Success(RouterSession(model, address, certificateSha256).also { session.value = it })
    }

    override suspend fun snapshot(): RouterResult<RouterSnapshot> {
        if (session.value == null) return RouterResult.Failure(RouterError.UNREACHABLE)
        val result = snapshots[reads.coerceAtMost(snapshots.lastIndex)]
        reads++
        return result
    }

    override suspend fun disconnect() {
        disconnects++
        session.value = null
    }
}

/** Keeps the remembered login in memory, as the encrypted store would. */
class FakeRouterLoginRepository(var login: SavedRouterLogin? = null) : RouterLoginRepository {
    var clears = 0
        private set

    override suspend fun savedLogin(): SavedRouterLogin? = login

    override suspend fun save(login: SavedRouterLogin) {
        this.login = login
    }

    override suspend fun clear() {
        clears++
        login = null
    }
}

/** A Vodafone Wi-Fi 6 router, the catalogue's own entry. */
fun sampleRouterModel(id: String = "vodafone-smart-router-wifi6"): RouterModel = requireNotNull(RouterCatalogue.find(id))

/**
 * A fibre router with a few things worth fixing: a 40 MHz 2.4 GHz channel, a DFS 5 GHz channel, a
 * weak client and a close one on 2.4 GHz.
 */
fun sampleRouterSnapshot(fetchedAtMillis: Long = 1_000L): RouterSnapshot = RouterSnapshot(
    info = RouterInfo(model = "HG8247X6-8N", manufacturer = "Huawei", firmware = "V5R020C10S230", uptimeSeconds = 3 * 86_400L + 4 * 3_600L),
    line = RouterLine(accessType = RouterAccessType.FIBRE, isUp = true, opticalRxDbm = -19.4, opticalTxDbm = 2.3),
    radios = listOf(
        RouterRadio(
            band = WifiBand.GHZ_2_4,
            isEnabled = true,
            channel = 6,
            isAutoChannel = true,
            widthMhz = 40,
            isAutoWidth = false,
            transmitPowerPercent = 100,
            standards = listOf("b", "g", "n", "ax"),
            ssids = listOf("Casa"),
        ),
        RouterRadio(
            band = WifiBand.GHZ_5,
            isEnabled = true,
            channel = 100,
            isAutoChannel = true,
            widthMhz = 80,
            isAutoWidth = false,
            transmitPowerPercent = 100,
            standards = listOf("a", "n", "ac", "ax"),
            ssids = listOf("Casa-5G"),
        ),
    ),
    clients = listOf(
        RouterClient("AA:BB:CC:00:00:01", "192.168.1.10", "Pixel 9", RouterClientLink.WIFI, WifiBand.GHZ_5, -48, 1_200_000, 866_000),
        RouterClient("AA:BB:CC:00:00:02", "192.168.1.11", "Living room TV", RouterClientLink.WIFI, WifiBand.GHZ_2_4, -52, 72_000, 65_000),
        RouterClient("AA:BB:CC:00:00:03", "192.168.1.12", "Garden camera", RouterClientLink.WIFI, WifiBand.GHZ_2_4, -81, 6_500, 1_000),
        RouterClient("AA:BB:CC:00:00:04", "192.168.1.2", "NAS", RouterClientLink.ETHERNET),
        RouterClient("AA:BB:CC:00:00:05", "192.168.1.30", "Old tablet", RouterClientLink.WIFI, isActive = false),
    ),
    fetchedAtMillis = fetchedAtMillis,
)
