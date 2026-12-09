package org.neteinstein.wifidoctor.feature.router

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.neteinstein.wifidoctor.core.domain.router.RouterCatalogue
import org.neteinstein.wifidoctor.core.domain.usecase.ConnectToRouterUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.DisconnectFromRouterUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.GetRouterCatalogueUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.GetRouterChecksUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.GetSavedRouterLoginUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.ObserveRouterSessionUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.ObserveRouterStatusUseCase
import org.neteinstein.wifidoctor.core.model.InternetProvider
import org.neteinstein.wifidoctor.core.model.RouterCredentials
import org.neteinstein.wifidoctor.core.model.RouterError
import org.neteinstein.wifidoctor.core.model.RouterResult
import org.neteinstein.wifidoctor.core.model.SavedRouterLogin
import org.neteinstein.wifidoctor.core.testing.FakeConnectionRepository
import org.neteinstein.wifidoctor.core.testing.FakeNetworkDevicesRepository
import org.neteinstein.wifidoctor.core.testing.FakeRouterLoginRepository
import org.neteinstein.wifidoctor.core.testing.FakeRouterRepository
import org.neteinstein.wifidoctor.core.testing.MainDispatcherRule
import org.neteinstein.wifidoctor.core.testing.collectInBackground
import org.neteinstein.wifidoctor.core.testing.sampleRouterModel
import org.neteinstein.wifidoctor.core.testing.sampleRouterSnapshot
import org.neteinstein.wifidoctor.core.testing.testConnectedNetwork

