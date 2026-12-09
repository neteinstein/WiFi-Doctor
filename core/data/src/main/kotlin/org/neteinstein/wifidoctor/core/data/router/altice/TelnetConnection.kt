package org.neteinstein.wifidoctor.core.data.router.altice

import java.io.ByteArrayOutputStream
import org.neteinstein.wifidoctor.core.data.router.http.RouterSocket

/**
 * The bare minimum of Telnet (RFC 854) to drive a router's command line: text in and out, every
 * option the router offers refused (so the line stays plain text, no echo or terminal negotiation),
 * sub-negotiations skipped.
 */
internal class TelnetConnection(private val socket: RouterSocket, private val maxBytes: Int = MAX_BYTES) {
    private val text = StringBuilder()
    private val buffer = ByteArray(READ_SIZE)
    private var state = State.DATA
    private var verb = 0

    private enum class State { DATA, IAC, OPTION, SUBNEGOTIATION, SUBNEGOTIATION_IAC }

    suspend fun writeLine(line: String): Boolean = socket.write((line + "\r\n").toByteArray(Charsets.UTF_8))

    /**
     * Reads until one of [patterns] matches the text received since the last match, and returns that
     * text and the pattern; `null` when the connection ended, broke or sent too much. The caller bounds the time.
     */
    suspend fun readUntil(vararg patterns: Regex): Pair<Regex, String>? {
        while (true) {
            val clean = text.toString().replace("\r", "")
            patterns.firstOrNull { it.containsMatchIn(clean) }?.let { pattern ->
                text.setLength(0)
                return pattern to clean
            }
            if (text.length > maxBytes) return null
            val count = socket.read(buffer) ?: return null
            if (count < 0) return null
            val replies = decode(count)
            if (replies.isNotEmpty() && !socket.write(replies)) return null
        }
    }

    fun close() = socket.close()

    /** Appends the data bytes of what was read to [text]; returns the refusals to send back. */
    private fun decode(count: Int): ByteArray {
        val replies = ByteArrayOutputStream()
        val data = ByteArrayOutputStream()
        for (index in 0 until count) {
            val byte = buffer[index].toInt() and BYTE_MASK
            when (state) {
                State.DATA -> if (byte == IAC) state = State.IAC else data.write(byte)

                State.IAC -> state = when (byte) {
                    IAC -> State.DATA.also { data.write(byte) }
                    DO, DONT, WILL, WONT -> State.OPTION.also { verb = byte }
                    SB -> State.SUBNEGOTIATION
                    else -> State.DATA
                }

                State.OPTION -> {
                    // Refuse everything: we will not do what it asks, and do not want it to do anything.
                    when (verb) {
                        DO -> replies.write(byteArrayOf(IAC.toByte(), WONT.toByte(), byte.toByte()))
                        WILL -> replies.write(byteArrayOf(IAC.toByte(), DONT.toByte(), byte.toByte()))
                    }
                    state = State.DATA
                }

                State.SUBNEGOTIATION -> if (byte == IAC) state = State.SUBNEGOTIATION_IAC

                State.SUBNEGOTIATION_IAC -> state = if (byte == SE) State.DATA else State.SUBNEGOTIATION
            }
        }
        text.append(String(data.toByteArray(), Charsets.UTF_8))
        return replies.toByteArray()
    }

    companion object {
        const val IAC = 255
        const val DONT = 254
        const val DO = 253
        const val WONT = 252
        const val WILL = 251
        const val SB = 250
        const val SE = 240
        private const val BYTE_MASK = 0xFF
        private const val READ_SIZE = 4_096

        /** A station table of a few dozen devices is a few kilobytes; anything far larger is not a FiberGateway. */
        const val MAX_BYTES = 256 * 1_024
    }
}
