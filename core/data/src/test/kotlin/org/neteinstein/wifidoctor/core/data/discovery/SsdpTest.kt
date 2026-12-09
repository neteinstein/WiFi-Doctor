package org.neteinstein.wifidoctor.core.data.discovery

import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import org.junit.Test
import org.neteinstein.wifidoctor.core.model.DeviceObservation
import org.neteinstein.wifidoctor.core.model.DiscoverySource.SSDP

class SsdpTest {
    @Test
    fun `searches for every device with a two second answer window`() {
        assertEquals(
            "M-SEARCH * HTTP/1.1\r\nHOST: 239.255.255.250:1900\r\nMAN: \"ssdp:discover\"\r\nMX: 2\r\nST: ssdp:all\r\n\r\n",
            String(Ssdp.SEARCH_REQUEST, Charsets.US_ASCII),
        )
    }

    @Test
    fun `reads reply headers whatever their case`() {
        val reply = "HTTP/1.1 200 OK\r\nCache-Control: max-age=1800\r\nlocation:http://192.168.1.1:5000/rootDesc.xml\r\n" +
            "SERVER: Linux/5.4 UPnP/1.0 MiniUPnPd/2.2\r\nst: urn:schemas-upnp-org:device:InternetGatewayDevice:1\r\n" +
            "USN: uuid:1234::urn:schemas-upnp-org:device:InternetGatewayDevice:1\r\nLOCATION: http://ignored/\r\nno colon here\r\n: empty\r\n\r\n"

        assertEquals(
            SsdpResponse(
                location = "http://192.168.1.1:5000/rootDesc.xml",
                server = "Linux/5.4 UPnP/1.0 MiniUPnPd/2.2",
                searchTarget = "urn:schemas-upnp-org:device:InternetGatewayDevice:1",
                usn = "uuid:1234::urn:schemas-upnp-org:device:InternetGatewayDevice:1",
            ),
            Ssdp.parseResponse(reply.toByteArray()),
        )
    }

    @Test
    fun `accepts bare line feeds and missing headers`() {
        assertEquals(SsdpResponse(null, null, "roku:ecp", null), Ssdp.parseResponse("HTTP/1.0 200 OK\nST: roku:ecp\n\n".toByteArray()))
    }

    @Test
    fun `ignores anything but a successful reply`() {
        listOf(
            "",
            "garbage",
            "NOTIFY * HTTP/1.1\r\nNT: upnp:rootdevice\r\n\r\n",
            "HTTP/1.1 404 Not Found\r\n\r\n",
            "HTTP/1.1\r\n\r\n",
        ).forEach { assertNull(Ssdp.parseResponse(it.toByteArray()), it) }
    }

    @Test
    fun `a reply shows a device, with its type when the search target is a device type`() {
        assertEquals(
            DeviceObservation("192.168.1.30", SSDP, services = setOf("urn:schemas-upnp-org:device:MediaRenderer:1")),
            SsdpResponse(null, null, "urn:schemas-upnp-org:device:MediaRenderer:1", null).observation("192.168.1.30"),
        )
        assertEquals(setOf("roku:ecp"), SsdpResponse(null, null, "roku:ecp", null).observation("192.168.1.31").services)
        assertEquals(emptySet(), SsdpResponse(null, null, "upnp:rootdevice", null).observation("192.168.1.32").services)
        assertEquals(emptySet(), SsdpResponse(null, null, null, null).observation("192.168.1.33").services)
    }

    @Test
    fun `reads the root device of a description, and the types of the devices embedded in it`() {
        val xml = """
            <?xml version="1.0"?>
            <root xmlns="urn:schemas-upnp-org:device-1-0">
              <specVersion><major>1</major><minor>0</minor></specVersion>
              <device>
                <deviceType>urn:schemas-upnp-org:device:InternetGatewayDevice:1</deviceType>
                <deviceList>
                  <device>
                    <deviceType>urn:schemas-upnp-org:device:WANDevice:1</deviceType>
                    <friendlyName>WANDevice</friendlyName>
                    <manufacturer>Embedded Maker</manufacturer>
                    <deviceList>
                      <device>
                        <deviceType>urn:schemas-upnp-org:device:WANConnectionDevice:1</deviceType>
                        <modelName>Embedded Model</modelName>
                      </device>
                    </deviceList>
                  </device>
                </deviceList>
                <friendlyName>Tom &amp; Ana&#39;s Router &#x2014; 5&#xZZ;GHz &copy;</friendlyName>
                <manufacturer><![CDATA[AVM <Berlin>]]></manufacturer>
                <modelName>
                  FRITZ!Box 7590
                </modelName>
              </device>
            </root>
        """.trimIndent()

        val description = assertNotNull(UpnpDescription.parse(xml))

        assertEquals("Tom & Ana's Router — 5&#xZZ;GHz &copy;", description.friendlyName)
        assertEquals("AVM <Berlin>", description.manufacturer)
        assertEquals("FRITZ!Box 7590", description.modelName)
        assertEquals(
            listOf(
                "urn:schemas-upnp-org:device:InternetGatewayDevice:1",
                "urn:schemas-upnp-org:device:WANDevice:1",
                "urn:schemas-upnp-org:device:WANConnectionDevice:1",
            ),
            description.deviceTypes,
        )
        assertEquals(
            DeviceObservation(
                address = "192.168.1.1",
                source = SSDP,
                name = "Tom & Ana's Router — 5&#xZZ;GHz &copy;",
                manufacturer = "AVM <Berlin>",
                model = "FRITZ!Box 7590",
                services = description.deviceTypes.toSet(),
            ),
            description.observation("192.168.1.1"),
        )
    }

    @Test
    fun `copes with namespace prefixes, attributes, odd case and a description cut short`() {
        val xml = "<s:root><s:device id=\"1\"><s:deviceType>urn:dial-multiscreen-org:device:dial:1</s:deviceType>" +
            "<FRIENDLYNAME>[TV] Samsung</FRIENDLYNAME><modelName>UE55</modelName><manufacturer>Samsung Electronics</manu"

        val description = assertNotNull(UpnpDescription.parse(xml))

        assertEquals(UpnpDescription("[TV] Samsung", null, "UE55", listOf("urn:dial-multiscreen-org:device:dial:1")), description)
    }

    @Test
    fun `fields of embedded devices are not taken for the root's`() {
        val xml = "<root><device><deviceList><device><friendlyName>Embedded</friendlyName></device></deviceList>" +
            "<friendlyName> </friendlyName></device></root>"

        assertEquals(UpnpDescription(null, null, null, emptyList()), UpnpDescription.parse(xml))
    }

    @Test
    fun `no device, no description`() {
        assertNull(UpnpDescription.parse("<html><body>Not Found</body></html>"))
        assertNull(UpnpDescription.parse(""))
    }

    @Test
    fun `reads element text with entities and CDATA`() {
        assertEquals("a < b & c", xmlText(" a &lt; b &amp; c "))
        assertEquals("x<y>z", xmlText("x<![CDATA[<y>]]>z"))
        assertEquals("unterminated <", xmlText("unterminated <![CDATA[<"))
        assertEquals(
            "\"quoted\" 'apos' > A 🎵 &#1114112; &#xD800;",
            unescapeXml("&quot;quoted&quot; &apos;apos&apos; &gt; &#65; &#127925; &#1114112; &#xD800;"),
        )
    }
}
