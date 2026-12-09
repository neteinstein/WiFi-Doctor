package org.neteinstein.wifidoctor.feature.router

import java.util.Locale
import kotlin.test.assertEquals
import org.junit.After
import org.junit.Before
import org.junit.Test

class RouterFormatTest {
    private val portuguese = Locale.forLanguageTag("pt-PT")
    private lateinit var defaultLocale: Locale

    @Before
    fun setUp() {
        defaultLocale = Locale.getDefault()
        Locale.setDefault(Locale.US)
    }

    @After
    fun tearDown() = Locale.setDefault(defaultLocale)

    @Test
    fun `rates use the largest unit that keeps them readable`() {
        assertEquals(Rate(RateUnit.KBPS, "0"), RouterFormat.rate(0))
        assertEquals(Rate(RateUnit.KBPS, "950"), RouterFormat.rate(950))
        assertEquals(Rate(RateUnit.KBPS, "999"), RouterFormat.rate(999))
        assertEquals(Rate(RateUnit.MBPS, "1"), RouterFormat.rate(1_000))
        assertEquals(Rate(RateUnit.MBPS, "1.2"), RouterFormat.rate(1_200))
        assertEquals(Rate(RateUnit.MBPS, "54"), RouterFormat.rate(54_000))
        assertEquals(Rate(RateUnit.MBPS, "866"), RouterFormat.rate(866_000))
        assertEquals(Rate(RateUnit.GBPS, "1"), RouterFormat.rate(1_000_000))
        assertEquals(Rate(RateUnit.GBPS, "2.5"), RouterFormat.rate(2_500_000))
    }

    @Test
    fun `decimals keep one place below 100, unless it is zero`() {
        assertEquals("2.5", RouterFormat.decimal(2.46, Locale.US))
        assertEquals("2,5", RouterFormat.decimal(2.46, portuguese))
        assertEquals("54", RouterFormat.decimal(54.0, Locale.US))
        assertEquals("54", RouterFormat.decimal(54.04, Locale.US))
        assertEquals("99.9", RouterFormat.decimal(99.94, Locale.US))
        assertEquals("100", RouterFormat.decimal(99.96, Locale.US))
        assertEquals("867", RouterFormat.decimal(866.6, Locale.US))
        assertEquals("0", RouterFormat.decimal(0.04, Locale.US))
        assertEquals("-2.5", RouterFormat.decimal(-2.5, Locale.US))
    }

    @Test
    fun `levels always show one decimal, in the user's locale`() {
        assertEquals("-18.3", RouterFormat.level(-18.34, Locale.US))
        assertEquals("-18,3", RouterFormat.level(-18.34, portuguese))
        assertEquals("6.0", RouterFormat.level(6.0, Locale.US))
        assertEquals("2.4", RouterFormat.level(2.35, Locale.US))
        assertEquals("6.0", RouterFormat.level(6.0))
    }

    @Test
    fun `uptime splits into days, hours and minutes`() {
        assertEquals(Uptime(0, 0, 0), RouterFormat.uptime(0))
        assertEquals(Uptime(0, 0, 0), RouterFormat.uptime(59))
        assertEquals(Uptime(0, 1, 1), RouterFormat.uptime(3_660))
        assertEquals(Uptime(3, 4, 5), RouterFormat.uptime(3 * 86_400L + 4 * 3_600L + 5 * 60L + 59))
        assertEquals(Uptime(400, 23, 59), RouterFormat.uptime(400 * 86_400L + 86_399L))
    }
}
