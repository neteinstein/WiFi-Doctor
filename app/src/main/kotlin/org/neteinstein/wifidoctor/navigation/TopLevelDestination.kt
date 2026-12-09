package org.neteinstein.wifidoctor.navigation

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation3.runtime.NavKey
import org.neteinstein.wifidoctor.R
import org.neteinstein.wifidoctor.feature.dashboard.navigation.DashboardRoute
import org.neteinstein.wifidoctor.feature.mynetworks.navigation.MyNetworksRoute
import org.neteinstein.wifidoctor.feature.networks.navigation.NetworksRoute
import org.neteinstein.wifidoctor.feature.settings.navigation.SettingsRoute

enum class TopLevelDestination(val route: NavKey, val icon: ImageVector, val selectedIcon: ImageVector, @param:StringRes val label: Int) {
    DASHBOARD(DashboardRoute, Icons.Outlined.Radar, Icons.Rounded.Radar, R.string.nav_dashboard),
    NETWORKS(NetworksRoute, Icons.Outlined.Wifi, Icons.Rounded.Wifi, R.string.nav_networks),
    MY_NETWORKS(MyNetworksRoute, Icons.Outlined.Home, Icons.Rounded.Home, R.string.nav_my_networks),
    SETTINGS(SettingsRoute, Icons.Outlined.Settings, Icons.Rounded.Settings, R.string.nav_settings),
    ;

    companion object {
        val START = DASHBOARD

        fun fromRoute(route: NavKey): TopLevelDestination? = entries.firstOrNull { it.route == route }
    }
}
