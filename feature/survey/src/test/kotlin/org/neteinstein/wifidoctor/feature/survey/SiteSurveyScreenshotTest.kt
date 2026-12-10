package org.neteinstein.wifidoctor.feature.survey

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PaintingStyle
import org.junit.Test
import org.neteinstein.wifidoctor.core.domain.usecase.BuildHeatmapUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.SimulateRouterPlacementUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.SuggestRouterSpotUseCase
import org.neteinstein.wifidoctor.core.model.Coverage
import org.neteinstein.wifidoctor.core.model.PlanPoint
import org.neteinstein.wifidoctor.core.model.SiteSurvey
import org.neteinstein.wifidoctor.core.model.SurveyPoint
import org.neteinstein.wifidoctor.core.screenshottesting.SCREENSHOT_NOW_MILLIS
import org.neteinstein.wifidoctor.core.screenshottesting.ScreenshotTest

class SiteSurveyScreenshotTest : ScreenshotTest() {
    private val live = LiveReading("Home 5G", "b0:00:00:00:00:01", -58, 30)

    /** A two-bedroom flat, with the router in a corner of the living room. */
    private val survey = SiteSurvey(
        ssid = "Home 5G",
        bssid = "b0:00:00:00:00:01",
        floorPlanUri = "content://plan",
        aspectRatio = 4f / 3,
        router = PlanPoint(0.1f, 0.85f),
        points = listOf(
            0.2f to 0.8f to -42,
            0.35f to 0.65f to -51,
            0.3f to 0.9f to -49,
            0.55f to 0.8f to -60,
            0.75f to 0.85f to -68,
            0.2f to 0.3f to -66,
            0.15f to 0.12f to -72,
            0.5f to 0.3f to -71,
            0.8f to 0.25f to -83,
            0.9f to 0.5f to -79,
        ).mapIndexed { index, (position, rssi) ->
            SurveyPoint(PlanPoint(position.first, position.second), rssi, rssi + 88, SCREENSHOT_NOW_MILLIS - index * 30_000L)
        },
    )

    private fun surveyed(tool: SurveyTool = SurveyTool.MEASURE, candidate: PlanPoint? = null) = SiteSurveyUiState(
        survey = survey,
        live = live,
        tool = tool,
        heatmap = BuildHeatmapUseCase()(survey),
        coverage = Coverage.of(survey.points.map { it.rssiDbm }),
        simulation = candidate?.let { SimulateRouterPlacementUseCase()(survey, it) },
        canSimulate = true,
    )

    /** Walls and doors, as a phone photo of a sketch would show them. */
    private fun floorPlan(): ImageBitmap {
        val image = ImageBitmap(800, 600)
        val canvas = Canvas(image)
        canvas.drawRect(0f, 0f, 800f, 600f, Paint().apply { color = Color(0xFFF7F5F0) })
        val wall = Paint().apply {
            color = Color(0xFF55585E)
            style = PaintingStyle.Stroke
            strokeWidth = 8f
        }
        canvas.drawRect(10f, 10f, 790f, 590f, wall)
        val walls = listOf(
            // Bedrooms along the top, a hallway, the living room and kitchen below.
            Offset(10f, 260f) to Offset(330f, 260f),
            Offset(410f, 260f) to Offset(790f, 260f),
            Offset(300f, 10f) to Offset(300f, 180f),
            Offset(560f, 10f) to Offset(560f, 260f),
            Offset(560f, 260f) to Offset(560f, 380f),
            Offset(560f, 470f) to Offset(560f, 590f),
        )
        walls.forEach { (from, to) -> canvas.drawLine(from, to, wall) }
        return image
    }

    @Test
    fun empty() = snapshotLightAndDark("survey_empty") {
        SiteSurveyScreen(state = SiteSurveyUiState(live = live), floorPlan = null, onBack = {})
    }

    @Test
    fun notConnected() = snapshotLightAndDark("survey_not_connected") {
        SiteSurveyScreen(state = SiteSurveyUiState(survey = SiteSurvey(router = PlanPoint(0.5f, 0.5f))), floorPlan = null, onBack = {})
    }

    @Test
    fun heatmap() = snapshotLightAndDark("survey_heatmap") {
        SiteSurveyScreen(state = surveyed(), floorPlan = floorPlan(), onBack = {})
    }

    @Test
    fun simulated() = snapshotLightAndDark("survey_simulation") {
        val spot = SuggestRouterSpotUseCase(SimulateRouterPlacementUseCase())(survey)
        SiteSurveyScreen(state = surveyed(SurveyTool.SIMULATE, spot), floorPlan = floorPlan(), onBack = {})
    }
}
