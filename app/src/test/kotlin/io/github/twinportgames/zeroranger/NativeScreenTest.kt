package io.github.twinportgames.zeroranger

import io.github.twinportgames.core.CompanionTurn
import org.junit.Assert.*
import org.junit.Test

class ZrOwnFontTest {
    @Test fun everyGlyphIsSevenRowsOfSixColumns() {
        for (c in "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789 .,:-+/!?'()%_=<>") {
            val g = ZrOwnFont.glyph(c)
            assertEquals("rows of $c", ZrOwnFont.H, g.size)
            g.forEach { assertEquals("width of $c", ZrOwnFont.W, it.length) }
        }
    }

    @Test fun coversTheScreenTexts() {
        val texts = listOf(
            "ZERORANGER", "TWINPORT V0.1.0 - FIRST RUN", "IMPORT FOLDER", "IMPORT ZIP", "IMPORT SAVES", "REMOVE GAME DATA", "SURE? REMOVE",
            "COPY YOUR OWN ZERORANGER FOLDER", "FOLDER THAT HOLDS DATA.WIN", "NO GAME DATA IS INCLUDED IN THIS APP", "BEFORE YOU PLAY", "NEEDED  DATA.WIN  OPTIONS.INI",
            "COPYING DATA.WIN  (1/84)", "37 OF 137 MB", "IMPORT FAILED", "IMPORTED 3 SAVE FILES. THE OLD SAVES WERE KEPT AS SAVES.PREVIOUS.", "LIVES 2", "MULTIPLIER X1.0", "TIME 0:42.17", "60 FPS", "FPS OFF", "PAUSE",
        )
        texts.forEach { assertEquals("missing in: $it", emptySet<Char>(), ZrOwnFont.missing(it)) }
    }

    @Test fun lowerCaseDrawsAsUpperAndUnknownIsABox() {
        assertEquals(ZrOwnFont.glyph('A'), ZrOwnFont.glyph('a'))
        assertTrue(ZrOwnFont.glyph('\u0001').all { it == "######" })
        assertFalse(ZrOwnFont.has('\u0001'))
    }

    @Test fun measureAndSlant() {
        assertEquals(0, ZrOwnFont.measure(""))
        assertEquals(3 * 7 - 1, ZrOwnFont.measure("ABC"))
        val plain = ArrayList<Pair<Int, Int>>(); val slanted = ArrayList<Pair<Int, Int>>()
        ZrOwnFont.pixels("I", 0, 0, false, false) { x, y -> plain += x to y }
        ZrOwnFont.pixels("I", 0, 0, true, false) { x, y -> slanted += x to y }
        assertEquals(plain.size, slanted.size)
        assertEquals(0, plain.minOf { it.first })
        assertTrue(slanted.maxOf { it.first } > plain.maxOf { it.first }) // the top of the letter leans right of its foot
        val top = slanted.filter { it.second == 0 }.minOf { it.first }; val foot = slanted.filter { it.second == 6 }.minOf { it.first }
        assertTrue(top >= foot)
    }
}

class FrameTest {
    private fun frame(w: Int, h: Int, vararg lit: Pair<Int, Int>) = Frame(w, h, IntArray(w * h).also { px -> lit.forEach { (x, y) -> px[y * w + x] = 0xFFFFFFFF.toInt() } })

    @Test fun boundsAreTheLitPixels() {
        val f = frame(10, 10, 3 to 2, 6 to 7)
        assertArrayEquals(intArrayOf(3, 2, 7, 8), f.bounds())
        assertNull(frame(4, 4).bounds())
    }

    @Test fun glyphTrimKeepsTheFullCellHeight() {
        val g = frame(10, 10, 3 to 2, 6 to 7).trimmedSideways()!!
        assertEquals(4, g.w); assertEquals(10, g.h)
        assertEquals(0xFFFFFFFF.toInt(), g.px[2 * 4 + 0]); assertEquals(0xFFFFFFFF.toInt(), g.px[7 * 4 + 3])
        assertNull(frame(4, 4).trimmedSideways())
    }

    @Test fun iconTrimIsTightOnAllSides() {
        val g = frame(10, 10, 3 to 2, 6 to 7).trimmed()!!
        assertEquals(4, g.w); assertEquals(6, g.h)
    }
}

