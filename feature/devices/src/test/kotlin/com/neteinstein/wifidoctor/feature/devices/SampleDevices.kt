package com.neteinstein.wifidoctor.feature.devices

import com.neteinstein.wifidoctor.core.domain.time.TimeProvider
import com.neteinstein.wifidoctor.core.domain.usecase.ScanNetworkDevicesUseCase
import com.neteinstein.wifidoctor.core.model.DeviceObservation
import com.neteinstein.wifidoctor.core.model.DeviceScan
import com.neteinstein.wifidoctor.core.model.DiscoveryEvent
import com.neteinstein.wifidoctor.core.model.DiscoverySource
import com.neteinstein.wifidoctor.core.testing.FakeNetworkDevicesRepository
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking

/** What a typical home network answers, run through the real use case so types and makers are the app's own guesses. */
internal object SampleDevices {
    private fun found(address: String, source: DiscoverySource, block: DeviceObservation.() -> DeviceObservation = { this }) =
        DiscoveryEvent.Found(DeviceObservation(address, source).block())

    val events = listOf(
        found("192.168.1.1", DiscoverySource.PING) { copy(latencyMillis = 2.1f) },
        found("192.168.1.1", DiscoverySource.SSDP) {
            copy(
                name = "Home router",
                manufacturer = "Sagemcom",
                model = "F@st 5670",
                services = setOf("urn:schemas-upnp-org:device:InternetGatewayDevice:2"),
            )
        },
        found("192.168.1.12", DiscoverySource.PING) { copy(latencyMillis = 9.4f) },
        found("192.168.1.12", DiscoverySource.MDNS) {
            copy(
                name = "Living Room TV",
                hostname = "living-room-tv.local",
                model = "Chromecast with Google TV",
                services = setOf("_googlecast._tcp", "_androidtvremote2._tcp"),
            )
        },
        DiscoveryEvent.Progress(probed = 40, total = 253),
        found("192.168.1.20", DiscoverySource.PING) { copy(latencyMillis = 14f) },
        found("192.168.1.20", DiscoverySource.MDNS) {
            copy(name = "HP OfficeJet Pro 9010", hostname = "HP4C1A2B.local", services = setOf("_ipp._tcp", "_uscan._tcp"))
        },
        found("192.168.1.31", DiscoverySource.PING) { copy(latencyMillis = 5.2f) },
        found("192.168.1.31", DiscoverySource.MDNS) {
            copy(name = "Sam's MacBook Pro", hostname = "sams-macbook-pro.local", services = setOf("_companion-link._tcp", "_ssh._tcp"))
        },
        DiscoveryEvent.Progress(probed = 120, total = 253),
        found("192.168.1.44", DiscoverySource.PING) { copy(latencyMillis = 11f) },
        found("192.168.1.44", DiscoverySource.MDNS) { copy(name = "Kitchen", services = setOf("_sonos._tcp", "_spotify-connect._tcp")) },
        found("192.168.1.52", DiscoverySource.PING) { copy(latencyMillis = 48f) },
        found("192.168.1.52", DiscoverySource.DNS) { copy(hostname = "galaxy-s24.lan") },
        found("192.168.1.67", DiscoverySource.PING) { copy(latencyMillis = 23f) },
        found("192.168.1.80", DiscoverySource.PING) { copy(latencyMillis = 6f) },
        found("192.168.1.80", DiscoverySource.DNS) { copy(hostname = "office-pc.lan") },
        found("192.168.1.80", DiscoverySource.NETBIOS) { copy(hostname = "OFFICE-PC") },
        DiscoveryEvent.Progress(probed = 253, total = 253),
    )

    /** Every scan state the use case emits, from the first one to the finished list. */
    val scans: List<DeviceScan> by lazy {
        runBlocking { ScanNetworkDevicesUseCase(FakeNetworkDevicesRepository(events = events), TimeProvider { 0L })().toList() }
    }
}
