package org.neteinstein.wifidoctor.core.data.router.huawei

/**
 * Huawei ONT pages carry their data as JavaScript: `new USERDevice("…","…",…)` calls whose string
 * arguments escape every non-alphanumeric character as `\xNN`, and, on most firmware, the
 * `function USERDevice(Domain, IpAddr, …)` declaring what each argument is. Nothing is evaluated:
 * the page is only scanned for those calls and declarations.
 */
internal object HuaweiJs {
    /** Every `new [constructor](…)` call's string arguments, unescaped, in page order. */
    fun calls(page: String, constructor: String): List<List<String>> {
        val marker = "new $constructor("
        val calls = mutableListOf<List<String>>()
        var from = 0
        while (true) {
            val start = page.indexOf(marker, from)
            if (start < 0) break
            val (arguments, end) = arguments(page, start + marker.length)
            if (arguments != null) calls += arguments
            from = end
        }
        return calls
    }

    /** Parameter names of the page's own `function [constructor](…)`, or `null` when the page does not declare it. */
    fun parameters(page: String, constructor: String): List<String>? {
        val match = Regex("""function\s+${Regex.escape(constructor)}\s*\(([^)]*)\)""").find(page) ?: return null
        return match.groupValues[1].split(',').map { it.trim() }.filter { it.isNotEmpty() }.takeIf { it.isNotEmpty() }
    }

    /**
     * The calls as records keyed by parameter name: the page's own declaration when it has one,
     * otherwise [fallback] (the order known firmware uses).
     */
    fun records(page: String, constructor: String, fallback: List<String>): List<Map<String, String>> {
        val names = parameters(page, constructor) ?: fallback
        return calls(page, constructor).map { arguments -> names.zip(arguments).toMap() }
    }

    /** The value of `var [name] = '…'` (or `"…"`), unescaped. */
    fun variable(page: String, name: String): String? {
        val match = Regex("""var\s+${Regex.escape(name)}\s*=\s*(['"])((?:\\.|(?!\1).)*)\1""").find(page) ?: return null
        return unescape(match.groupValues[2])
    }

    /** `\x2e` → `.`, `\"` → `"`, `\\` → `\`. */
    fun unescape(value: String): String {
        if ('\\' !in value) return value
        val out = StringBuilder(value.length)
        var index = 0
        while (index < value.length) {
            val char = value[index]
            if (char != '\\' || index == value.lastIndex) {
                out.append(char)
                index++
                continue
            }
            val next = value[index + 1]
            val hex = if (next == 'x' && index + HEX_ESCAPE_LENGTH <= value.length) {
                value.substring(index + 2, index + HEX_ESCAPE_LENGTH).toIntOrNull(HEX_RADIX)
            } else {
                null
            }
            when {
                hex != null -> {
                    out.append(hex.toChar())
                    index += HEX_ESCAPE_LENGTH
                }

                else -> {
                    out.append(
                        when (next) {
                            'n' -> '\n'
                            't' -> '\t'
                            else -> next
                        },
                    )
                    index += 2
                }
            }
        }
        return out.toString()
    }

    /**
     * Reads quoted arguments from [from] up to the closing parenthesis. Returns them and where
     * scanning should resume; `null` arguments when the call holds anything but string literals.
     */
    private fun arguments(page: String, from: Int): Pair<List<String>?, Int> {
        val arguments = mutableListOf<String>()
        var index = from
        while (index < page.length) {
            when (val char = page[index]) {
                ' ', '\t', '\r', '\n', ',' -> index++

                ')' -> return arguments to index + 1

                '"', '\'' -> {
                    val end = closingQuote(page, index + 1, char) ?: return null to page.length
                    arguments += unescape(page.substring(index + 1, end))
                    index = end + 1
                }

                else -> return null to index
            }
        }
        return null to page.length
    }

    private fun closingQuote(page: String, from: Int, quote: Char): Int? {
        var index = from
        while (index < page.length) {
            when (page[index]) {
                '\\' -> index += 2
                quote -> return index
                '\n' -> return null
                else -> index++
            }
        }
        return null
    }

    private const val HEX_ESCAPE_LENGTH = 4
    private const val HEX_RADIX = 16
}
