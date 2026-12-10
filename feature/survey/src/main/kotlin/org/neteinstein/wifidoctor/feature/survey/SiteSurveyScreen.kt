package org.neteinstein.wifidoctor.feature.survey

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AddLocationAlt
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel
import org.neteinstein.wifidoctor.core.designsystem.component.AuroraBackground
import org.neteinstein.wifidoctor.core.designsystem.component.EnterAnimation
import org.neteinstein.wifidoctor.core.designsystem.component.Pill
import org.neteinstein.wifidoctor.core.designsystem.component.SectionHeader
import org.neteinstein.wifidoctor.core.designsystem.component.WifiDoctorCard
import org.neteinstein.wifidoctor.core.designsystem.theme.tabularNumbers
import org.neteinstein.wifidoctor.core.model.Coverage
import org.neteinstein.wifidoctor.core.model.PlacementSimulation
import org.neteinstein.wifidoctor.core.model.PlanPoint
import org.neteinstein.wifidoctor.core.model.SignalStrength
import org.neteinstein.wifidoctor.core.ui.R as CoreUiR
import org.neteinstein.wifidoctor.core.ui.color
import org.neteinstein.wifidoctor.feature.survey.component.FloorPlanCanvas
import org.neteinstein.wifidoctor.feature.survey.component.decodeFloorPlan
import org.neteinstein.wifidoctor.feature.survey.component.rememberFloorPlan
import org.neteinstein.wifidoctor.feature.survey.component.signalColor
import org.neteinstein.wifidoctor.feature.survey.component.signalColorStops

private val CONTENT_MAX_WIDTH = 720.dp
private const val PERCENT = 100

/** Callbacks of the survey screen. */
data class SiteSurveyActions(
    val onSelectTool: (SurveyTool) -> Unit = {},
    val onTapPlan: (PlanPoint) -> Unit = {},
    val onSuggestSpot: () -> Unit = {},
    val onUndo: () -> Unit = {},
    val onClear: () -> Unit = {},
    val onPickFloorPlan: () -> Unit = {},
    val onRemoveFloorPlan: () -> Unit = {},
)

@Composable
fun SiteSurveyRoute(onBack: () -> Unit, modifier: Modifier = Modifier, viewModel: SiteSurveyViewModel = koinViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val notConnected = stringResource(R.string.survey_not_connected_snackbar)
    LifecycleStartEffect(viewModel) {
        viewModel.onStart()
        onStopOrDispose { }
    }
    LaunchedEffect(viewModel) {
        viewModel.event.collect { event ->
            when (event) {
                SiteSurveyEvent.NotConnected -> snackbarHostState.showSnackbar(notConnected)
            }
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                val image = decodeFloorPlan(context, uri.toString()) ?: return@launch
                viewModel.onSetFloorPlan(uri.toString(), image.width.toFloat() / image.height)
            }
        }
    }
    SiteSurveyScreen(
        state = state,
        floorPlan = rememberFloorPlan(state.survey.floorPlanUri),
        onBack = onBack,
        modifier = modifier,
        snackbarHostState = snackbarHostState,
        actions = SiteSurveyActions(
            onSelectTool = viewModel::onSelectTool,
            onTapPlan = viewModel::onTapPlan,
            onSuggestSpot = viewModel::onSuggestSpot,
            onUndo = viewModel::onUndo,
            onClear = viewModel::onClear,
            onPickFloorPlan = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            onRemoveFloorPlan = { viewModel.onSetFloorPlan(null) },
        ),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SiteSurveyScreen(
    state: SiteSurveyUiState,
    floorPlan: ImageBitmap?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    actions: SiteSurveyActions = SiteSurveyActions(),
) {
    var confirmClear by rememberSaveable { mutableStateOf(false) }
    AuroraBackground(modifier = modifier.fillMaxSize()) {
        Scaffold(
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onBackground,
            contentWindowInsets = WindowInsets(0),
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    title = { Text(stringResource(R.string.survey_title)) },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.survey_back))
                        }
                    },
                    actions = {
                        IconButton(onClick = actions.onUndo, enabled = state.survey.points.isNotEmpty()) {
                            Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = stringResource(R.string.survey_undo))
                        }
                        IconButton(onClick = { confirmClear = true }, enabled = !state.survey.isEmpty) {
                            Icon(Icons.Rounded.DeleteSweep, contentDescription = stringResource(R.string.survey_clear))
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                )
            },
        ) { padding ->
            Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                SurveyContent(state, floorPlan, actions)
            }
        }
    }
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(stringResource(R.string.survey_clear_title)) },
            text = { Text(stringResource(R.string.survey_clear_message)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmClear = false
                    actions.onClear()
                }) { Text(stringResource(R.string.survey_clear_confirm)) }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text(stringResource(R.string.survey_cancel)) } },
        )
    }
}

