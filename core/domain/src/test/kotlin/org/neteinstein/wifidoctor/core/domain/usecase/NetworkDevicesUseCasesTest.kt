package org.neteinstein.wifidoctor.core.domain.usecase

import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.neteinstein.wifidoctor.core.domain.time.TimeProvider
import org.neteinstein.wifidoctor.core.model.DeviceObservation
import org.neteinstein.wifidoctor.core.model.DeviceScanStatus
import org.neteinstein.wifidoctor.core.model.DeviceType
import org.neteinstein.wifidoctor.core.model.DiscoveryEvent
import org.neteinstein.wifidoctor.core.model.DiscoverySource
import org.neteinstein.wifidoctor.core.testing.FakeNetworkDevicesRepository

class NetworkDevicesUseCasesTest {
    private val repository = FakeNetworkDevicesRepository()
    private val scanDevices = ScanNetworkDevicesUseCase(repository, TimeProvider { 7_000L })

    @Test
    fun `without Wi-Fi or local network access nothing is probed`() = runTest {
        repository.localNetworkAccess = false
        assertEquals(listOf(DeviceScanStatus.NEEDS_LOCAL_NETWORK_ACCESS), scanDevices().toList().map { it.status })

        repository.subnet = null
        assertEquals(listOf(DeviceScanStatus.NOT_ON_WIFI), scanDevices().toList().map { it.status })
        assertEquals(0, repository.discoveries)
    }

    @Test
    fun `findings are merged per address, router first, then this phone, then by address`() = runTest {
        repository.events = listOf(
            DiscoveryEvent.Found(DeviceObservation("192.168.1.40", DiscoverySource.PING, latencyMillis = 12f)),
            DiscoveryEvent.Progress(probed = 100, total = 253),
            DiscoveryEvent.Found(DeviceObservation("192.168.1.9", DiscoverySource.PING, latencyMillis = 3f)),
            DiscoveryEvent.Found(
                DeviceObservation(
                    "192.168.1.40",
                    DiscoverySource.MDNS,
                    name = "Living Room TV",
                    hostname = "living-room.local",
                    model = "Chromecast Ultra",
                    services = setOf("_googlecast._tcp"),
                ),
            ),
            DiscoveryEvent.Found(DeviceObservation("192.168.1.40", DiscoverySource.PING, latencyMillis = 8f)),
            DiscoveryEvent.Found(DeviceObservation("192.168.1.9", DiscoverySource.DNS, hostname = "office-pc.lan")),
            DiscoveryEvent.Found(DeviceObservation("192.168.1.9", DiscoverySource.NETBIOS, hostname = "OFFICE-PC")),
        )

        val scans = scanDevices().toList()

        with(scans.first()) {
            assertEquals(DeviceScanStatus.SCANNING, status)
            assertEquals(listOf("192.168.1.1", "192.168.1.23"), devices.map { it.address })
            assertEquals(253, total)
        }
        assertTrue(scans.any { it.probed == 100 })
        with(scans.last()) {
            assertEquals(DeviceScanStatus.DONE, status)
            assertEquals(7_000L, finishedAtMillis)
            assertEquals(1f, progress)
            assertEquals(listOf("192.168.1.1", "192.168.1.23", "192.168.1.9", "192.168.1.40"), devices.map { it.address })
            assertEquals(listOf(DeviceType.ROUTER, DeviceType.PHONE, DeviceType.COMPUTER, DeviceType.STREAMING), devices.map { it.type })
            assertTrue(devices[0].isRouter)
            assertTrue(devices[1].isThisDevice)
            with(devices[2]) {
                assertEquals("office-pc.lan", hostname)
                assertEquals(setOf(DiscoverySource.PING, DiscoverySource.DNS, DiscoverySource.NETBIOS), sources)
            }
            with(devices[3]) {
                assertEquals("Living Room TV", displayName)
                assertEquals("living-room.local", hostname)
                assertEquals("Chromecast Ultra", model)
                assertEquals("Google", manufacturer)
                assertEquals(8f, latencyMillis)
            }
        }
    }

    @Test
    fun `a subnet without a gateway still lists this phone`() = runTest {
        repository.subnet = repository.subnet!!.copy(gatewayAddress = null)

        assertEquals(listOf("192.168.1.23"), scanDevices().last().devices.map { it.address })
    }

