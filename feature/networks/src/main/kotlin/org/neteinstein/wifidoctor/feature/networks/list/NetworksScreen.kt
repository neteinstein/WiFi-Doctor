package org.neteinstein.wifidoctor.feature.networks.list

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.WifiFind
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.koin.compose.viewmodel.koinViewModel
import org.neteinstein.wifidoctor.core.designsystem.component.AuroraBackground
import org.neteinstein.wifidoctor.core.designsystem.component.EmptyState
import org.neteinstein.wifidoctor.core.designsystem.component.ShimmerPlaceholder
import org.neteinstein.wifidoctor.core.domain.usecase.NetworkSortOrder
import org.neteinstein.wifidoctor.core.model.WifiBand
import org.neteinstein.wifidoctor.core.ui.labelRes
import org.neteinstein.wifidoctor.core.ui.rememberLastUpdatedLabel
import org.neteinstein.wifidoctor.feature.networks.R
import org.neteinstein.wifidoctor.feature.networks.component.NetworkCard

private val LIST_MAX_WIDTH = 720.dp
private const val SHIMMER_ITEMS = 6

@Composable
fun NetworksRoute(
    onNetworkClick: (bssid: String) -> Unit,
    onOpenScanLog: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: NetworksViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val throttledMessage = stringResource(R.string.networks_scan_throttled)

    LifecycleStartEffect(viewModel) {
        viewModel.onStart()
        onStopOrDispose { viewModel.onStop() }
    }
    LaunchedEffect(viewModel) {
        viewModel.scanThrottled.collect { snackbarHostState.showSnackbar(throttledMessage) }
    }

    NetworksScreen(
        state = state,
        snackbarHostState = snackbarHostState,
        onRefresh = viewModel::refresh,
        onQueryChange = viewModel::onQueryChange,
        onBandFilterChange = viewModel::onBandFilterChange,
        onSortOrderChange = viewModel::onSortOrderChange,
        onNetworkClick = onNetworkClick,
        modifier = modifier,
        onOwnedOnlyChange = viewModel::onOwnedOnlyChange,
        onOpenScanLog = onOpenScanLog,
    )
}