@Composable
private fun SurveyContent(state: SiteSurveyUiState, floorPlan: ImageBitmap?, actions: SiteSurveyActions) {
    Column(
        modifier = Modifier
            .widthIn(max = CONTENT_MAX_WIDTH)
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        EnterAnimation(index = 0) { LiveCard(state) }
        EnterAnimation(index = 1) { PlanCard(state, floorPlan, actions) }
        AnimatedVisibility(visible = state.tool == SurveyTool.SIMULATE) {
            SimulationCard(state.simulation, state.canSimulate)
        }
        EnterAnimation(index = 2) { CoverageCard(state, actions.onSuggestSpot) }
        EnterAnimation(index = 3) { FloorPlanCard(hasPlan = state.survey.floorPlanUri != null, actions) }
        EnterAnimation(index = 4) { HowToCard() }
    }
}

@Composable
private fun LiveCard(state: SiteSurveyUiState) {
    val live = state.live
    WifiDoctorCard(contentPadding = 16.dp) {
        AnimatedContent(targetState = live, contentKey = { it == null }, label = "live") { reading ->
            if (reading == null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.WifiOff, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(stringResource(R.string.survey_not_connected_title), style = MaterialTheme.typography.titleMedium)
                        Text(
                            stringResource(R.string.survey_not_connected_message),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                val strength = SignalStrength.fromRssi(reading.rssiDbm)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(14.dp).background(signalColor(reading.rssiDbm, signalColorStops()), CircleShape),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            reading.ssid ?: stringResource(R.string.survey_hidden_network),
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            stringResource(R.string.survey_live_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            stringResource(CoreUiR.string.core_ui_dbm, reading.rssiDbm),
                            style = MaterialTheme.typography.titleLarge.tabularNumbers,
                            color = strength.color(),
                        )
                        Text(
                            stringResource(R.string.survey_snr, reading.snrDb),
                            style = MaterialTheme.typography.labelMedium.tabularNumbers,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlanCard(state: SiteSurveyUiState, floorPlan: ImageBitmap?, actions: SiteSurveyActions) {
    WifiDoctorCard(contentPadding = 12.dp) {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            SurveyTool.entries.forEachIndexed { index, tool ->
                SegmentedButton(
                    selected = state.tool == tool,
                    onClick = { actions.onSelectTool(tool) },
                    shape = SegmentedButtonDefaults.itemShape(index, SurveyTool.entries.size),
                    icon = { SegmentedButtonDefaults.Icon(state.tool == tool) { Icon(tool.icon, null, Modifier.size(18.dp)) } },
                ) { Text(stringResource(tool.labelRes), maxLines = 1) }
            }
        }
        Spacer(Modifier.height(8.dp))
        AnimatedContent(targetState = state.tool, label = "toolHint") { tool ->
            Text(
                stringResource(tool.hintRes),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
        Spacer(Modifier.height(12.dp))
        FloorPlanCanvas(
            survey = state.survey,
            heatmap = state.simulation?.heatmap ?: state.heatmap,
            floorPlan = floorPlan,
            description = pluralStringResource(R.plurals.survey_plan_description, state.survey.points.size, state.survey.points.size),
            onTap = actions.onTapPlan,
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)),
            candidate = state.simulation?.router,
        )
        Spacer(Modifier.height(12.dp))
        Legend()
    }
}

private val SurveyTool.icon: ImageVector
    get() = when (this) {
        SurveyTool.MEASURE -> Icons.Rounded.AddLocationAlt
        SurveyTool.ROUTER -> Icons.Rounded.Router
        SurveyTool.SIMULATE -> Icons.Rounded.Science
    }

private val SurveyTool.labelRes: Int
    get() = when (this) {
        SurveyTool.MEASURE -> R.string.survey_tool_measure
        SurveyTool.ROUTER -> R.string.survey_tool_router
        SurveyTool.SIMULATE -> R.string.survey_tool_simulate
    }

private val SurveyTool.hintRes: Int
    get() = when (this) {
        SurveyTool.MEASURE -> R.string.survey_hint_measure
        SurveyTool.ROUTER -> R.string.survey_hint_router
        SurveyTool.SIMULATE -> R.string.survey_hint_simulate
    }

@Composable
private fun Legend() {
    val stops = signalColorStops()
    Column(Modifier.padding(horizontal = 4.dp)) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(8.dp)
                .background(Brush.horizontalGradient(LEGEND_DBM.map { signalColor(it, stops) }), CircleShape),
        )
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            LEGEND_LABELS.forEach { dbm ->
                Text(
                    stringResource(CoreUiR.string.core_ui_dbm, dbm),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private val LEGEND_DBM = (-50 downTo -90 step 5).toList()
private val LEGEND_LABELS = listOf(-50, -67, -70, -80, -90)

@Composable
private fun SimulationCard(simulation: PlacementSimulation?, canSimulate: Boolean) {
    WifiDoctorCard(contentPadding = 16.dp) {
        SectionHeader(title = stringResource(R.string.survey_simulation_title))
        Spacer(Modifier.height(8.dp))
        when {
            !canSimulate -> Hint(stringResource(R.string.survey_simulation_needs_data))

            simulation == null -> Hint(stringResource(R.string.survey_simulation_pick))

            else -> {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    CompareStat(
                        label = stringResource(R.string.survey_calls_ready),
                        now = simulation.measured.callsShare,
                        then = simulation.coverage.callsShare,
                        modifier = Modifier.weight(1f),
                    )
                    CompareStat(
                        label = stringResource(R.string.survey_browsing_ready),
                        now = simulation.measured.browsingShare,
                        then = simulation.coverage.browsingShare,
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    stringResource(R.string.survey_simulation_model, simulation.model.exponent),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun CompareStat(label: String, now: Float, then: Float, modifier: Modifier = Modifier) {
    val better = then > now
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            stringResource(R.string.survey_share_change, (now * PERCENT).roundToInt(), (then * PERCENT).roundToInt()),
            style = MaterialTheme.typography.titleMedium.tabularNumbers,
            color = if (better) SignalStrength.EXCELLENT.color() else MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun Hint(text: String) {
    Row {
        Icon(Icons.Rounded.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun CoverageCard(state: SiteSurveyUiState, onSuggestSpot: () -> Unit) {
    val coverage = state.coverage
    WifiDoctorCard(contentPadding = 16.dp) {
        SectionHeader(
            title = stringResource(R.string.survey_coverage_title),
            subtitle = state.survey.ssid?.let { stringResource(R.string.survey_coverage_subtitle, it) },
        )
        Spacer(Modifier.height(12.dp))
        if (coverage == null) {
            Hint(stringResource(R.string.survey_coverage_empty))
        } else {
            CoverageStats(coverage, weakestDbm = state.survey.points.minOf { it.rssiDbm })
        }
        Spacer(Modifier.height(16.dp))
        FilledTonalButton(onClick = onSuggestSpot, enabled = state.canSimulate) {
            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.survey_suggest))
        }
        if (!state.canSimulate) {
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.survey_simulation_needs_data),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun CoverageStats(coverage: Coverage, weakestDbm: Int) {
    Column {
        CoverageRow(coverage, weakestDbm)
        val dead = coverage.spots - coverage.browsingReady
        if (dead > 0) {
            Spacer(Modifier.height(8.dp))
            Pill(text = pluralStringResource(R.plurals.survey_weak_spots, dead, dead), color = SignalStrength.WEAK.color())
        }
    }
}

@Composable
private fun CoverageRow(coverage: Coverage, weakestDbm: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Stat(stringResource(R.string.survey_spots), "${coverage.spots}", Modifier.weight(1f))
        Stat(
            stringResource(R.string.survey_calls_ready),
            stringResource(R.string.survey_percent, (coverage.callsShare * PERCENT).roundToInt()),
            Modifier.weight(1f),
        )
        Stat(
            stringResource(R.string.survey_browsing_ready),
            stringResource(R.string.survey_percent, (coverage.browsingShare * PERCENT).roundToInt()),
            Modifier.weight(1f),
        )
        Stat(stringResource(R.string.survey_weakest), stringResource(CoreUiR.string.core_ui_dbm, weakestDbm), Modifier.weight(1f))
    }
}

@Composable
private fun Stat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
        Text(value, style = MaterialTheme.typography.titleSmall.tabularNumbers, maxLines = 1)
    }
}

@Composable
private fun FloorPlanCard(hasPlan: Boolean, actions: SiteSurveyActions) {
    WifiDoctorCard(contentPadding = 16.dp) {
        SectionHeader(title = stringResource(R.string.survey_floor_plan_title))
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.survey_floor_plan_body), style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(onClick = actions.onPickFloorPlan) {
                Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(if (hasPlan) R.string.survey_floor_plan_change else R.string.survey_floor_plan_pick))
            }
            if (hasPlan) {
                OutlinedButton(onClick = actions.onRemoveFloorPlan) { Text(stringResource(R.string.survey_floor_plan_remove)) }
            }
        }
    }
}

@Composable
private fun HowToCard() {
    WifiDoctorCard(contentPadding = 16.dp) {
        SectionHeader(title = stringResource(R.string.survey_how_title))
        Spacer(Modifier.height(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Step(Icons.Rounded.Router, stringResource(R.string.survey_how_router))
            Step(Icons.AutoMirrored.Rounded.DirectionsWalk, stringResource(R.string.survey_how_walk))
            Step(Icons.Rounded.Science, stringResource(R.string.survey_how_simulate))
        }
    }
}

@Composable
private fun Step(icon: ImageVector, text: String) {
    Row {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}
