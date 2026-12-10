package org.neteinstein.wifidoctor.feature.survey

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.neteinstein.wifidoctor.core.domain.usecase.AddSurveyPointUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.BuildHeatmapUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.ClearSiteSurveyUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.ObserveSignalMeterUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.ObserveSiteSurveyUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.RequestScanUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.SetFloorPlanUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.SetRouterPositionUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.SimulateRouterPlacementUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.SuggestRouterSpotUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.UndoSurveyPointUseCase
import org.neteinstein.wifidoctor.core.model.Coverage
import org.neteinstein.wifidoctor.core.model.Heatmap
import org.neteinstein.wifidoctor.core.model.PlacementSimulation
import org.neteinstein.wifidoctor.core.model.PlanPoint
import org.neteinstein.wifidoctor.core.model.SiteSurvey

/** What a tap on the floor plan does. */
enum class SurveyTool {
    /** Records the live signal where the user stands. */
    MEASURE,

    /** Marks where the router is. */
    ROUTER,

    /** Tries the router at the tapped spot. */
    SIMULATE,
}

/** The connection's signal right now, recorded by a tap in [SurveyTool.MEASURE]. */
@Immutable
data class LiveReading(val ssid: String?, val bssid: String?, val rssiDbm: Int, val snrDb: Int)

/**
 * @property heatmap the measurements spread over the plan.
 * @property coverage of the measured spots.
 * @property simulation the predicted signal with the router at the spot being tried, in [SurveyTool.SIMULATE].
 * @property canSimulate the router is placed and enough spots are measured to fit a model.
 */
@Immutable
data class SiteSurveyUiState(
    val survey: SiteSurvey = SiteSurvey(),
    val live: LiveReading? = null,
    val tool: SurveyTool = SurveyTool.MEASURE,
    val heatmap: Heatmap? = null,
    val coverage: Coverage? = null,
    val simulation: PlacementSimulation? = null,
    val canSimulate: Boolean = false,
)

sealed interface SiteSurveyEvent {
    /** A measurement was asked for without a Wi-Fi connection to measure. */
    data object NotConnected : SiteSurveyEvent
}

class SiteSurveyViewModel(
    observeSiteSurvey: ObserveSiteSurveyUseCase,
    observeSignalMeter: ObserveSignalMeterUseCase,
    private val addSurveyPoint: AddSurveyPointUseCase,
    private val setRouterPosition: SetRouterPositionUseCase,
    private val undoSurveyPoint: UndoSurveyPointUseCase,
    private val setFloorPlan: SetFloorPlanUseCase,
    private val clearSiteSurvey: ClearSiteSurveyUseCase,
    private val buildHeatmap: BuildHeatmapUseCase,
    private val simulateRouterPlacement: SimulateRouterPlacementUseCase,
    private val suggestRouterSpot: SuggestRouterSpotUseCase,
    private val requestScan: RequestScanUseCase,
) : ViewModel() {
    private val tool = MutableStateFlow(SurveyTool.MEASURE)
    private val candidate = MutableStateFlow<PlanPoint?>(null)
    private val events = Channel<SiteSurveyEvent>(Channel.BUFFERED)
    val event: Flow<SiteSurveyEvent> = events.receiveAsFlow()

    private val survey = observeSiteSurvey()

    private val live = observeSignalMeter()
        .map { meter -> meter?.let { LiveReading(it.connected.ssid, it.connected.bssid, it.assessment.rssiDbm, it.assessment.snrDb) } }
        .distinctUntilChanged()

    /** Heatmap and coverage change with the survey only, not with every live reading. */
    private val measured = survey.map { survey ->
        Measured(
            survey,
            buildHeatmap(survey),
            survey.points.takeIf {
                it.isNotEmpty()
            }?.let { points -> Coverage.of(points.map { it.rssiDbm }) },
        )
    }

    private val simulated = combine(survey, candidate) { survey, candidate ->
        candidate?.let { simulateRouterPlacement(survey, it) }
    }

    val uiState: StateFlow<SiteSurveyUiState> = combine(measured, simulated, live, tool) { measured, simulation, live, tool ->
        SiteSurveyUiState(
            survey = measured.survey,
            live = live,
            tool = tool,
            heatmap = measured.heatmap,
            coverage = measured.coverage,
            simulation = simulation.takeIf { tool == SurveyTool.SIMULATE },
            canSimulate = simulateRouterPlacement.fit(measured.survey) != null,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), SiteSurveyUiState())

    /** One scan when the screen shows, so the SNR estimate knows the channel width. */
    fun onStart() {
        viewModelScope.launch { requestScan() }
    }

    fun onSelectTool(tool: SurveyTool) {
        this.tool.value = tool
    }

    /** A tap on the plan, at [position] in fractions of its width and height. */
    fun onTapPlan(position: PlanPoint) {
        when (tool.value) {
            SurveyTool.MEASURE -> {
                val live = uiState.value.live
                if (live == null) {
                    events.trySend(SiteSurveyEvent.NotConnected)
                } else {
                    addSurveyPoint(position, live.rssiDbm, live.snrDb, live.ssid, live.bssid)
                }
            }

            SurveyTool.ROUTER -> {
                setRouterPosition(position)
                // Placing the router is a one-off: back to measuring.
                tool.value = SurveyTool.MEASURE
            }

            SurveyTool.SIMULATE -> candidate.value = position
        }
    }

    /** Tries the router at the spot that would cover the most measured places. */
    fun onSuggestSpot() {
        val spot = suggestRouterSpot(uiState.value.survey) ?: return
        candidate.value = spot
        tool.value = SurveyTool.SIMULATE
    }

    fun onUndo() = undoSurveyPoint()

    fun onClear() {
        clearSiteSurvey()
        candidate.value = null
        tool.value = SurveyTool.MEASURE
    }

    /** A floor plan from the photo picker, [aspectRatio] being its width over its height; `null` removes it. */
    fun onSetFloorPlan(uri: String?, aspectRatio: Float = SiteSurvey.DEFAULT_ASPECT_RATIO) = setFloorPlan(uri, aspectRatio)

    private data class Measured(val survey: SiteSurvey, val heatmap: Heatmap?, val coverage: Coverage?)

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
