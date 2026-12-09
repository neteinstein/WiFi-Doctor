package org.neteinstein.wifidoctor.core.domain.usecase

import app.cash.turbine.test
import kotlin.math.log10
import kotlin.math.roundToInt
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.neteinstein.wifidoctor.core.domain.time.TimeProvider
import org.neteinstein.wifidoctor.core.model.PlanPoint
import org.neteinstein.wifidoctor.core.model.SignalChange
import org.neteinstein.wifidoctor.core.model.SiteSurvey
import org.neteinstein.wifidoctor.core.model.SurveyPoint
import org.neteinstein.wifidoctor.core.testing.FakeSiteSurveyRepository
import org.neteinstein.wifidoctor.core.testing.FakeWifiScanRepository
import org.neteinstein.wifidoctor.core.testing.testNetwork

class SiteSurveyAndScanLogTest {
    private val repository = FakeSiteSurveyRepository()

    @Test
    fun `measurements are recorded where the user stands, and a new network starts over`() {
        val add = AddSurveyPointUseCase(repository, TimeProvider { 42L })
        add(PlanPoint(0.2f, 1.4f), rssiDbm = -60, snrDb = 34, ssid = "Home", bssid = "aa")
        add(PlanPoint(0.5f, 0.5f), rssiDbm = -65, snrDb = 29, ssid = null, bssid = "AA")
        with(repository.survey.value) {
            assertEquals("Home", ssid)
            assertEquals("aa", bssid)
            assertEquals(listOf(SurveyPoint(PlanPoint(0.2f, 1f), -60, 34, 42L), SurveyPoint(PlanPoint(0.5f, 0.5f), -65, 29, 42L)), points)
        }

        add(PlanPoint(0.1f, 0.1f), rssiDbm = -50, snrDb = 44, ssid = "Office", bssid = "bb")
        with(repository.survey.value) {
            assertEquals("Office", ssid)
            assertEquals(1, points.size)
        }
        assertSame(repository.survey, ObserveSiteSurveyUseCase(repository)())
    }

    @Test
    fun `router, undo, floor plan and clear edit the survey`() {
        repository.survey.value =
            SiteSurvey(points = listOf(SurveyPoint(PlanPoint(0f, 0f), -50, 44, 0), SurveyPoint(PlanPoint(1f, 1f), -70, 24, 1)))
        SetRouterPositionUseCase(repository)(PlanPoint(-0.5f, 0.3f))
        assertEquals(PlanPoint(0f, 0.3f), repository.survey.value.router)

        UndoSurveyPointUseCase(repository)()
        assertEquals(1, repository.survey.value.points.size)

        SetFloorPlanUseCase(repository)("content://plan", aspectRatio = 9f)
        assertEquals("content://plan", repository.survey.value.floorPlanUri)
        assertEquals(4f, repository.survey.value.aspectRatio)

        ClearSiteSurveyUseCase(repository)()
        assertEquals(SiteSurvey(floorPlanUri = "content://plan", aspectRatio = 4f), repository.survey.value)

        SetRouterPositionUseCase(repository)(PlanPoint(0.5f, 0.5f))
        SetRouterPositionUseCase(repository)(null)
        assertNull(repository.survey.value.router)
    }

    @Test
    fun `the heatmap spreads measurements but leaves far cells empty`() {
        val build = BuildHeatmapUseCase()
        assertNull(build(SiteSurvey()))

        val survey = SiteSurvey(
            aspectRatio = 1f,
            points = listOf(SurveyPoint(PlanPoint(0.125f, 0.125f), -40, 54, 0), SurveyPoint(PlanPoint(0.375f, 0.125f), -60, 34, 0)),
        )
        val heatmap = assertNotNull(build(survey, columns = 4))
        assertEquals(4, heatmap.rows)
        assertEquals(-40, heatmap[0, 0])
        assertEquals(-60, heatmap[1, 0])
        assertNull(heatmap[3, 3])
        // Halfway between, both weigh the same.
        val apart = survey.copy(points = listOf(survey.points.first(), SurveyPoint(PlanPoint(0.625f, 0.125f), -60, 34, 0)))
        assertEquals(-50, build(apart, columns = 4)!![1, 0])
        assertEquals(2, BuildHeatmapUseCase.rowsFor(columns = 4, aspectRatio = 2f))
    }

