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

    private fun isRule(line: String) = line.isNotEmpty() && line.all { it == '=' }

    /**
     * The text as paragraphs: the source file is hard-wrapped, so a line that looks filled (60 characters or more) continues on the next
     * one, which stops a short last word standing alone after wrapping. Blank lines, '=' rules and short lines end a paragraph.
     */
    fun paragraphs(text: String): List<String> {
        val out = ArrayList<String>()
        var cur = StringBuilder()
        fun flush() { if (cur.isNotEmpty()) { out += cur.toString(); cur = StringBuilder() } }
        for (raw in text.split('\n')) {
            val line = raw.trim()
            if (line.isEmpty()) { flush(); out += ""; continue }
            if (isRule(line)) { flush(); out += "="; continue }
            if (cur.isNotEmpty()) cur.append(' ')
            cur.append(line)
            if (line.length < 60) flush()
        }
        flush()
        return out
    }

    /** Wraps [text] to [maxWidth] pixels of the own font; a word wider than the line is cut, a rule ("=") becomes a line of '=' and a blank line stays blank. */
    fun wrap(text: String, maxWidth: Int): List<String> {
        fun width(x: String) = ZrOwnFont.measure(x)
        val rule = "=".repeat(((maxWidth + 1) / (ZrOwnFont.ADVANCE)).coerceAtLeast(1))
        val out = ArrayList<String>()
        for (para in paragraphs(text)) {
            if (para == "=") { out += rule; continue }
            var line = ""
            for (word0 in printable(para).split(' ').filter { it.isNotEmpty() }) {
                var word = word0
                while (width(word) > maxWidth) { // a word wider than the line: cut it where it no longer fits
                    if (line.isNotEmpty()) { out += line; line = "" }
                    var n = word.length - 1; while (n > 1 && width(word.substring(0, n)) > maxWidth) n--
                    out += word.substring(0, n); word = word.substring(n)
                }
                val t = if (line.isEmpty()) word else "$line $word"
                if (line.isNotEmpty() && width(t) > maxWidth) { out += line; line = word } else line = t
            }
            out += line
        }
        return out
    }

    fun maxScroll(lines: Int, rows: Int = ROWS) = maxOf(0, lines - rows)
    fun scrolled(scroll: Int, delta: Int, lines: Int, rows: Int = ROWS) = (scroll + delta).coerceIn(0, maxScroll(lines, rows))
}