@Composable
internal fun NetworksScreen(
    state: NetworksUiState,
    snackbarHostState: SnackbarHostState,
    onRefresh: () -> Unit,
    onQueryChange: (String) -> Unit,
    onBandFilterChange: (WifiBand?) -> Unit,
    onSortOrderChange: (NetworkSortOrder) -> Unit,
    onNetworkClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    onOwnedOnlyChange: (Boolean) -> Unit = {},
    onOpenScanLog: () -> Unit = {},
) {
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    AuroraBackground(modifier = modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0),
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text(stringResource(R.string.networks_title))
                            rememberLastUpdatedLabel(state.lastUpdatedMillis)?.let {
                                Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    },
                    actions = {
                        IconButton(onClick = onOpenScanLog) {
                            Icon(Icons.AutoMirrored.Rounded.ReceiptLong, contentDescription = stringResource(R.string.networks_scan_log))
                        }
                        SortMenu(selected = state.filter.sortOrder, onSelect = onSortOrderChange)
                    },
                    scrollBehavior = scrollBehavior,
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.92f),
                    ),
                )
            },
        ) { padding ->
            PullToRefreshBox(
                isRefreshing = state.isScanning,
                onRefresh = onRefresh,
                modifier = Modifier.padding(padding).fillMaxSize(),
                contentAlignment = Alignment.TopCenter,
            ) {
                LazyColumn(
                    modifier = Modifier.widthIn(max = LIST_MAX_WIDTH).fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item(key = "search") { SearchField(query = state.filter.query, onQueryChange = onQueryChange) }
                    item(key = "filters") {
                        BandFilters(
                            selected = state.filter.band,
                            total = state.totalCount,
                            counts = state.countsByBand,
                            onSelect = onBandFilterChange,
                            ownedOnly = state.filter.ownedOnly.takeIf { state.hasOwnedNetworks },
                            onOwnedOnlyChange = onOwnedOnlyChange,
                        )
                    }
                    when {
                        state.isLoading -> items(SHIMMER_ITEMS) { ShimmerPlaceholder(Modifier.fillMaxWidth().height(110.dp)) }

                        state.networks.isEmpty() -> item(key = "empty") {
                            val noMatch = state.totalCount > 0
                            EmptyState(
                                icon = if (noMatch) Icons.Rounded.SearchOff else Icons.Rounded.WifiFind,
                                title = stringResource(if (noMatch) R.string.networks_no_match_title else R.string.networks_empty_title),
                                message = stringResource(
                                    if (noMatch) R.string.networks_no_match_message else R.string.networks_empty_message,
                                ),
                                modifier = Modifier.fillMaxWidth().animateItem(),
                            )
                        }

                        else -> items(state.networks, key = { it.bssid }) { network ->
                            NetworkCard(
                                network = network,
                                onClick = { onNetworkClick(network.bssid) },
                                isOwned = network.bssid in state.ownedBssids,
                                modifier = Modifier.animateItem(),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchField(query: String, onQueryChange: (String) -> Unit) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = Modifier.fillMaxWidth(),
        placeholder = { Text(stringResource(R.string.networks_search_hint)) },
        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
        trailingIcon = {
            AnimatedContent(targetState = query.isNotEmpty(), label = "clearSearch") { visible ->
                if (visible) {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.networks_clear_search))
                    }
                } else {
                    Box {}
                }
            }
        },
        singleLine = true,
        shape = MaterialTheme.shapes.extraLarge,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        colors = OutlinedTextFieldDefaults.colors(
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
        ),
    )
}

@Composable
private fun BandFilters(
    selected: WifiBand?,
    total: Int,
    counts: Map<WifiBand, Int>,
    onSelect: (WifiBand?) -> Unit,
    ownedOnly: Boolean?,
    onOwnedOnlyChange: (Boolean) -> Unit,
) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        // `null` when the user owns no network: the filter would always be empty.
        if (ownedOnly != null) {
            item {
                FilterChip(
                    selected = ownedOnly,
                    onClick = { onOwnedOnlyChange(!ownedOnly) },
                    label = { Text(stringResource(R.string.networks_filter_mine)) },
                    leadingIcon = {
                        Icon(Icons.Rounded.Home, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize))
                    },
                )
            }
        }
        item {
            FilterChip(
                selected = selected == null,
                onClick = { onSelect(null) },
                label = { Text(stringResource(R.string.networks_filter_all, total)) },
                leadingIcon = if (selected == null) {
                    { Icon(Icons.Rounded.Check, contentDescription = null) }
                } else {
                    null
                },
            )
        }
        items(WifiBand.entries) { band ->
            FilterChip(
                selected = selected == band,
                onClick = { onSelect(if (selected == band) null else band) },
                label = { Text(stringResource(R.string.networks_filter_band, stringResource(band.labelRes), counts[band] ?: 0)) },
                leadingIcon = if (selected == band) {
                    { Icon(Icons.Rounded.Check, contentDescription = null) }
                } else {
                    null
                },
            )
        }
    }
}

@Composable
private fun SortMenu(selected: NetworkSortOrder, onSelect: (NetworkSortOrder) -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = stringResource(R.string.networks_sort))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            NetworkSortOrder.entries.forEach { order ->
                DropdownMenuItem(
                    text = { Text(stringResource(order.labelRes)) },
                    onClick = {
                        onSelect(order)
                        expanded = false
                    },
                    trailingIcon = if (order == selected) {
                        { Icon(Icons.Rounded.Check, contentDescription = null) }
                    } else {
                        null
                    },
                )
            }
        }
    }
}

private val NetworkSortOrder.labelRes: Int
    get() = when (this) {
        NetworkSortOrder.SIGNAL -> R.string.networks_sort_signal
        NetworkSortOrder.NAME -> R.string.networks_sort_name
        NetworkSortOrder.CHANNEL -> R.string.networks_sort_channel
    }
