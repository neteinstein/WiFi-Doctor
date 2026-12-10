package org.neteinstein.wifidoctor.feature.survey

import app.cash.turbine.test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.neteinstein.wifidoctor.core.domain.time.TimeProvider
import org.neteinstein.wifidoctor.core.domain.usecase.AddSurveyPointUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.AssessSignalUseCase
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
import org.neteinstein.wifidoctor.core.model.PlanPoint
import org.neteinstein.wifidoctor.core.testing.FakeConnectionRepository
import org.neteinstein.wifidoctor.core.testing.FakeSiteSurveyRepository
import org.neteinstein.wifidoctor.core.testing.FakeWifiScanRepository
import org.neteinstein.wifidoctor.core.testing.MainDispatcherRule
import org.neteinstein.wifidoctor.core.testing.collectInBackground
import org.neteinstein.wifidoctor.core.testing.testConnectedNetwork
import org.neteinstein.wifidoctor.core.testing.testNetwork

@OptIn(ExperimentalCoroutinesApi::class)
class SiteSurveyViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val surveyRepository = FakeSiteSurveyRepository()
    private val scanRepository = FakeWifiScanRepository()
    private val connectionRepository = FakeConnectionRepository()

    private fun TestScope.viewModel(): SiteSurveyViewModel {
        val time = TimeProvider { currentTime }
        val simulate = SimulateRouterPlacementUseCase()
        return SiteSurveyViewModel(
            observeSiteSurvey = ObserveSiteSurveyUseCase(surveyRepository),
            observeSignalMeter = ObserveSignalMeterUseCase(scanRepository, connectionRepository, time, AssessSignalUseCase()),
            addSurveyPoint = AddSurveyPointUseCase(surveyRepository, time),
            setRouterPosition = SetRouterPositionUseCase(surveyRepository),
            undoSurveyPoint = UndoSurveyPointUseCase(surveyRepository),
            setFloorPlan = SetFloorPlanUseCase(surveyRepository),
            clearSiteSurvey = ClearSiteSurveyUseCase(surveyRepository),
            buildHeatmap = BuildHeatmapUseCase(),
            simulateRouterPlacement = simulate,
            suggestRouterSpot = SuggestRouterSpotUseCase(simulate),
            requestScan = RequestScanUseCase(scanRepository),
        ).also { collectInBackground(it.uiState) }
    }

    private fun standAt(rssiDbm: Int) {
        connectionRepository.connectedNetwork.value = testConnectedNetwork(rssiDbm = rssiDbm)
    }

    @Test
    fun `measuring records the live signal where the user taps, and the heatmap and coverage follow`() = runTest {
        scanRepository.emitNetworks(listOf(testNetwork(rssiDbm = -50)))
        standAt(-50)
        val viewModel = viewModel()
        with(viewModel.uiState.value) {
            assertEquals(LiveReading("Home", "aa:bb:cc:dd:ee:01", -50, 44), live)
            assertNull(heatmap)
            assertNull(coverage)
        }

        viewModel.onTapPlan(PlanPoint(0.2f, 0.2f))
        standAt(-75)
        viewModel.onTapPlan(PlanPoint(0.8f, 0.8f))
        with(viewModel.uiState.value) {
            assertEquals(listOf(-50, -75), survey.points.map { it.rssiDbm })
            assertEquals("Home", survey.ssid)
            assertNotNull(heatmap)
            assertEquals(2, coverage?.spots)
            assertEquals(1, coverage?.callsReady)
        }

        viewModel.onUndo()
        assertEquals(listOf(-50), viewModel.uiState.value.survey.points.map { it.rssiDbm })
    }

    @Test
    fun `measuring without a connection tells the user instead`() = runTest {
        val viewModel = viewModel()
        viewModel.event.test {
            viewModel.onTapPlan(PlanPoint(0.5f, 0.5f))
            assertEquals(SiteSurveyEvent.NotConnected, awaitItem())
        }
        assertTrue(viewModel.uiState.value.survey.points.isEmpty())
    }

    @Test
    fun `placing the router goes back to measuring, and simulating needs it and three spots`() = runTest {
        standAt(-45)
        val viewModel = viewModel()
        viewModel.onSelectTool(SurveyTool.ROUTER)
        viewModel.onTapPlan(PlanPoint(0.1f, 0.1f))
        with(viewModel.uiState.value) {
            assertEquals(PlanPoint(0.1f, 0.1f), survey.router)
            assertEquals(SurveyTool.MEASURE, tool)
            assertFalse(canSimulate)
        }
        // Not enough data: suggesting does nothing.
        viewModel.onSuggestSpot()
        assertEquals(SurveyTool.MEASURE, viewModel.uiState.value.tool)

        viewModel.onTapPlan(PlanPoint(0.2f, 0.1f))
        standAt(-65)
        viewModel.onTapPlan(PlanPoint(0.5f, 0.5f))
        standAt(-82)
        viewModel.onTapPlan(PlanPoint(0.9f, 0.9f))
        assertTrue(viewModel.uiState.value.canSimulate)

        viewModel.onSelectTool(SurveyTool.SIMULATE)
        assertNull(viewModel.uiState.value.simulation)
        viewModel.onTapPlan(PlanPoint(0.5f, 0.5f))
        with(assertNotNull(viewModel.uiState.value.simulation)) {
            assertEquals(PlanPoint(0.5f, 0.5f), router)
            // In the middle, every spot is good enough for browsing; today the far one is not.
            assertEquals(2, measured.browsingReady)
            assertEquals(3, coverage.browsingReady)
        }
        // Measuring again hides the simulation, which comes back with the tool.
        viewModel.onSelectTool(SurveyTool.MEASURE)
        assertNull(viewModel.uiState.value.simulation)
        viewModel.onSelectTool(SurveyTool.SIMULATE)
        assertNotNull(viewModel.uiState.value.simulation)
    }

    @Test
    fun `suggesting a spot simulates the router there`() = runTest {
        standAt(-45)
        val viewModel = viewModel()
        viewModel.onSelectTool(SurveyTool.ROUTER)
        viewModel.onTapPlan(PlanPoint(0.05f, 0.05f))
        viewModel.onTapPlan(PlanPoint(0.1f, 0.1f))
        standAt(-70)
        viewModel.onTapPlan(PlanPoint(0.5f, 0.5f))
        standAt(-85)
        viewModel.onTapPlan(PlanPoint(0.95f, 0.95f))

        viewModel.onSuggestSpot()
        with(viewModel.uiState.value) {
            assertEquals(SurveyTool.SIMULATE, tool)
            val spot = assertNotNull(simulation).router
            assertTrue(spot.x > 0.2f && spot.y > 0.2f, "The suggestion moves the router towards the middle: $spot")
        }
    }

    @Test
    fun `starting over keeps the floor plan, which can be changed or removed`() = runTest {
        standAt(-60)
        val viewModel = viewModel()
        viewModel.onSetFloorPlan("content://plan", aspectRatio = 1.5f)
        viewModel.onTapPlan(PlanPoint(0.5f, 0.5f))
        viewModel.onSelectTool(SurveyTool.SIMULATE)

        viewModel.onClear()
        with(viewModel.uiState.value) {
            assertTrue(survey.isEmpty)
            assertEquals("content://plan", survey.floorPlanUri)
            assertEquals(1.5f, survey.aspectRatio)
            assertEquals(SurveyTool.MEASURE, tool)
        }

        viewModel.onSetFloorPlan(null)
        assertNull(viewModel.uiState.value.survey.floorPlanUri)
    }

    @Test
    fun `opening the survey asks for a scan`() = runTest {
        val viewModel = viewModel()
        viewModel.onStart()
        runCurrent()
        assertEquals(1, scanRepository.scanRequests)
    }
}
