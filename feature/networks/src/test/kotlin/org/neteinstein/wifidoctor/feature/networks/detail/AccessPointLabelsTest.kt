package org.neteinstein.wifidoctor.feature.networks.detail

import kotlin.test.assertEquals
import org.junit.Test
import org.neteinstein.wifidoctor.core.model.AuthKeyManagement
import org.neteinstein.wifidoctor.core.model.Cipher
import org.neteinstein.wifidoctor.core.model.ElementKind
import org.neteinstein.wifidoctor.core.model.ManagementFrameProtection
import org.neteinstein.wifidoctor.core.model.RoamingFeature

/** Every value the beacon parser can produce has a label of its own on the access point card. */
class AccessPointLabelsTest {
    private fun <T> assertDistinct(values: List<T>, label: (T) -> Int) =
        assertEquals(values.size, values.map(label).toSet().size, "Two values share a label: $values")

    @Test
    fun `security values have their own labels`() {
        assertDistinct(AuthKeyManagement.entries) { it.labelRes }
        assertDistinct(Cipher.entries) { it.labelRes }
        assertDistinct(ManagementFrameProtection.entries) { it.labelRes }
    }

    @Test
    fun `roaming features and information elements have their own labels`() {
        assertDistinct(RoamingFeature.entries) { it.labelRes }
        assertDistinct(ElementKind.entries) { it.labelRes }
    }
}
