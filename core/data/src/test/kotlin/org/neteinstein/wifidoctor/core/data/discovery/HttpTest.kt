package org.neteinstein.wifidoctor.core.data.discovery

import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import org.junit.Test

class HttpTest {
    @Test
    fun `parses plain http URLs with an IPv4 host`() {
        assertEquals(HttpUrl("192.168.1.1", 5000, "/rootDesc.xml"), HttpUrl.parse("http://192.168.1.1:5000/rootDesc.xml"))
        assertEquals(HttpUrl("192.168.1.20", 80, "/"), HttpUrl.parse(" HTTP://192.168.1.20 "))
        assertEquals(HttpUrl("192.168.1.20", 80, "/dd.xml?a=1&b=%20"), HttpUrl.parse("http://192.168.1.20/dd.xml?a=1&b=%20"))
        assertEquals("http://192.168.1.1:49152/desc.xml", HttpUrl("192.168.1.1", 49152, "/desc.xml").toString())
    }

    @Test
    fun `refuses anything that is not plain http to an IPv4 address`() {
        listOf(
            "https://192.168.1.1/desc.xml",
            "http://router.lan/desc.xml",
            "http://[fe80::1]/desc.xml",
            "http://192.168.1.1:0/",
            "http://192.168.1.1:70000/",
            "http://192.168.1.1/a b",
            "http://192.168.1.1/café",
            "file:///etc/hosts",
            "not a url",
            "",
        ).forEach { assertNull(HttpUrl.parse(it), it) }
    }

    @Test
    fun `builds an HTTP 1_0 GET that closes the connection`() {
        assertEquals(
            "GET /desc.xml HTTP/1.0\r\nHost: 192.168.1.1:8080\r\nAccept: text/xml, application/xml, */*\r\nConnection: close\r\n\r\n",
            String(Http.getRequest(HttpUrl("192.168.1.1", 8080, "/desc.xml")), Charsets.US_ASCII),
        )
    }

    @Test
    fun `reads status, headers and a body cut to its content length`() {
        val response = assertNotNull(
            Http.parseResponse("HTTP/1.1 200 OK\r\nContent-Type: text/xml\r\nContent-Length: 5\r\n\r\n<root>trailing".toByteArray()),
        )

        assertEquals(200, response.statusCode)
        assertEquals("text/xml", response.headers["content-type"])
        assertEquals("<root", response.bodyText)
    }

    @Test
    fun `keeps a body shorter than its content length, and accepts bare line feeds`() {
        val response = assertNotNull(Http.parseResponse("HTTP/1.0 404 Not Found\nContent-Length: 99\n\nmissing".toByteArray()))

        assertEquals(404, response.statusCode)
        assertEquals("missing", response.bodyText)
    }

    @Test
    fun `joins chunked bodies, keeping what came before a cut`() {
        val chunked = "HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n4;ext=1\r\n<roo\r\n3\r\nt/>\r\n0\r\n\r\n"
        assertEquals("<root/>", Http.parseResponse(chunked.toByteArray())?.bodyText)

        val cut = "HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n4\r\n<roo\r\n10\r\nt/"
        assertEquals("<root/", Http.parseResponse(cut.toByteArray())?.bodyText)

        val malformed = "HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n2\r\nab\r\nzz\r\nignored"
        assertEquals("ab", Http.parseResponse(malformed.toByteArray())?.bodyText)

        val noLineEnd = "HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n4"
        assertEquals("", Http.parseResponse(noLineEnd.toByteArray())?.bodyText)
    }

    @Test
    fun `refuses what is not an HTTP response`() {
        listOf(
            "HTTP/1.1 200 OK\r\nno end of headers",
            "SSH-2.0-OpenSSH_9.6\r\n\r\n",
            "HTTP/1.1 OK\r\n\r\n",
            "HTTP/1.1\r\n\r\n",
            "",
        ).forEach { assertNull(Http.parseResponse(it.toByteArray()), it) }
    }
}