@OptIn(ExperimentalCoroutinesApi::class)
class RouterViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val network = FakeNetworkDevicesRepository()
    private val connection = FakeConnectionRepository(testConnectedNetwork(ssid = "Casa"))
    private val router = FakeRouterRepository()
    private val logins = FakeRouterLoginRepository()
    private val wifi6 = sampleRouterModel()
    private val credentials = RouterCredentials("admin", "secret")

    private fun newViewModel() = RouterViewModel(
        GetRouterCatalogueUseCase(),
        GetSavedRouterLoginUseCase(logins, connection),
        ConnectToRouterUseCase(network, connection, router, logins),
        ObserveRouterSessionUseCase(router),
        ObserveRouterStatusUseCase(router),
        DisconnectFromRouterUseCase(router, logins),
        GetRouterChecksUseCase(),
    )

    private fun TestScope.viewModel() = newViewModel().also {
        collectInBackground(it.uiState)
        runCurrent()
    }

    private val RouterViewModel.form: RouterForm get() = assertIs<RouterUiState.Setup>(uiState.value).form
    private val RouterViewModel.connected: RouterUiState.Connected get() = assertIs<RouterUiState.Connected>(uiState.value)

    private fun RouterViewModel.fillIn(password: String = "secret", remember: Boolean = false) {
        onSelectProvider(InternetProvider.VODAFONE)
        onSelectModel(wifi6)
        onUsernameChange("admin")
        onPasswordChange(password)
        onRememberChange(remember)
    }

    @Test
    fun `loads before showing anything, then the empty form`() = runTest {
        val viewModel = newViewModel()
        assertEquals(RouterUiState.Loading, viewModel.uiState.value)

        collectInBackground(viewModel.uiState)
        runCurrent()

        with(viewModel.form) {
            assertEquals(InternetProvider.entries.toSet(), catalogue.keys)
            assertNull(provider)
            assertEquals(emptyList(), models)
            assertFalse(canConnect)
            assertFalse(hasSavedLogin)
        }
    }

    @Test
    fun `picking a provider lists its routers, and a model fills in its default user`() = runTest {
        val viewModel = viewModel()

        viewModel.onSelectProvider(InternetProvider.VODAFONE)
        assertEquals(RouterCatalogue.models.filter { it.provider == InternetProvider.VODAFONE }, viewModel.form.models)

        viewModel.onSelectModel(wifi6)
        assertEquals("vodafone", viewModel.form.username)
        assertEquals("", viewModel.form.address, "an empty address means the Wi-Fi network's router")

        viewModel.onSelectProvider(InternetProvider.MEO)
        assertNull(viewModel.form.model)
        assertEquals("", viewModel.form.username, "the other provider's default user is dropped")

        viewModel.onSelectModel(sampleRouterModel("meo-fibergateway"))
        assertEquals("meo", viewModel.form.username)
        viewModel.onSelectModel(sampleRouterModel("meo-fibergateway-wifi6"))
        assertEquals("", viewModel.form.username, "a model without a default user")
    }

    @Test
    fun `a user the person typed survives picking another model or provider`() = runTest {
        val viewModel = viewModel()
        viewModel.onSelectProvider(InternetProvider.VODAFONE)
        viewModel.onSelectModel(wifi6)
        viewModel.onUsernameChange("admin")

        viewModel.onSelectModel(sampleRouterModel("vodafone-smart-router-2"))
        assertEquals("admin", viewModel.form.username)
        viewModel.onSelectProvider(InternetProvider.NOS)
        assertEquals("admin", viewModel.form.username)
        viewModel.onSelectProvider(InternetProvider.NOS)
        assertEquals(InternetProvider.NOS, viewModel.form.provider)
    }

    @Test
    fun `connecting needs a supported model, a user and a password`() = runTest {
        val viewModel = viewModel()
        viewModel.fillIn()
        assertTrue(viewModel.form.canConnect)

        viewModel.onUsernameChange("  ")
        assertFalse(viewModel.form.canConnect)
        viewModel.onUsernameChange("admin")
        viewModel.onPasswordChange("")
        assertFalse(viewModel.form.canConnect)
        viewModel.onPasswordChange("secret")
        viewModel.onSelectModel(sampleRouterModel("vodafone-ultra-hub"))
        assertFalse(viewModel.form.canConnect)
    }

    @Test
    fun `a successful login shows the router and forgets the password unless asked to remember it`() = runTest {
        val viewModel = viewModel()
        viewModel.onAddressChange(" 192.168.1.1 ")
        viewModel.fillIn()

        viewModel.connect()
        runCurrent()

        with(viewModel.connected) {
            assertEquals("192.168.1.1", session.address)
            assertEquals(sampleRouterSnapshot(), status.snapshot)
            assertEquals(GetRouterChecksUseCase()(sampleRouterSnapshot()), status.checks)
            assertNull(status.error)
            assertFalse(hasSavedLogin)
        }
        assertEquals(listOf("192.168.1.1" to credentials), router.logins)
        assertNull(logins.login)

        viewModel.disconnect(forget = false)
        runCurrent()
        with(viewModel.form) {
            assertEquals("", password)
            assertEquals("admin", username)
            assertFalse(isConnecting)
        }
    }

    @Test
    fun `a remembered login keeps the password and can be forgotten`() = runTest {
        val viewModel = viewModel()
        viewModel.fillIn(remember = true)

        viewModel.connect()
        runCurrent()

        assertTrue(viewModel.connected.hasSavedLogin)
        assertEquals(SavedRouterLogin(wifi6.id, null, credentials, ssid = "Casa"), logins.login)

        viewModel.disconnect(forget = false)
        runCurrent()
        assertEquals("secret", viewModel.form.password)
        assertTrue(viewModel.form.hasSavedLogin)
        assertEquals(wifi6.id, logins.login?.modelId)

        viewModel.disconnect(forget = true)
        runCurrent()
        with(viewModel.form) {
            assertEquals("", password)
            assertFalse(remember)
            assertFalse(hasSavedLogin)
        }
        assertNull(logins.login)
    }

    @Test
    fun `a wrong password is said once and never retried`() = runTest {
        val viewModel = viewModel()
        viewModel.fillIn(password = "wrong")

        viewModel.connect()
        runCurrent()
        advanceTimeBy(5 * ObserveRouterStatusUseCase.REFRESH_MILLIS)

        with(viewModel.form) {
            assertEquals(RouterError.WRONG_CREDENTIALS, error)
            assertFalse(isConnecting)
            assertEquals("wrong", password)
        }
        assertEquals(1, router.logins.size)

        viewModel.onPasswordChange("secret")
        assertNull(viewModel.form.error, "typing again clears the error")
    }

    @Test
    fun `asks for local network access instead of logging in without it`() = runTest {
        network.localNetworkAccess = false
        val viewModel = viewModel()
        viewModel.fillIn()

        viewModel.connect()
        runCurrent()
        assertEquals(RouterError.NEEDS_LOCAL_NETWORK_ACCESS, viewModel.form.error)
        assertEquals(0, router.logins.size)

        network.localNetworkAccess = true
        viewModel.connect()
        runCurrent()
        assertEquals("192.168.1.1", viewModel.connected.session.address)
    }

    @Test
    fun `connect does nothing without a model`() = runTest {
        val viewModel = viewModel()
        viewModel.connect()
        runCurrent()
        assertEquals(0, router.logins.size)
        assertIs<RouterUiState.Setup>(viewModel.uiState.value)
    }

    @Test
    fun `a remembered login logs in by itself on the network it was saved on`() = runTest {
        logins.login = SavedRouterLogin(wifi6.id, null, credentials, ssid = "Casa")

        val viewModel = viewModel()

        assertEquals(1, router.logins.size)
        with(viewModel.connected) {
            assertTrue(hasSavedLogin)
            assertEquals(wifi6, session.model)
        }
    }

    @Test
    fun `on another network a remembered login only fills in the form`() = runTest {
        logins.login = SavedRouterLogin(wifi6.id, "192.168.1.254", credentials, ssid = "Casa")
        connection.connectedNetwork.value = testConnectedNetwork(ssid = "Café")

        val viewModel = viewModel()

        assertEquals(0, router.logins.size)
        with(viewModel.form) {
            assertEquals(InternetProvider.VODAFONE, provider)
            assertEquals(wifi6, model)
            assertEquals("192.168.1.254", address)
            assertEquals("admin", username)
            assertEquals("secret", password)
            assertTrue(remember)
            assertTrue(hasSavedLogin)
            assertTrue(canConnect)
        }
    }

    @Test
    fun `polls the router, and reads again on request`() = runTest {
        val viewModel = viewModel()
        viewModel.fillIn()
        viewModel.connect()
        runCurrent()
        assertEquals(1, router.reads)

        advanceTimeBy(ObserveRouterStatusUseCase.REFRESH_MILLIS + 1)
        assertEquals(2, router.reads)

        viewModel.refresh()
        runCurrent()
        assertEquals(3, router.reads)
    }

    @Test
    fun `a failed read keeps the last snapshot on screen with the reason`() = runTest {
        val later = sampleRouterSnapshot(fetchedAtMillis = 2_000L)
        router.snapshots = listOf(
            RouterResult.Success(sampleRouterSnapshot()),
            RouterResult.Failure(RouterError.UNREACHABLE),
            RouterResult.Success(later),
        )
        val viewModel = viewModel()
        viewModel.fillIn()
        viewModel.connect()
        runCurrent()

        advanceTimeBy(ObserveRouterStatusUseCase.REFRESH_MILLIS + 1)
        with(viewModel.connected.status) {
            assertEquals(sampleRouterSnapshot(), snapshot)
            assertEquals(RouterError.UNREACHABLE, error)
            assertFalse(isLoading)
        }

        advanceTimeBy(ObserveRouterStatusUseCase.REFRESH_MILLIS)
        with(viewModel.connected.status) {
            assertEquals(later, snapshot)
            assertNull(error)
        }
    }

    @Test
    fun `polling stops when the router starts refusing the login`() = runTest {
        router.snapshots = listOf(RouterResult.Failure(RouterError.WRONG_CREDENTIALS))
        val viewModel = viewModel()
        viewModel.fillIn()
        viewModel.connect()
        runCurrent()

        with(viewModel.connected.status) {
            assertNull(snapshot)
            assertEquals(RouterError.WRONG_CREDENTIALS, error)
            assertEquals(emptyList(), checks)
        }
        advanceTimeBy(10 * ObserveRouterStatusUseCase.REFRESH_MILLIS)
        assertEquals(1, router.reads)
    }

    @Test
    fun `a status without a snapshot or an error is loading`() {
        assertTrue(RouterStatus().isLoading)
        assertFalse(RouterStatus(error = RouterError.UNREACHABLE).isLoading)
        assertFalse(RouterStatus(sampleRouterSnapshot()).isLoading)
    }

    @Test
    fun `the form never prints the password`() {
        val form = RouterForm(provider = InternetProvider.NOS, username = "admin", password = "hunter2")

        assertFalse("hunter2" in form.toString())
        assertTrue("password=***" in form.toString())
        assertEquals(form, form.copy())
        assertEquals(form.hashCode(), form.copy().hashCode())
        assertNotEquals(form, form.copy(password = "other"))
        assertNotEquals(form, form.copy(error = RouterError.UNREACHABLE))
        assertFalse(form.equals("form"))
        val catalogue = GetRouterCatalogueUseCase()()
        assertEquals(catalogue, RouterForm(catalogue).copy(provider = InternetProvider.MEO).catalogue)
    }
}
