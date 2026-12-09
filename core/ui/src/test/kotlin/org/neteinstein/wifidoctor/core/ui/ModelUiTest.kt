package org.neteinstein.wifidoctor.core.ui

import kotlin.test.assertEquals
import org.junit.Test
import org.neteinstein.wifidoctor.core.model.CongestionLevel
import org.neteinstein.wifidoctor.core.model.SignalStrength
import org.neteinstein.wifidoctor.core.model.WifiBand
import org.neteinstein.wifidoctor.core.model.WifiSecurity

class ModelUiTest {
    @Test
    fun `every enum value has its own label`() {
        assertDistinct(WifiBand.entries.map { it.labelRes })
        assertDistinct(CongestionLevel.entries.map { it.labelRes })
        assertDistinct(SignalStrength.entries.map { it.labelRes })
        assertDistinct(WifiSecurity.entries.map { it.labelRes })
    }

    @Test
    fun `labels map to the expected strings`() {
        assertEquals(R.string.core_ui_band_6, WifiBand.GHZ_6.labelRes)
        assertEquals(R.string.core_ui_congestion_severe, CongestionLevel.SEVERE.labelRes)
        assertEquals(R.string.core_ui_signal_excellent, SignalStrength.EXCELLENT.labelRes)
        assertEquals(R.string.core_ui_security_wpa3, WifiSecurity.WPA3.labelRes)
    }

    private fun assertDistinct(ids: List<Int>) = assertEquals(ids.size, ids.toSet().size, "Duplicate labels: $ids")
}
