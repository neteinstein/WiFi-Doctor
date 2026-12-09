package org.neteinstein.wifidoctor.core.data.router.altice

import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.neteinstein.wifidoctor.core.data.router.ScriptedTelnetSocket
import org.neteinstein.wifidoctor.core.data.router.altice.TelnetConnection.Companion.DO
import org.neteinstein.wifidoctor.core.data.router.altice.TelnetConnection.Companion.DONT
import org.neteinstein.wifidoctor.core.data.router.altice.TelnetConnection.Companion.IAC
import org.neteinstein.wifidoctor.core.data.router.altice.TelnetConnection.Companion.SB
import org.neteinstein.wifidoctor.core.data.router.altice.TelnetConnection.Companion.SE
import org.neteinstein.wifidoctor.core.data.router.altice.TelnetConnection.Companion.WILL
import org.neteinstein.wifidoctor.core.data.router.altice.TelnetConnection.Companion.WONT
import org.neteinstein.wifidoctor.core.data.router.http.RouterSocket

class TelnetConnectionTest {
    private val login = Regex("Login: $")
    private val prompt = Regex("cli> $")

    private fun bytes(vararg values: Int) = ByteArray(values.size) { values[it].toByte() }

    @Test
    fun `refuses every option the router offers and keeps only the text`() = runTest {
        val echo = 1
        val suppressGoAhead = 3
        val terminalType = 24
        val greeting = bytes(IAC, DO, terminalType, IAC, WILL, echo, IAC, WONT, suppressGoAhead, IAC, DONT, echo) +
            "Welcome\r\n".toByteArray() +
            bytes(IAC, SB, terminalType, 1, IAC, 0, IAC, SE) +
            bytes(IAC, 241) +
            "Login: ".toByteArray()
        val socket = ScriptedTelnetSocket(greeting)
        val telnet = TelnetConnection(socket)

        val (matched, text) = telnet.readUntil(login)!!

        assertEquals(login, matched)
        assertEquals("Welcome\nLogin: ", text)
        assertContentEquals(bytes(IAC, WONT, terminalType, IAC, DONT, echo), socket.written.toByteArray())
    }

    @Test
    fun `a doubled IAC is a data byte`() = runTest {
        val telnet = TelnetConnection(ScriptedTelnetSocket("a".toByteArray() + bytes(IAC, IAC) + "b cli> ".toByteArray()))

        val text = telnet.readUntil(prompt)!!.second

        // A lone 0xFF byte is not UTF-8: it decodes as the replacement character.
        assertEquals("a\uFFFDb cli> ", text)
    }

    @Test
    fun `each read only sees what came after the last match`() = runTest {
        val socket = ScriptedTelnetSocket("Login: ".toByteArray(), chunkSize = 3) { line -> "you typed $line\r\ncli> " }
        val telnet = TelnetConnection(socket)

        telnet.readUntil(login)
        telnet.writeLine("meo")
        val (matched, text) = telnet.readUntil(login, prompt)!!

        assertEquals(prompt, matched)
        assertEquals("you typed meo\ncli> ", text)
        assertEquals(listOf("meo"), socket.lines)
    }

    @Test
    fun `the first matching pattern wins`() = runTest {
        val telnet = TelnetConnection(ScriptedTelnetSocket("cli> ".toByteArray()))

        assertEquals(prompt, telnet.readUntil(Regex("never"), prompt, Regex("cli"))!!.first)
    }

    @Test
    fun `the end of the stream, a broken read or too much text end the read`() = runTest {
        assertNull(TelnetConnection(ScriptedTelnetSocket("no prompt".toByteArray())).readUntil(prompt))
        assertNull(TelnetConnection(ScriptedTelnetSocket("x".repeat(64).toByteArray()), maxBytes = 16).readUntil(prompt))
        val broken = object : RouterSocket {
            override suspend fun write(bytes: ByteArray) = true

            override suspend fun read(buffer: ByteArray): Int? = null

            override fun close() = Unit
        }
        assertNull(TelnetConnection(broken).readUntil(prompt))
    }

    @Test
    fun `a refusal that cannot be sent ends the read`() = runTest {
        val socket = ScriptedTelnetSocket(bytes(IAC, DO, 1) + "cli> ".toByteArray()).apply { failWrites = true }

        assertNull(TelnetConnection(socket).readUntil(prompt))
    }

    @Test
    fun `lines end with CR LF and close closes the socket`() = runTest {
        val socket = ScriptedTelnetSocket()
        val telnet = TelnetConnection(socket)

        assertTrue(telnet.writeLine("quit"))
        telnet.close()

        assertEquals("quit\r\n", String(socket.written.toByteArray(), Charsets.UTF_8))
        assertTrue(socket.closed)
    }
}
