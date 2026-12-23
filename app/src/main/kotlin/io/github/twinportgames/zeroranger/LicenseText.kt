package io.github.twinportgames.zeroranger

/**
 * The third-party licence text (assets/licenses.txt) made ready for the LICENSES page: characters the own font cannot draw are swapped
 * for a close one or a space, and the text is wrapped to a width in canvas pixels. Pure, so it can be tested without a device.
 */
object LicenseText {
    /** Rows of text the page shows at once, and the lines one D-pad press moves. */
    const val ROWS = 25
    const val STEP = 3

    fun printable(s: String): String = buildString {
        for (c in s) append(
            when {
                c == '"' || c == '`' -> '\''
                c == ';' -> ','
                c == '\t' -> ' '
                c.code < 127 && ZrOwnFont.has(c) -> c
                else -> ' '
            }
        )
    }

    fun wrap(text: String, maxWidth: Int): List<String> = text.split('\n').flatMap { para ->
        val words = printable(para).split(' ').filter { it.isNotEmpty() }
        if (words.isEmpty()) listOf("") else ZrLayout.wrap(words.joinToString(" "), maxWidth) { ZrOwnFont.measure(it) }
    }

    fun maxScroll(lines: Int, rows: Int = ROWS) = maxOf(0, lines - rows)
    fun scrolled(scroll: Int, delta: Int, lines: Int, rows: Int = ROWS) = (scroll + delta).coerceIn(0, maxScroll(lines, rows))
}
