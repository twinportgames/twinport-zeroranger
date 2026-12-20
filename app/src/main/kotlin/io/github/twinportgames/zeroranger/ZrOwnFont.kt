package io.github.twinportgames.zeroranger

/**
 * Twinport's own pixel font for ZeroRanger's screens that exist before any game data does (the first-run import screen, and the
 * fallback when the game's art cannot be read). Original work, drawn for this project: 6 columns by 7 rows, wide and squared like
 * a shoot-'em-up score line, with single-pixel corner notches. It is not traced from any ZeroRanger sprite and uses none of its
 * pixels (docs/reference/redistribution.md). Upper case only; lower case draws as upper case; an unknown character draws as a box.
 *
 * Styles: [pixels] can shear the glyph to the right by up to two pixels (slant, the italic of the game's lettering) and double each
 * column (bold). The glyph table is data so tests can check that every character the screens print is covered.
 */
object ZrOwnFont {
    const val W = 6
    const val H = 7
    const val ADVANCE = 7

    private val glyphs: Map<Char, List<String>> = buildMap {
        fun g(c: Char, rows: String) { put(c, rows.split('/')) }
        g(' ', "....../....../....../....../....../....../......")
        g('A', "..##../.#..#./#....#/#....#/######/#....#/#....#")
        g('B', "#####./#....#/#....#/#####./#....#/#....#/#####.")
        g('C', ".#####/#...../#...../#...../#...../#...../.#####")
        g('D', "#####./#....#/#....#/#....#/#....#/#....#/#####.")
        g('E', "######/#...../#...../#####./#...../#...../######")
        g('F', "######/#...../#...../#####./#...../#...../#.....")
        g('G', ".#####/#...../#...../#..###/#....#/#....#/.#####")
        g('H', "#....#/#....#/#....#/######/#....#/#....#/#....#")
        g('I', "######/..##../..##../..##../..##../..##../######")
        g('J', "....##/.....#/.....#/.....#/#....#/#....#/.####.")
        g('K', "#....#/#...#./#..#../###.../#..#../#...#./#....#")
        g('L', "#...../#...../#...../#...../#...../#...../######")
        g('M', "#....#/##..##/#.##.#/#.##.#/#....#/#....#/#....#")
        g('N', "#....#/##...#/#.#..#/#..#.#/#...##/#....#/#....#")
        g('O', ".####./#....#/#....#/#....#/#....#/#....#/.####.")
        g('P', "#####./#....#/#....#/#####./#...../#...../#.....")
        g('Q', ".####./#....#/#....#/#....#/#..#.#/#...#./.###.#")
        g('R', "#####./#....#/#....#/#####./#..#../#...#./#....#")
        g('S', ".#####/#...../#...../.####./.....#/.....#/#####.")
        g('T', "######/..##../..##../..##../..##../..##../..##..")
        g('U', "#....#/#....#/#....#/#....#/#....#/#....#/.####.")
        g('V', "#....#/#....#/#....#/#....#/.#..#./.#..#./..##..")
        g('W', "#....#/#....#/#....#/#.##.#/#.##.#/##..##/#....#")
        g('X', "#....#/.#..#./..##../..##../..##../.#..#./#....#")
        g('Y', "#....#/.#..#./..##../..##../..##../..##../..##..")
        g('Z', "######/.....#/....#./...#../..#.../.#..../######")
        g('0', ".####./#...##/#..#.#/#.#..#/##...#/#....#/.####.")
        g('1', "..##../.###../..##../..##../..##../..##../######")
        g('2', ".####./#....#/.....#/..###./.#..../#...../######")
        g('3', "#####./.....#/.....#/..###./.....#/.....#/#####.")
        g('4', "...##./..#.#./.#..#./#...#./######/....#./....#.")
        g('5', "######/#...../#####./.....#/.....#/#....#/.####.")
        g('6', ".####./#...../#####./#....#/#....#/#....#/.####.")
        g('7', "######/.....#/....#./...#../..#.../..#.../..#...")
        g('8', ".####./#....#/#....#/.####./#....#/#....#/.####.")
        g('9', ".####./#....#/#....#/.#####/.....#/.....#/.####.")
        g('.', "....../....../....../....../....../.##.../.##...")
        g(',', "....../....../....../....../.##.../..#.../.#....")
        g(':', "....../.##.../.##.../....../.##.../.##.../......")
        g('-', "....../....../....../.####./....../....../......")
        g('+', "....../..##../..##../######/..##../..##../......")
        g('/', ".....#/.....#/....#./...#../..#.../.#..../#.....")
        g('!', "..##../..##../..##../..##../..##../....../..##..")
        g('?', ".####./#....#/.....#/...##./..#.../....../..#...")
        g('\'', "..##../..##../.#..../....../....../....../......")
        g('(', "...##./..#.../.#..../.#..../.#..../..#.../...##.")
        g(')', ".##.../...#../....#./....#./....#./...#../.##...")
        g('%', "##...#/##..#./....#./...#../..#.../.#..##/#...##")
        g('_', "....../....../....../....../....../....../######")
        g('=', "....../....../.####./....../.####./....../......")
        g('>', "#...../.#..../..#.../...#../..#.../.#..../#.....")
        g('<', ".....#/....#./...#../..#.../...#../....#./.....#")
    }

    private val unknown = List(H) { "######" }

    /** The seven rows of [c], six characters each, '#' lit. */
    fun glyph(c: Char): List<String> = glyphs[c] ?: glyphs[c.uppercaseChar()] ?: unknown

    fun has(c: Char): Boolean = glyphs.containsKey(c) || glyphs.containsKey(c.uppercaseChar())

    /** Characters in [text] the font has no glyph for. */
    fun missing(text: String): Set<Char> = text.filter { !has(it) }.toSet()

    /** Width in pixels of [text]: one advance per character less the trailing gap, one more per character when [bold]. */
    fun measure(text: String, bold: Boolean = false): Int = if (text.isEmpty()) 0 else text.length * (ADVANCE + if (bold) 1 else 0) - 1

    /** Calls [dot] for each lit pixel of [text] drawn with its top-left at ([x], [y]). */
    fun pixels(text: String, x: Int, y: Int, slant: Boolean, bold: Boolean, dot: (Int, Int) -> Unit) {
        var cx = x
        for (ch in text) {
            val rows = glyph(ch)
            for (r in 0 until H) {
                val shear = if (slant) (H - 1 - r) / 3 else 0
                for (c in 0 until W) if (rows[r][c] == '#') {
                    dot(cx + c + shear, y + r)
                    if (bold) dot(cx + c + shear + 1, y + r)
                }
            }
            cx += ADVANCE + if (bold) 1 else 0
        }
    }
}
