package org.neteinstein.wifidoctor.core.domain.usecase

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.neteinstein.wifidoctor.core.domain.repository.ConnectionRepository
import org.neteinstein.wifidoctor.core.domain.router.RouterCatalogue
import org.neteinstein.wifidoctor.core.model.ConnectedNetwork
import org.neteinstein.wifidoctor.core.model.InternetProvider
import org.neteinstein.wifidoctor.core.model.RouterCredentials
import org.neteinstein.wifidoctor.core.model.RouterError
import org.neteinstein.wifidoctor.core.model.RouterResult
import org.neteinstein.wifidoctor.core.model.SavedRouterLogin
import org.neteinstein.wifidoctor.core.testing.FakeConnectionRepository
import org.neteinstein.wifidoctor.core.testing.FakeNetworkDevicesRepository
import org.neteinstein.wifidoctor.core.testing.FakeRouterLoginRepository
import org.neteinstein.wifidoctor.core.testing.FakeRouterRepository
import org.neteinstein.wifidoctor.core.testing.sampleRouterModel
import org.neteinstein.wifidoctor.core.testing.sampleRouterSnapshot
import org.neteinstein.wifidoctor.core.testing.testConnectedNetwork

@OptIn(ExperimentalCoroutinesApi::class)
class RouterUseCasesTest {
    private val network = FakeNetworkDevicesRepository()
    private val connection = FakeConnectionRepository(testConnectedNetwork(ssid = "Casa"))
    private val router = FakeRouterRepository(certificateSha256 = "ab12")
    private val logins = FakeRouterLoginRepository()
    private val connect = ConnectToRouterUseCase(network, connection, router, logins)
    private val model = sampleRouterModel()
    private val credentials = RouterCredentials("admin", "secret")

    @Test
    fun `the catalogue is grouped by provider, in catalogue order`() {
        val catalogue = GetRouterCatalogueUseCase()()

        assertEquals(InternetProvider.entries.toSet(), catalogue.keys)
        assertEquals(RouterCatalogue.models, catalogue.values.flatten().sortedBy { RouterCatalogue.models.indexOf(it) })
        assertEquals(RouterCatalogue.models.filter { it.provider == InternetProvider.MEO }, catalogue[InternetProvider.MEO])
        assertEquals(model, GetRouterCatalogueUseCase().find(model.id))
        assertNull(GetRouterCatalogueUseCase().find("nope"))
    }

    @Test
    fun `a remembered login is offered with its model, and only logs in by itself on its own network`() = runTest {
        val getSaved = GetSavedRouterLoginUseCase(logins, connection)
        assertNull(getSaved())

        logins.login = SavedRouterLogin(model.id, null, credentials, ssid = "Casa")
        with(getSaved()!!) {
            assertEquals(model, this.model)
            assertEquals(credentials, login.credentials)
            assertTrue(isOnSavedNetwork)
        }

        connection.connectedNetwork.value = testConnectedNetwork(ssid = "Neighbour")
        assertFalse(getSaved()!!.isOnSavedNetwork)

        connection.connectedNetwork.value = testConnectedNetwork(ssid = null)
        logins.login = SavedRouterLogin(model.id, null, credentials, ssid = null)
        assertFalse(getSaved()!!.isOnSavedNetwork, "an unknown network name never matches")

        connection.connectedNetwork.value = null
        assertFalse(getSaved()!!.isOnSavedNetwork)
    }

    @Test
    fun `a remembered login of a model no longer in the catalogue is ignored`() = runTest {
        logins.login = SavedRouterLogin("retired-model", null, credentials, ssid = "Casa")

        assertNull(GetSavedRouterLoginUseCase(logins, connection)())
    }

    @Test
    fun `the network name lookup gives up when the connection never reports`() = runTest {
        val silent = object : ConnectionRepository {
            override val connectedNetwork = flow<ConnectedNetwork?> { awaitCancellation() }
        }
        logins.login = SavedRouterLogin(model.id, null, credentials, ssid = "Casa")

        assertFalse(GetSavedRouterLoginUseCase(logins, silent)()!!.isOnSavedNetwork)
        assertEquals(1_000L, currentTime)
    }

    @Test
    fun `logs in to the Wi-Fi network's router when no address is typed`() = runTest {
        val result = connect(model, address = "  ", credentials, remember = false)

        assertIs<RouterResult.Success<*>>(result)
        assertEquals(listOf("192.168.1.1" to credentials), router.logins)
        assertEquals("192.168.1.1", router.session.value?.address)
    }

    @Test
    fun `logs in to a typed address on the Wi-Fi subnet`() = runTest {
        connect(model, address = "192.168.1.254", credentials, remember = false)

        assertEquals("192.168.1.254", router.logins.single().first)
    }

    @Test
    fun `nothing leaves the phone for an unsupported model, off Wi-Fi, without local access or off the subnet`() = runTest {
        val unsupported = RouterCatalogue.models.first { !it.isSupported }
        assertEquals(RouterResult.Failure(RouterError.UNSUPPORTED_MODEL), connect(unsupported, null, credentials, remember = true))

        assertEquals(RouterResult.Failure(RouterError.ADDRESS_OUTSIDE_NETWORK), connect(model, "8.8.8.8", credentials, remember = true))
        assertEquals(RouterResult.Failure(RouterError.ADDRESS_OUTSIDE_NETWORK), connect(model, "router.example.com", credentials, true))

        network.localNetworkAccess = false
        assertEquals(RouterResult.Failure(RouterError.NEEDS_LOCAL_NETWORK_ACCESS), connect(model, null, credentials, remember = true))

        network.subnet = null
        assertEquals(RouterResult.Failure(RouterError.NOT_ON_WIFI), connect(model, null, credentials, remember = true))

        assertEquals(emptyList(), router.logins)
        assertNull(logins.login)
    }

