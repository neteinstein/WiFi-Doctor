@file:ExcludeFromCoverage

package com.neteinstein.wifidoctor.ui

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import androidx.navigation3.ui.NavDisplay
import com.neteinstein.wifidoctor.core.designsystem.theme.WifiDoctorMotion
import com.neteinstein.wifidoctor.core.model.ExcludeFromCoverage
import com.neteinstein.wifidoctor.core.ui.LocalAnimatedVisibilityScope
import com.neteinstein.wifidoctor.core.ui.LocalSharedTransitionScope
import com.neteinstein.wifidoctor.core.ui.component.WifiPermissionGate
import com.neteinstein.wifidoctor.feature.dashboard.DashboardRoute as DashboardScreenRoute
import com.neteinstein.wifidoctor.feature.dashboard.navigation.DashboardRoute
import com.neteinstein.wifidoctor.feature.devices.DevicesRoute as DevicesScreenRoute
import com.neteinstein.wifidoctor.feature.devices.navigation.DevicesRoute
import com.neteinstein.wifidoctor.feature.mynetworks.MyNetworksRoute as MyNetworksScreenRoute
import com.neteinstein.wifidoctor.feature.mynetworks.navigation.MyNetworksRoute
import com.neteinstein.wifidoctor.feature.networks.detail.NetworkDetailRoute as NetworkDetailScreenRoute
import com.neteinstein.wifidoctor.feature.networks.list.NetworksRoute as NetworksScreenRoute
import com.neteinstein.wifidoctor.feature.networks.navigation.NetworkDetailRoute
import com.neteinstein.wifidoctor.feature.networks.navigation.NetworksRoute
import com.neteinstein.wifidoctor.feature.settings.SettingsRoute as SettingsScreenRoute
import com.neteinstein.wifidoctor.feature.settings.navigation.SettingsRoute
import com.neteinstein.wifidoctor.feature.tracker.SignalTrackerRoute as SignalTrackerScreenRoute
import com.neteinstein.wifidoctor.feature.tracker.navigation.SignalTrackerRoute
import com.neteinstein.wifidoctor.navigation.AppNavigator
import com.neteinstein.wifidoctor.navigation.TopLevelDestination

/**
 * App shell: adaptive navigation (bottom bar on phones, rail on tablets/foldables/landscape)
 * around a Navigation 3 back stack with shared element transitions.
 */
@Composable
fun WifiDoctorApp(versionName: String, modifier: Modifier = Modifier) {
    val backStack = rememberNavBackStack(TopLevelDestination.START.route)
    val navigator = remember(backStack) { AppNavigator(backStack) }
    val currentTopLevel = navigator.currentTopLevel

    NavigationSuiteScaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        navigationSuiteItems = {
            TopLevelDestination.entries.forEach { destination ->
                val selected = destination == currentTopLevel
                item(
                    selected = selected,
                    onClick = { navigator.navigateTo(destination) },
                    icon = { Icon(if (selected) destination.selectedIcon else destination.icon, contentDescription = null) },
                    label = { Text(stringResource(destination.label)) },
                )
            }
        },
    ) {
        SharedTransitionLayout {
            CompositionLocalProvider(LocalSharedTransitionScope provides this) {
                NavDisplay(
                    backStack = backStack,
                    onBack = { navigator.goBack() },
                    entryDecorators = listOf(
                        rememberSaveableStateHolderNavEntryDecorator(),
                        rememberViewModelStoreNavEntryDecorator(),
                    ),
                    transitionSpec = { fadeThrough() },
                    popTransitionSpec = { fadeThrough() },
                    predictivePopTransitionSpec = { fadeThrough() },
                    entryProvider = entryProvider {
                        entry<DashboardRoute> {
                            AnimatedScope {
                                WifiPermissionGate {
                                    DashboardScreenRoute(
                                        onOpenNetworks = { navigator.navigateTo(TopLevelDestination.NETWORKS) },
                                        onOpenMyNetworks = { navigator.navigateTo(TopLevelDestination.MY_NETWORKS) },
                                        onOpenSignalTracker = { navigator.navigate(SignalTrackerRoute()) },
                                        onOpenDevices = { navigator.navigate(DevicesRoute) },
                                    )
                                }
                            }
                        }
                        entry<NetworksRoute> {
                            AnimatedScope {
                                WifiPermissionGate {
                                    NetworksScreenRoute(onNetworkClick = { bssid -> navigator.navigate(NetworkDetailRoute(bssid)) })
                                }
                            }
                        }
                        entry<NetworkDetailRoute> { key ->
                            AnimatedScope {
                                NetworkDetailScreenRoute(
                                    bssid = key.bssid,
                                    onBack = { navigator.goBack() },
                                    onTrackSignal = { navigator.navigate(SignalTrackerRoute(key.bssid)) },
                                )
                            }
                        }
                        entry<SignalTrackerRoute> { key ->
                            AnimatedScope {
                                WifiPermissionGate {
                                    SignalTrackerScreenRoute(bssid = key.bssid, onBack = { navigator.goBack() })
                                }
                            }
                        }
                        entry<DevicesRoute> {
                            AnimatedScope {
                                // Finding devices needs no location: only the local network permission, asked on the screen.
                                DevicesScreenRoute(
                                    onBack = { navigator.goBack() },
                                    onOpenSignalTracker = { navigator.navigate(SignalTrackerRoute()) },
                                )
                            }
                        }
                        entry<MyNetworksRoute> {
                            AnimatedScope {
                                WifiPermissionGate { MyNetworksScreenRoute() }
                            }
                        }
                        entry<SettingsRoute> {
                            AnimatedScope { SettingsScreenRoute(versionName = versionName) }
                        }
                    },
                )
            }
        }
    }
}

/** Exposes the current entry's animation scope to feature screens for shared element transitions. */
@Composable
private fun AnimatedScope(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalAnimatedVisibilityScope provides LocalNavAnimatedContentScope.current, content = content)
}

/** Material "fade through": the outgoing screen fades quickly, the incoming one fades and scales in. */
private fun fadeThrough(): ContentTransform = (
    fadeIn(tween(WifiDoctorMotion.MEDIUM_MILLIS, delayMillis = FADE_OUT_MILLIS)) +
        scaleIn(
            tween(WifiDoctorMotion.MEDIUM_MILLIS, delayMillis = FADE_OUT_MILLIS, easing = WifiDoctorMotion.EmphasizedDecelerate),
            initialScale = 0.94f,
        )
    ).togetherWith(
    fadeOut(tween(FADE_OUT_MILLIS)) + scaleOut(tween(FADE_OUT_MILLIS), targetScale = 0.98f),
)

private const val FADE_OUT_MILLIS = 120
