package org.neteinstein.wifidoctor.core.data.repository

import kotlinx.coroutines.flow.MutableStateFlow
import org.neteinstein.wifidoctor.core.data.source.ConnectionDataSource
import org.neteinstein.wifidoctor.core.data.source.RawConnectionInfo
import org.neteinstein.wifidoctor.core.data.source.RawScanResult
import org.neteinstein.wifidoctor.core.data.source.WifiScanDataSource
import org.neteinstein.wifidoctor.core.model.WifiBand

class FakeWifiScanDataSource : WifiScanDataSource {
    override val scanResults = MutableStateFlow<List<RawScanResult>>(emptyList())
    override val wifiEnabled = MutableStateFlow(true)
    var permissionGranted = true
    var locationEnabled = true
    var scanningPossible = true
    var startScanAccepted = true
    var bands = WifiBand.entries.toSet()
    var startScanCalls = 0
    var scanThrottleEnabled = true

    override fun hasScanPermission() = permissionGranted

    override fun isLocationEnabled() = locationEnabled

    override fun supportedBands() = bands

    override fun canScan() = scanningPossible

    override fun startScan(): Boolean {
        startScanCalls++
        return startScanAccepted
    }

    override fun isScanThrottleEnabled() = scanThrottleEnabled
}

class FakeConnectionDataSource : ConnectionDataSource {
    override val connectionInfo = MutableStateFlow<RawConnectionInfo?>(null)
}

fun rawScanResult(bssid: String = "aa:bb:cc:dd:ee:01", frequencyMhz: Int = 2437, levelDbm: Int = -50, ageMillis: Long = 0) = RawScanResult(
    bssid = bssid,
    ssid = "\"Net-$bssid\"",
    capabilities = "[RSN-PSK-CCMP][ESS]",
    frequencyMhz = frequencyMhz,
    centerFrequency0Mhz = 0,
    centerFrequency1Mhz = 0,
    channelWidth = 0,
    levelDbm = levelDbm,
    wifiStandard = 6,
    ageMillis = ageMillis,
)