class NativeFitTest {
    @Test fun canvasFollowsTheAspect() {
        assertEquals(240 to 320, NativeFit.canvas(960, 1280))
        assertEquals(320 to 240, NativeFit.canvas(1280, 960))
        assertEquals(240 to 320, NativeFit.canvas(1920, 1080, portrait = true))
    }

    @Test fun duoScales() {
        assertEquals(4, NativeFit.scale(1280, 960, 320, 240))
        assertEquals(4, NativeFit.scale(960, 1280, 240, 320))
        assertEquals(3, NativeFit.scale(1920, 1080, 240, 320))
        assertEquals(1, NativeFit.scale(100, 100, 240, 320))
    }

    private fun hits(portrait: Boolean, x: Int, y: Int): Int? {
        val pause = ZrLayout.pause(portrait); val fps = ZrLayout.fps(portrait)
        fun inside(b: IntArray) = x in b[0]..b[2] && y in b[1]..b[3]
        return when { inside(pause) -> ZrLayout.ID_PAUSE; inside(fps) -> ZrLayout.ID_FPS; else -> null }
    }

    /** A finger on the physical display at rotation [turns], mapped like RotatedFrame and NativeView do, lands on the button drawn there. */
    private fun touchAt(turns: Int, canvasX: Int, canvasY: Int, w: Int, h: Int): Int? {
        val (lw, lh) = CompanionTurn.logicalSize(turns, w, h)
        val (cw, ch) = NativeFit.canvas(lw, lh)
        val s = NativeFit.scale(lw, lh, cw, ch); val (ox, oy) = NativeFit.origin(lw, lh, cw, ch, s)
        val (px, py) = CompanionTurn.toPhysical(turns, ox + (canvasX + 0.5f) * s, oy + (canvasY + 0.5f) * s, w, h)
        val (lx, ly) = CompanionTurn.toLogical(turns, px, py, w, h)
        val (x, y) = NativeFit.toCanvas(lx, ly, lw, lh, cw, ch)
        assertEquals(canvasX to canvasY, x to y)
        return hits(ch > cw, x, y)
    }

    @Test fun touchesReachTheButtonsAtRotationZeroAndNinety() {
        for (turns in listOf(0, 1, 2, 3)) {
            val portrait = turns and 1 == 1
            val p = ZrLayout.pause(portrait); val f = ZrLayout.fps(portrait)
            assertEquals(ZrLayout.ID_PAUSE, touchAt(turns, (p[0] + p[2]) / 2, (p[1] + p[3]) / 2, 1280, 960))
            assertEquals(ZrLayout.ID_FPS, touchAt(turns, (f[0] + f[2]) / 2, (f[1] + f[3]) / 2, 1280, 960))
            assertNull(touchAt(turns, 120, 120, 1280, 960))
        }
    }

    @Test fun buttonsDoNotOverlapAndStayOnTheCanvas() {
        for (portrait in listOf(false, true)) {
            val p = ZrLayout.pause(portrait); val f = ZrLayout.fps(portrait); val (cw, ch) = if (portrait) 240 to 320 else 320 to 240
            assertTrue(p[2] < f[0] || p[3] < f[1])
            for (b in listOf(p, f)) { assertTrue(b[0] >= 0 && b[1] > ZrLayout.rule(portrait) && b[2] < cw && b[3] < ch) }
        }
    }

    @Test fun touchOutsideTheCanvasIsOutside() {
        val (x, _) = NativeFit.toCanvas(5f, 100f, 1920, 1080, 240, 320)
        assertTrue(x < 0)
    }
}

class ZrLayoutTest {
    @Test fun multiplierTokens() {
        assertEquals(listOf('1', '.', '0'), ZrLayout.multiplierTokens("x1.0"))
        assertEquals(listOf('1', '2', '.', '5'), ZrLayout.multiplierTokens("x12.5"))
        assertEquals(listOf('5'), ZrLayout.multiplierTokens("x5"))
        assertTrue(ZrLayout.multiplierTokens("x").isEmpty())
    }

    @Test fun wrapBreaksOnWordsAndKeepsParagraphs() {
        val m = { s: String -> s.length * 6 }
        assertEquals(listOf("AAA BBB", "CCC"), ZrLayout.wrap("AAA BBB CCC", 7 * 6, m))
        assertEquals(listOf("AAAAAAAAAA", "B"), ZrLayout.wrap("AAAAAAAAAA B", 6 * 6, m))
        assertEquals(listOf("A", "B"), ZrLayout.wrap("A\nB", 100, m))
    }
}
