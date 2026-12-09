package org.neteinstein.wifidoctor.core.data.router.huawei

import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Test

class HuaweiJsTest {
    @Test
    fun `calls reads every string argument, unescaped, in page order`() {
        val page = """
            var list = new Array(new USERDevice("a\x2eb", 'single',
                "multi\x20line"),
              new USERDevice("second"),null);
        """.trimIndent()

        assertEquals(listOf(listOf("a.b", "single", "multi line"), listOf("second")), HuaweiJs.calls(page, "USERDevice"))
        assertEquals(emptyList(), HuaweiJs.calls(page, "stWlanWifi"))
    }

    @Test
    fun `calls skips a call with anything but string literals and keeps scanning`() {
        val page = """new X(variable, "b"); new X("ok"); new X("esc\"aped")"""

        assertEquals(listOf(listOf("ok"), listOf("esc\"aped")), HuaweiJs.calls(page, "X"))
    }

    @Test
    fun `calls stops at an unterminated string or call`() {
        assertEquals(emptyList(), HuaweiJs.calls("new X(\"never closed", "X"))
        assertEquals(emptyList(), HuaweiJs.calls("new X(\"broken\nline\")", "X"))
        assertEquals(emptyList(), HuaweiJs.calls("new X(\"a\", ", "X"))
    }

    @Test
    fun `parameters reads the page's own declaration`() {
        val page = "function stDeviceInfo( domain, SerialNumber ,UpTime )\n{ this.domain = domain; }"

        assertEquals(listOf("domain", "SerialNumber", "UpTime"), HuaweiJs.parameters(page, "stDeviceInfo"))
        assertNull(HuaweiJs.parameters(page, "USERDevice"))
        assertNull(HuaweiJs.parameters("function Empty() {}", "Empty"))
    }

    @Test
    fun `records use the declaration when there is one, the fallback otherwise`() {
        val declared = """function P(b, a) {} new P("1", "2")"""
        val undeclared = """new P("1", "2", "extra")"""

        assertEquals(listOf(mapOf("b" to "1", "a" to "2")), HuaweiJs.records(declared, "P", listOf("a", "b")))
        assertEquals(listOf(mapOf("a" to "1", "b" to "2")), HuaweiJs.records(undeclared, "P", listOf("a", "b")))
    }

    @Test
    fun `variable reads single and double quoted values`() {
        val page = """var LockLeftTime = '0'; var dev_uptime="12\x3a34"; var quoted = 'it\'s';"""

        assertEquals("0", HuaweiJs.variable(page, "LockLeftTime"))
        assertEquals("12:34", HuaweiJs.variable(page, "dev_uptime"))
        assertEquals("it's", HuaweiJs.variable(page, "quoted"))
        assertNull(HuaweiJs.variable(page, "FailStat"))
    }

    @Test
    fun `unescape handles hex, control and literal escapes`() {
        assertEquals("plain", HuaweiJs.unescape("plain"))
        assertEquals("192.168.1.1", HuaweiJs.unescape("192\\x2e168\\x2e1\\x2e1"))
        assertEquals("a\nb\tc\"d\\e", HuaweiJs.unescape("a\\nb\\tc\\\"d\\\\e"))
        assertEquals("q", HuaweiJs.unescape("\\q"))
        assertEquals("end\\", HuaweiJs.unescape("end\\"))
        assertEquals("xZZ", HuaweiJs.unescape("\\xZZ"))
        assertEquals("x2", HuaweiJs.unescape("\\x2"))
    }
}
