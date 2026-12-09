package org.neteinstein.wifidoctor.core.data.mapper

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test
import org.neteinstein.wifidoctor.core.data.repository.InMemorySiteSurveyRepository
import org.neteinstein.wifidoctor.core.data.source.RawConnectionInfo
import org.neteinstein.wifidoctor.core.data.source.RawInformationElement
import org.neteinstein.wifidoctor.core.data.source.RawScanResult
import org.neteinstein.wifidoctor.core.model.AuthKeyManagement
import org.neteinstein.wifidoctor.core.model.Cipher
import org.neteinstein.wifidoctor.core.model.ElementKind
import org.neteinstein.wifidoctor.core.model.ManagementFrameProtection
import org.neteinstein.wifidoctor.core.model.PlanPoint
import org.neteinstein.wifidoctor.core.model.RoamingFeature

class BeaconParserTest {
    private fun element(id: Int, vararg bytes: Int, idExt: Int = 0) =
        RawInformationElement(id, idExt, ByteArray(bytes.size) { bytes[it].toByte() })

    private fun rsn(
        group: Int,
        pairwise: List<Int>,
        akms: List<Int>,
        capabilities: Int? = null,
        oui: List<Int> = listOf(0x00, 0x0f, 0xac),
    ): RawInformationElement {
        val bytes = mutableListOf(0x01, 0x00) + oui + group + listOf(pairwise.size, 0) + pairwise.flatMap { oui + it } +
            listOf(akms.size, 0) + akms.flatMap { oui + it } + listOfNotNull(capabilities, capabilities?.let { 0 })
        return element(48, *bytes.toIntArray())
    }

    /** What a typical Wi-Fi 6 home router broadcasts. */
    private val homeRouter = listOf(
        element(0, 'H'.code, 'o'.code, 'm'.code, 'e'.code),
        element(1, 0x82, 0x84, 0x8b, 0x96, 0x0c, 0x12, 0x18, 0x24),
        element(5, 0x00, 0x03, 0x00, 0x00),
        element(7, 'P'.code, 'T'.code, ' '.code, 0x01, 0x0d, 0x14),
        element(11, 0x12, 0x00, 0x80, 0x00, 0x00),
        element(35, 0x14, 0x00),
        element(45, *(intArrayOf(0x6f, 0x00, 0x17, 0xff, 0xff) + IntArray(21))),
        rsn(group = 4, pairwise = listOf(4), akms = listOf(2, 8), capabilities = 0x80),
        element(50, 0x30, 0x48, 0x60, 0x6c, 0xff),
        element(54, 0x12, 0x34, 0x01),
        element(70, 0x02, 0x00, 0x00, 0x00, 0x00),
        element(127, 0x00, 0x00, 0x08),
        element(191, 0x00, 0x00, 0x00, 0x00, 0xea, 0xff, 0x00, 0x00, 0xea, 0xff, 0x00, 0x00),
        element(255, *(IntArray(17) + intArrayOf(0x00, 0xff, 0x00, 0xff)), idExt = 35),
        element(255, 0x00, 0x01, idExt = 107),
        element(221, 0x00, 0x50, 0xf2, 0x02, 0x01, 0x01),
        element(221, 0x00, 0x50, 0xf2, 0x04, 0x10, 0x4a),
        element(221, 0x00, 0x50, 0xf2, 0x01),
        element(221, 0x00, 0x10, 0x18, 0x02, 0x00),
        element(221, 0x12, 0x34, 0x56, 0x01),
        element(221, 0x00),
        element(200, 0x01),
    )

