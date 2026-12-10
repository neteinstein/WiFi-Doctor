package org.neteinstein.wifidoctor.feature.mynetworks

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.koin.compose.viewmodel.koinViewModel
import org.neteinstein.wifidoctor.core.designsystem.component.AuroraBackground
import org.neteinstein.wifidoctor.core.designsystem.component.SectionHeader
import org.neteinstein.wifidoctor.core.designsystem.component.ShimmerPlaceholder
import org.neteinstein.wifidoctor.core.model.NetworkKey
import org.neteinstein.wifidoctor.core.model.OptimizationTip
import org.neteinstein.wifidoctor.core.ui.component.MeasuringCard
import org.neteinstein.wifidoctor.core.ui.component.OptimizationTipCard
import org.neteinstein.wifidoctor.feature.mynetworks.component.HealthHeroCard
import org.neteinstein.wifidoctor.feature.mynetworks.component.IntroCard
import org.neteinstein.wifidoctor.feature.mynetworks.component.NetworkOwnershipRow

private val CONTENT_MAX_WIDTH = 720.dp

@Composable
fun MyNetworksRoute(modifier: Modifier = Modifier, viewModel: MyNetworksViewModel = koinViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LifecycleStartEffect(viewModel) {
        viewModel.onStart()
        onStopOrDispose { viewModel.onStop() }
    }
    MyNetworksScreen(state = state, onOwnedChange = viewModel::setOwned, modifier = modifier)
}

@Composable
internal fun MyNetworksScreen(state: MyNetworksUiState, onOwnedChange: (NetworkKey, Boolean) -> Unit, modifier: Modifier = Modifier) {
    AuroraBackground(modifier = modifier.fillMaxSize()) {
        Scaffold(
            containerColor = Color.Transparent,
            // A transparent container has no content colour of its own: text on the background follows the theme.
            contentColor = MaterialTheme.colorScheme.onBackground,
            contentWindowInsets = WindowInsets(0),
            topBar = {
                TopAppBar(
                    title = { Text(stringResource(R.string.mynetworks_title)) },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                )
            },
        ) { padding ->
            Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                LazyColumn(
                    modifier = Modifier.widthIn(max = CONTENT_MAX_WIDTH).fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (state.isLoading) {
                        loading()
                    } else {
                        content(state, onOwnedChange)
                    }
                }
            }
        }
    }
}

private fun LazyListScope.loading() {
    item(key = "loading-hero") { ShimmerPlaceholder(Modifier.fillMaxWidth().height(180.dp)) }
    items(count = 4, key = { "loading-$it" }) { ShimmerPlaceholder(Modifier.fillMaxWidth().height(72.dp)) }
}

private fun LazyListScope.content(state: MyNetworksUiState, onOwnedChange: (NetworkKey, Boolean) -> Unit) {
    val report = state.report
    item(key = "hero") {
        if (report.hasOwnedNetworks) {
            HealthHeroCard(report = report, modifier = Modifier.animateItem())
        } else {
            IntroCard(
                connected = state.connectedCandidate,
                onClaim = { onOwnedChange(it, true) },
                modifier = Modifier.animateItem(),
            )
        }
    }

    // Tips from too few scans are shown, but flagged: the first scan alone is often wrong about the best channel.
    if (report.hasOwnedNetworks && !state.stability.isSettled) {
        item(key = "measuring") { MeasuringCard(stability = state.stability, modifier = Modifier.animateItem()) }
    }

    if (report.tips.isNotEmpty()) {
        item(key = "tips-header") {
            SectionHeader(
                title = stringResource(R.string.mynetworks_tips_title),
                subtitle = stringResource(R.string.mynetworks_tips_subtitle),
                modifier = Modifier.animateItem().padding(top = 8.dp),
            )
        }
        items(report.tips, key = { it.itemKey }) { tip ->
            OptimizationTipCard(
                tip = tip,
                bandNetworks = if (tip is OptimizationTip.Move) state.bandNetworks[tip.network.band].orEmpty() else emptyList(),
                modifier = Modifier.animateItem(),
            )
        }
    }

    if (report.hasOwnedNetworks) {
        item(key = "owned-header") {
            SectionHeader(
                title = stringResource(R.string.mynetworks_owned_title),
                subtitle = stringResource(R.string.mynetworks_owned_subtitle),
                modifier = Modifier.animateItem().padding(top = 8.dp),
            )
        }
        items(report.networks, key = { it.group.key.itemKey }) { network ->
            NetworkOwnershipRow(
                group = network.group,
                isOwned = true,
                isConnected = network.group.key == state.connectedKey,
                tipCount = network.tips.size,
                onOwnedChange = { onOwnedChange(network.group.key, it) },
                modifier = Modifier.animateItem(),
            )
        }
    }

    if (state.candidates.isNotEmpty()) {
        item(key = "candidates-header") {
            SectionHeader(
                title = stringResource(R.string.mynetworks_candidates_title),
                subtitle = stringResource(R.string.mynetworks_candidates_subtitle),
                modifier = Modifier.animateItem().padding(top = 8.dp),
            )
        }
        items(state.candidates, key = { it.group.key.itemKey }) { candidate ->
            NetworkOwnershipRow(
                group = candidate.group,
                isOwned = false,
                isConnected = candidate.isConnected,
                tipCount = 0,
                onOwnedChange = { onOwnedChange(candidate.group.key, it) },
                modifier = Modifier.animateItem(),
            )
        }
    } else if (!report.hasOwnedNetworks) {
        item(key = "nothing-nearby") {
            Text(
                text = stringResource(R.string.mynetworks_nothing_nearby),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.animateItem().padding(8.dp),
            )
        }
    }
}

/** One tip per kind per access point, so this is unique and survives rescans. */
private val OptimizationTip.itemKey: String get() = "tip-${this::class.simpleName}-${network.bssid}"
