package org.neteinstein.wifidoctor.feature.router

import org.junit.Test
import org.neteinstein.wifidoctor.core.domain.usecase.GetRouterCatalogueUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.GetRouterChecksUseCase
import org.neteinstein.wifidoctor.core.model.InternetProvider
import org.neteinstein.wifidoctor.core.model.RouterError
import org.neteinstein.wifidoctor.core.model.RouterInfo
import org.neteinstein.wifidoctor.core.model.RouterSession
import org.neteinstein.wifidoctor.core.screenshottesting.SCREENSHOT_NOW_MILLIS
import org.neteinstein.wifidoctor.core.screenshottesting.ScreenshotTest
import org.neteinstein.wifidoctor.core.screenshottesting.TABLET
import org.neteinstein.wifidoctor.core.testing.sampleRouterModel
import org.neteinstein.wifidoctor.core.testing.sampleRouterSnapshot
import org.robolectric.annotation.Config

class RouterScreenshotTest : ScreenshotTest() {
    private val catalogue = GetRouterCatalogueUseCase()()

    /** Read a minute ago, with the checks the app really draws from it. */
    private val status = sampleRouterSnapshot(fetchedAtMillis = SCREENSHOT_NOW_MILLIS - 60_000L).let { snapshot ->
        RouterStatus(snapshot, GetRouterChecksUseCase()(snapshot))
    }

    private val connected = RouterUiState.Connected(
        session = RouterSession(sampleRouterModel(), "192.168.1.1", certificateSha256 = "ab12"),
        status = status,
        hasSavedLogin = true,
    )

    @Test
    fun setup() = snapshotLightAndDark("router_setup") {
        RouterScreen(state = RouterUiState.Setup(RouterForm(catalogue)), onBack = {})
    }

    /** MEO's FiberGateway logs in over Telnet: the form warns that the password travels unencrypted. */
    @Test
    fun wrongPassword() = snapshotLightAndDark("router_wrong_password") {
        val form = RouterForm(
            catalogue = catalogue,
            provider = InternetProvider.MEO,
            model = sampleRouterModel("meo-fibergateway"),
            username = "meo",
            password = "secret",
            error = RouterError.WRONG_CREDENTIALS,
        )
        RouterScreen(state = RouterUiState.Setup(form), onBack = {})
    }

    @Test
    fun needsLocalNetworkAccess() = snapshotLightAndDark("router_needs_access") {
        val form = RouterForm(
            catalogue = catalogue,
            provider = InternetProvider.VODAFONE,
            model = sampleRouterModel(),
            username = "vodafone",
            password = "secret",
            remember = true,
            error = RouterError.NEEDS_LOCAL_NETWORK_ACCESS,
        )
        RouterScreen(state = RouterUiState.Setup(form), onBack = {})
    }

    /** An untested model of a supported family: the list says so. */
    @Test
    fun untestedModel() = snapshotLightAndDark("router_untested_model") {
        val form =
            RouterForm(catalogue = catalogue, provider = InternetProvider.NOS, model = sampleRouterModel("nos-giga-router-wifi6-fibre"))
        RouterScreen(state = RouterUiState.Setup(form), onBack = {})
    }

    @Test
    fun connected() = snapshotLightAndDark("router_connected") {
        RouterScreen(state = connected, onBack = {})
    }

    /** A NOS Sagemcom over plain HTTP: the login is hashed, the data is not encrypted. */
    @Test
    fun loading() = snapshotLightAndDark("router_loading") {
        val session = RouterSession(sampleRouterModel("nos-giga-router-wifi6-fibre"), "192.168.1.1")
        RouterScreen(state = RouterUiState.Connected(session, RouterStatus(), hasSavedLogin = false), onBack = {})
    }

    /** The last read failed: the previous one stays on screen, with how old it is. */
    @Test
    fun stale() = snapshotLightAndDark("router_stale") {
        val session = RouterSession(sampleRouterModel("meo-fibergateway"), "192.168.1.254", isCleartextLogin = true)
        // What a FiberGateway tells over Telnet: devices and the fibre line, no Wi-Fi settings or firmware.
        val snapshot = sampleRouterSnapshot(fetchedAtMillis = SCREENSHOT_NOW_MILLIS - 5 * 60_000L).let {
            it.copy(info = RouterInfo(model = "GR241AG", manufacturer = "Altice Labs"), radios = emptyList())
        }
        val status = RouterStatus(snapshot, GetRouterChecksUseCase()(snapshot), error = RouterError.UNREACHABLE)
        RouterScreen(state = RouterUiState.Connected(session, status, hasSavedLogin = false), onBack = {})
    }

    @Test
    @Config(qualifiers = TABLET)
    fun connectedTablet() = snapshotLightAndDark("router_connected_tablet") {
        RouterScreen(state = connected, onBack = {})
    }
}
