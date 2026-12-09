package com.neteinstein.wifidoctor.core.model

import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Test

class LatencyTest {
    private fun router(vararg samples: Float?) = LatencyReport(LatencyTarget.ROUTER, "192.168.1.1", samples.toList())

    private fun internet(vararg samples: Float?) = LatencyReport(LatencyTarget.INTERNET, "1.1.1.1", samples.toList())

    @Test
    fun `statistics ignore lost probes`() {
        val report = internet(10f, null, 20f, 30f)

        assertEquals(20f, report.averageMillis)
        assertEquals(10f, report.minMillis)
        assertEquals(30f, report.maxMillis)
        assertEquals(10f, report.jitterMillis)
        assertEquals(25, report.lossPercent)
    }

    @Test
    fun `nothing is known before the first probe`() {
        val report = internet()

        assertNull(report.averageMillis)
        assertNull(report.jitterMillis)
        assertNull(report.quality)
        assertEquals(0, report.lossPercent)
    }

    @Test
    fun `jitter needs two replies`() {
        assertNull(internet(12f, null).jitterMillis)
    }

    @Test
    fun `no reply at all is its own verdict`() {
        assertEquals(LatencyQuality.NO_REPLY, router(null, null).quality)
    }

    @Test
    fun `the router is held to a stricter standard than the internet`() {
        assertEquals(LatencyQuality.EXCELLENT, internet(25f, 25f).quality)
        assertEquals(LatencyQuality.GOOD, router(25f, 25f).quality)

        assertEquals(LatencyQuality.EXCELLENT, router(4f, 5f).quality)
        assertEquals(LatencyQuality.FAIR, router(60f, 60f).quality)
        assertEquals(LatencyQuality.POOR, router(90f, 90f).quality)
        assertEquals(LatencyQuality.GOOD, internet(50f, 50f).quality)
        assertEquals(LatencyQuality.FAIR, internet(100f, 100f).quality)
        assertEquals(LatencyQuality.POOR, internet(150f, 150f).quality)
    }

    @Test
    fun `jitter and loss can only make the verdict worse`() {
        // Low average, but swinging wildly.
        assertEquals(LatencyQuality.POOR, internet(5f, 55f, 5f, 55f).quality)
        assertEquals(LatencyQuality.GOOD, internet(10f, 20f, 10f, 20f).quality)

        val samples = List(19) { 5f } + null
        assertEquals(5, router(*samples.toTypedArray()).lossPercent)
        assertEquals(LatencyQuality.FAIR, router(*samples.toTypedArray()).quality)
        assertEquals(LatencyQuality.POOR, router(5f, null, 5f, 5f).quality)
    }

    @Test
    fun `a snapshot lists the router first when it is known`() {
        assertEquals(listOf(LatencyTarget.ROUTER, LatencyTarget.INTERNET), LatencySnapshot(router(), internet()).reports.map { it.target })
        assertEquals(listOf(LatencyTarget.INTERNET), LatencySnapshot(null, internet()).reports.map { it.target })
    }
}