    @Test
    fun `decodes what a home router says about itself`() {
        val beacon = BeaconParser.parse(homeRouter)

        assertEquals(18, beacon.stationCount)
        assertEquals(128 / 255f, beacon.channelUtilization)
        assertEquals("PT", beacon.countryCode)
        assertEquals(3, beacon.dtimPeriod)
        assertEquals(listOf(1f, 2f, 5.5f, 11f), beacon.basicRatesMbps)
        assertEquals(20, beacon.transmitPowerDbm)
        assertEquals(4, beacon.maxSpatialStreams)
        assertEquals(setOf(AuthKeyManagement.PSK, AuthKeyManagement.SAE), beacon.authKeyManagement)
        assertTrue(beacon.isTransitionMode)
        assertEquals(setOf(Cipher.CCMP), beacon.pairwiseCiphers)
        assertEquals(Cipher.CCMP, beacon.groupCipher)
        assertEquals(ManagementFrameProtection.OPTIONAL, beacon.managementFrameProtection)
        assertEquals(RoamingFeature.entries.toSet(), beacon.roaming)
        assertTrue(beacon.hasWmm)
        assertTrue(beacon.hasWps)
        assertTrue(beacon.isMultiLink)
        assertEquals(listOf("Broadcom"), beacon.vendors)

        assertEquals(homeRouter.size, beacon.elements.size)
        with(beacon.elements[4]) {
            assertEquals(ElementKind.BSS_LOAD, kind)
            assertEquals("1200800000", hex)
            assertNull(extensionId)
        }
        assertEquals(ElementKind.HE_CAPABILITIES, beacon.elements[13].kind)
        assertEquals(35, beacon.elements[13].extensionId)
        assertEquals(ElementKind.OTHER, beacon.elements.last().kind)
        assertEquals(ElementKind.OTHER, BeaconParser.kindOf(element(255, idExt = 1)))
    }

    @Test
    fun `short or odd elements contribute nothing`() {
        val beacon = BeaconParser.parse(
            listOf(
                element(11, 0x01),
                element(5, 0x00, 0x00),
                element(7, 'X'.code, 'X'.code),
                element(48, 0x01, 0x00),
                element(191, 0x00),
                element(70, 0x00),
                element(127, 0x00),
            ),
        )
        assertNull(beacon.stationCount)
        assertNull(beacon.channelUtilization)
        assertNull(beacon.dtimPeriod)
        assertNull(beacon.countryCode)
        assertNull(beacon.groupCipher)
        assertTrue(beacon.pairwiseCiphers.isEmpty())
        assertNull(beacon.managementFrameProtection)
        assertNull(beacon.maxSpatialStreams)
        assertTrue(beacon.roaming.isEmpty())
        assertFalse(beacon.hasWps)
        assertNull(BeaconParser.parse(listOf(element(7, '1'.code, '2'.code))).countryCode)
        assertEquals("FR", BeaconParser.parse(listOf(element(7, 'f'.code, 'r'.code))).countryCode)
    }

    @Test
    fun `reads every cipher, key management and frame protection setting`() {
        val enterprise = BeaconParser.parse(
            listOf(rsn(group = 2, pairwise = listOf(2, 8, 9, 10, 1, 3), akms = listOf(1, 3), capabilities = 0xc0)),
        )
        assertEquals(Cipher.TKIP, enterprise.groupCipher)
        assertEquals(
            setOf(Cipher.TKIP, Cipher.GCMP, Cipher.GCMP_256, Cipher.CCMP_256, Cipher.WEP, Cipher.OTHER),
            enterprise.pairwiseCiphers,
        )
        assertTrue(enterprise.usesLegacyCipher)
        assertEquals(setOf(AuthKeyManagement.EAP, AuthKeyManagement.FAST_TRANSITION), enterprise.authKeyManagement)
        assertEquals(setOf(RoamingFeature.FAST_TRANSITION), enterprise.roaming)
        assertEquals(ManagementFrameProtection.REQUIRED, enterprise.managementFrameProtection)

        val others = BeaconParser.parse(listOf(rsn(group = 4, pairwise = listOf(4), akms = listOf(4, 9, 18, 99), capabilities = 0x00)))
        assertEquals(
            setOf(
                AuthKeyManagement.PSK,
                AuthKeyManagement.SAE,
                AuthKeyManagement.FAST_TRANSITION,
                AuthKeyManagement.OWE,
                AuthKeyManagement.OTHER,
            ),
            others.authKeyManagement,
        )
        assertEquals(ManagementFrameProtection.OFF, others.managementFrameProtection)

        val vendorSuites = BeaconParser.parse(
            listOf(rsn(group = 4, pairwise = listOf(4), akms = listOf(2), oui = listOf(0x00, 0x50, 0xf2))),
        )
        assertEquals(Cipher.OTHER, vendorSuites.groupCipher)
        assertEquals(setOf(AuthKeyManagement.OTHER), vendorSuites.authKeyManagement)
        assertNull(vendorSuites.managementFrameProtection)
    }