    /** Readings that follow `-40 - 30 log10(d / 0.1)` around [router]: open plan, exponent 3. */
    private fun syntheticSurvey(router: PlanPoint, spots: List<PlanPoint>) = SiteSurvey(
        aspectRatio = 1f,
        router = router,
        points = spots.map { spot ->
            val distance = spot.distanceTo(router, 1f).toDouble()
            SurveyPoint(spot, (-40 - 30 * log10(distance / 0.1)).roundToInt(), 30, 0)
        },
    )

    @Test
    fun `the path loss model is fitted from the survey`() {
        val simulate = SimulateRouterPlacementUseCase()
        val router = PlanPoint(0.5f, 0.5f)
        val survey =
            syntheticSurvey(router, listOf(PlanPoint(0.6f, 0.5f), PlanPoint(0.7f, 0.5f), PlanPoint(0.9f, 0.5f), PlanPoint(0.1f, 0.1f)))

        val model = assertNotNull(simulate.fit(survey))
        assertEquals(3.0, model.exponent, 0.1)
        assertEquals(-40.0, model.referenceDbm, 1.0)

        val simulation = assertNotNull(simulate(survey, router, columns = 6))
        assertEquals(6, simulation.heatmap.columns)
        assertTrue(simulation.heatmap.cells.all { it != null })
        assertEquals(simulation.measured, simulation.coverage)

        assertNull(simulate(survey.copy(router = null), router))
        assertNull(simulate(survey.copy(points = survey.points.take(2)), router))
        // Every spot at the same distance: the slope cannot be fitted, a typical indoor exponent is assumed.
        val ring = syntheticSurvey(router, listOf(PlanPoint(0.6f, 0.5f), PlanPoint(0.4f, 0.5f), PlanPoint(0.5f, 0.6f)))
        assertEquals(3.0, simulate.fit(ring)!!.exponent)
    }

    @Test
    fun `a router in the corner is better off in the middle`() {
        val simulate = SimulateRouterPlacementUseCase()
        val survey = syntheticSurvey(
            router = PlanPoint(0.05f, 0.05f),
            spots = listOf(
                PlanPoint(0.25f, 0.05f),
                PlanPoint(0.55f, 0.05f),
                PlanPoint(0.95f, 0.05f),
                PlanPoint(0.95f, 0.95f),
                PlanPoint(0.05f, 0.95f),
            ),
        )
        val best = assertNotNull(SuggestRouterSpotUseCase(simulate)(survey))
        val simulation = assertNotNull(simulate(survey, best))
        assertEquals(2, simulation.measured.callsReady)
        assertEquals(5, simulation.coverage.callsReady)
        assertTrue(best.x in 0.2f..0.8f && best.y in 0.2f..0.8f, "suggested $best")

        assertNull(SuggestRouterSpotUseCase(simulate)(survey.copy(router = null)))
    }

    @Test
    fun `the scan log compares each scan with the previous one`() = runTest {
        val scanRepository = FakeWifiScanRepository()
        val home = testNetwork(bssid = "home", rssiDbm = -50)
        val neighbour = testNetwork(bssid = "next", rssiDbm = -70)
        ObserveScanLogUseCase(scanRepository)().test {
            assertEquals(emptyList(), awaitItem())

            scanRepository.emitNetworks(listOf(neighbour, home), lastUpdatedMillis = 1_000)
            with(awaitItem().single()) {
                assertEquals(listOf(home, neighbour), networks)
                assertTrue(!hasChanges)
            }

            // The same results again are not a new scan.
            scanRepository.emitNetworks(listOf(neighbour, home), lastUpdatedMillis = 1_000)
            expectNoEvents()

            val newcomer = testNetwork(bssid = "new", rssiDbm = -80)
            val louder = home.copy(rssiDbm = -42)
            scanRepository.emitNetworks(listOf(louder, newcomer), lastUpdatedMillis = 31_000)
            val log = awaitItem()
            assertEquals(2, log.size)
            with(log.first()) {
                assertEquals(31_000, timeMillis)
                assertEquals(listOf(newcomer), appeared)
                assertEquals(listOf(neighbour), disappeared)
                assertEquals(listOf(SignalChange(louder, -50)), signalChanges)
            }
            cancelAndIgnoreRemainingEvents()
        }
    }
}