    @Test
    fun `remembers the login with its network and certificate only when asked`() = runTest {
        connect(model, address = null, credentials, remember = true)

        assertEquals(SavedRouterLogin(model.id, null, credentials, ssid = "Casa", certificateSha256 = "ab12"), logins.login)

        connect(model, address = "192.168.1.1", credentials, remember = false)
        assertNull(logins.login)
        assertEquals(1, logins.clears)
    }

    @Test
    fun `a typed address is remembered as typed`() = runTest {
        connect(model, address = " 192.168.1.254 ", credentials, remember = true)

        assertEquals("192.168.1.254", logins.login?.address)
    }

    @Test
    fun `a failed login keeps whatever was remembered`() = runTest {
        val saved = SavedRouterLogin(model.id, null, credentials, ssid = "Casa")
        logins.login = saved

        val result = connect(model, null, RouterCredentials("admin", "wrong"), remember = false)

        assertEquals(RouterResult.Failure(RouterError.WRONG_CREDENTIALS), result)
        assertSame(saved, logins.login)
        assertEquals(0, logins.clears)
    }

    @Test
    fun `the pinned certificate is reused only for the same router on the same network`() = runTest {
        val saved = SavedRouterLogin(model.id, null, credentials, ssid = "Casa", certificateSha256 = "pinned")

        logins.login = saved
        connect(model, null, credentials, remember = true)
        assertEquals("pinned", router.pins.last())

        logins.login = saved
        connect(sampleRouterModel("vodafone-smart-router-2"), null, credentials, remember = true)
        assertNull(router.pins.last(), "another model")

        logins.login = saved
        connect(model, "192.168.1.254", credentials, remember = true)
        assertNull(router.pins.last(), "another address")

        logins.login = saved.copy(ssid = null)
        connect(model, null, credentials, remember = true)
        assertNull(router.pins.last(), "saved without a network name")

        logins.login = saved
        connection.connectedNetwork.value = testConnectedNetwork(ssid = "Neighbour")
        connect(model, null, credentials, remember = true)
        assertNull(router.pins.last(), "another network")

        logins.login = saved
        connection.connectedNetwork.value = testConnectedNetwork(ssid = null)
        connect(model, null, credentials, remember = true)
        assertNull(router.pins.last(), "network name unknown")
    }

    @Test
    fun `the session is the repository's`() {
        assertSame(router.session, ObserveRouterSessionUseCase(router)())
    }

    @Test
    fun `status is read at once, then every refresh period`() = runTest {
        router.connect(model, "192.168.1.1", credentials)
        router.snapshots = listOf(
            RouterResult.Success(sampleRouterSnapshot(1)),
            RouterResult.Failure(RouterError.UNREACHABLE),
            RouterResult.Success(sampleRouterSnapshot(3)),
        )

        val results = ObserveRouterStatusUseCase(router)().take(3).toList()

        assertEquals(router.snapshots, results)
        assertEquals(2 * ObserveRouterStatusUseCase.REFRESH_MILLIS, currentTime)
        assertEquals(30_000L, ObserveRouterStatusUseCase.REFRESH_MILLIS)
    }

    @Test
    fun `status polling stops on an answer another try cannot fix`() = runTest {
        ObserveRouterStatusUseCase.FINAL_ERRORS.forEach { error ->
            val router = FakeRouterRepository(snapshots = listOf(RouterResult.Success(sampleRouterSnapshot()), RouterResult.Failure(error)))
            router.connect(model, "192.168.1.1", credentials)
            val start = currentTime

            val results = ObserveRouterStatusUseCase(router)(refreshMillis = 10L).toList()

            assertEquals(RouterResult.Failure(error), results.last(), error.name)
            assertEquals(2, results.size, error.name)
            assertEquals(10L, currentTime - start, error.name)
        }
    }

    @Test
    fun `status polling carries on through passing trouble`() = runTest {
        router.connect(model, "192.168.1.1", credentials)
        val passing = RouterError.entries - ObserveRouterStatusUseCase.FINAL_ERRORS
        assertEquals(setOf(RouterError.NOT_ON_WIFI, RouterError.UNREACHABLE, RouterError.TOO_MANY_SESSIONS), passing.toSet())
        passing.forEach { error ->
            router.snapshots = listOf(RouterResult.Failure(error))

            assertEquals(List(3) { RouterResult.Failure(error) }, ObserveRouterStatusUseCase(router)(refreshMillis = 10L).take(3).toList())
        }
        assertTrue(RouterError.CERTIFICATE_CHANGED in ObserveRouterStatusUseCase.FINAL_ERRORS)
    }

    @Test
    fun `disconnecting keeps the remembered login unless asked to forget it`() = runTest {
        router.connect(model, "192.168.1.1", credentials)
        logins.login = SavedRouterLogin(model.id, null, credentials, ssid = "Casa")
        val disconnect = DisconnectFromRouterUseCase(router, logins)

        disconnect(forgetLogin = false)
        assertNull(router.session.value)
        assertEquals(1, router.disconnects)
        assertEquals(model.id, logins.login?.modelId)

        disconnect(forgetLogin = true)
        assertEquals(2, router.disconnects)
        assertNull(logins.login)
        assertEquals(1, logins.clears)
    }
}
