package com.neteinstein.wifidoctor.navigation

import androidx.navigation3.runtime.NavKey
import com.neteinstein.wifidoctor.feature.dashboard.navigation.DashboardRoute
import com.neteinstein.wifidoctor.feature.networks.navigation.NetworkDetailRoute
import com.neteinstein.wifidoctor.feature.networks.navigation.NetworksRoute
import com.neteinstein.wifidoctor.feature.settings.navigation.SettingsRoute
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test

class AppNavigatorTest {
    private val backStack = mutableListOf<NavKey>()
    private val navigator = AppNavigator(backStack)

    @Test
    fun `starts on the dashboard`() {
        assertEquals(listOf<NavKey>(DashboardRoute), backStack)
        assertEquals(TopLevelDestination.DASHBOARD, navigator.currentTopLevel)
    }

    @Test
    fun `keeps an existing back stack`() {
        val restored = mutableListOf<NavKey>(DashboardRoute, SettingsRoute)
        AppNavigator(restored)
        assertEquals(listOf<NavKey>(DashboardRoute, SettingsRoute), restored)
    }

    @Test
    fun `switching tabs keeps the start destination at the bottom`() {
        navigator.navigateTo(TopLevelDestination.NETWORKS)
        navigator.navigate(NetworkDetailRoute("aa"))
        assertEquals(TopLevelDestination.NETWORKS, navigator.currentTopLevel)

        navigator.navigateTo(TopLevelDestination.SETTINGS)
        assertEquals(listOf(DashboardRoute, SettingsRoute), backStack)

        navigator.navigateTo(TopLevelDestination.SETTINGS)
        assertEquals(listOf(DashboardRoute, SettingsRoute), backStack)

        navigator.navigateTo(TopLevelDestination.DASHBOARD)
        assertEquals(listOf<NavKey>(DashboardRoute), backStack)
    }

    @Test
    fun `recovers when the start destination is missing`() {
        val stack = mutableListOf<NavKey>(NetworksRoute)
        AppNavigator(stack).navigateTo(TopLevelDestination.SETTINGS)
        assertEquals(listOf(DashboardRoute, SettingsRoute), stack)
    }

    @Test
    fun `back pops until the root`() {
        navigator.navigateTo(TopLevelDestination.NETWORKS)
        navigator.navigate(NetworkDetailRoute("aa"))

        assertTrue(navigator.goBack())
        assertEquals(listOf(DashboardRoute, NetworksRoute), backStack)
        assertTrue(navigator.goBack())
        assertFalse(navigator.goBack())
        assertEquals(listOf<NavKey>(DashboardRoute), backStack)
    }

    @Test
    fun `maps routes to tabs`() {
        assertEquals(TopLevelDestination.SETTINGS, TopLevelDestination.fromRoute(SettingsRoute))
        assertEquals(null, TopLevelDestination.fromRoute(NetworkDetailRoute("aa")))
    }
}