    @Test
    fun `names come from UPnP first, Bonjour next, NetBIOS and DNS last`() {
        val device = DeviceClassifier.merge(
            address = "10.0.0.5",
            observations = listOf(
                DeviceObservation("10.0.0.5", DiscoverySource.DNS, name = "dns-name", hostname = "dns.lan"),
                DeviceObservation("10.0.0.5", DiscoverySource.MDNS, name = " ", hostname = "bonjour.local"),
                DeviceObservation("10.0.0.5", DiscoverySource.SSDP, name = "Samsung TV", manufacturer = "Samsung", model = "QE55"),
            ),
            isRouter = false,
            isThisDevice = false,
        )

        assertEquals("Samsung TV", device.name)
        assertEquals("bonjour.local", device.hostname)
        assertEquals("Samsung", device.manufacturer)
        assertEquals("QE55", device.model)
        assertEquals(DeviceType.TV, device.type)
        assertNull(device.latencyMillis)
    }

    @Test
    fun `devices are recognised from what they offer and what they are called`() {
        fun type(text: String, vararg services: String, netbios: Boolean = false) =
            DeviceClassifier.classify(text.lowercase(), services.toSet(), netbios)

        assertEquals(DeviceType.ROUTER, type("", "urn:schemas-upnp-org:device:InternetGatewayDevice:1"))
        assertEquals(DeviceType.PRINTER, type("HP OfficeJet Pro 9010", "_ipp._tcp"))
        assertEquals(DeviceType.PRINTER, type("EPSON ET-2810"))
        assertEquals(DeviceType.GAME_CONSOLE, type("PS5-123"))
        assertEquals(DeviceType.TV, type("android-1234", "_androidtvremote2._tcp"))
        assertEquals(DeviceType.TABLET, type("Ana's iPad"))
        assertEquals(DeviceType.PHONE, type("Sam's iPhone"))
        assertEquals(DeviceType.PHONE, type("", "_apple-mobdev2._tcp"))
        assertEquals(DeviceType.STREAMING, type("Apple TV", "_airplay._tcp", "_raop._tcp"))
        assertEquals(DeviceType.STREAMING, type("", "_amzn-wplay._tcp"))
        assertEquals(DeviceType.SPEAKER, type("Kitchen", "_sonos._tcp"))
        assertEquals(DeviceType.SPEAKER, type("Nest Mini", "_googlecast._tcp"))
        assertEquals(DeviceType.TV, type("Bedroom", "urn:schemas-upnp-org:device:MediaRenderer:1"))
        assertEquals(DeviceType.STREAMING, type("Bedroom", "_googlecast._tcp"))
        assertEquals(DeviceType.CAMERA, type("Front door", "_rtsp._tcp"))
        assertEquals(DeviceType.SMART_HOME, type("Hue Bridge"))
        assertEquals(DeviceType.SMART_HOME, type("", "_hap._tcp"))
        assertEquals(DeviceType.STORAGE, type("DiskStation"))
        assertEquals(DeviceType.COMPUTER, type("DESKTOP-4F2K"))
        assertEquals(DeviceType.COMPUTER, type("", "_ssh._tcp"))
        assertEquals(DeviceType.COMPUTER, type("", netbios = true))
        assertEquals(DeviceType.UNKNOWN, type("192-168-1-77"))
    }

    @Test
    fun `makers are guessed from names, then from the services only they offer`() {
        assertEquals("Apple", DeviceClassifier.inferManufacturer("sams-macbook-pro", emptySet()))
        assertEquals("Samsung", DeviceClassifier.inferManufacturer("galaxy-s24", emptySet()))
        assertEquals("Apple", DeviceClassifier.inferManufacturer("", setOf("_companion-link._tcp")))
        assertEquals("Google", DeviceClassifier.inferManufacturer("", setOf("_googlecast._tcp")))
        assertEquals("Amazon", DeviceClassifier.inferManufacturer("", setOf("_amzn-wplay._tcp")))
        assertEquals("Sonos", DeviceClassifier.inferManufacturer("", setOf("_sonos._tcp")))
        assertEquals("Roku", DeviceClassifier.inferManufacturer("", setOf("roku:ecp")))
        assertNull(DeviceClassifier.inferManufacturer("living room", setOf("_http._tcp")))
    }
}