    @Test
    fun `the scan mapper attaches the beacon when Android passed its elements`() {
        val raw = RawScanResult(
            bssid = "AA:BB:CC:DD:EE:FF",
            ssid = "\"Home\"",
            capabilities = "[RSN-PSK-CCMP][ESS]",
            frequencyMhz = 2437,
            centerFrequency0Mhz = 0,
            centerFrequency1Mhz = 0,
            channelWidth = WifiConstants.CHANNEL_WIDTH_20MHZ,
            levelDbm = -50,
            wifiStandard = WifiConstants.WIFI_STANDARD_11AX,
            ageMillis = 0,
        )
        assertNull(ScanResultMapper().map(raw, 0)!!.beacon)
        val beacon = assertNotNull(ScanResultMapper().map(raw.copy(informationElements = homeRouter), 0)!!.beacon)
        assertEquals(18, beacon.stationCount)
    }

    @Test
    fun `raw elements compare by content`() {
        assertEquals(element(11, 1, 2), element(11, 1, 2))
        assertEquals(element(11, 1, 2).hashCode(), element(11, 1, 2).hashCode())
        assertNotEquals(element(11, 1, 2), element(11, 1, 3))
        assertNotEquals(element(255, 1, idExt = 35), element(255, 1, idExt = 36))
        assertNotEquals<Any>(element(11, 1), "element")
        assertEquals("RawInformationElement(id=11, idExt=0, 2 bytes)", element(11, 1, 2).toString())
    }

    @Test
    fun `the connection's link speeds are kept when Android knows them`() {
        val raw = RawConnectionInfo(
            ssid = "\"Home\"",
            bssid = "aa:bb:cc:dd:ee:ff",
            frequencyMhz = 5180,
            rssiDbm = -55,
            linkSpeedMbps = 866,
            wifiStandard = WifiConstants.WIFI_STANDARD_11AX,
            txLinkSpeedMbps = 720,
            rxLinkSpeedMbps = 864,
            maxTxLinkSpeedMbps = 1201,
            maxRxLinkSpeedMbps = 1134,
        )
        with(ConnectionInfoMapper().map(raw)) {
            assertEquals(720, txLinkSpeedMbps)
            assertEquals(864, rxLinkSpeedMbps)
            assertEquals(1201, maxLinkSpeedMbps)
        }
        with(
            ConnectionInfoMapper().map(
                raw.copy(txLinkSpeedMbps = -1, rxLinkSpeedMbps = -1, maxTxLinkSpeedMbps = -1, maxRxLinkSpeedMbps = -1),
            ),
        ) {
            assertNull(txLinkSpeedMbps)
            assertNull(rxLinkSpeedMbps)
            assertNull(maxLinkSpeedMbps)
        }
    }

    @Test
    fun `the site survey lives in memory`() {
        val repository = InMemorySiteSurveyRepository()
        assertTrue(repository.survey.value.isEmpty)
        repository.update { it.copy(router = PlanPoint(0.5f, 0.5f)) }
        assertEquals(PlanPoint(0.5f, 0.5f), repository.survey.value.router)
    }
}
