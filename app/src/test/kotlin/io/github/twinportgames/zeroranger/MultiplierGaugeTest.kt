package io.github.twinportgames.zeroranger

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class MultiplierGaugeTest {
    private val h = 28

    @Test fun emptyAtZeroAndBelow() {
        assertEquals(0, ZrHud.fillRows(0.0, 500, h))
        assertEquals(0, ZrHud.fillRows(-5.0, 500, h))
        assertEquals(0, ZrHud.fillRows(Double.NaN, 500, h))
    }

    @Test fun halfNinetyAndFullAsDrawMultiplierComputesThem() {
        // floor(0.5 + juice * 28 / 1000) * 2
        assertEquals(14, ZrHud.fillRows(250.0, 500, h))   // 50%: floor(7.5) * 2
        assertEquals(26, ZrHud.fillRows(450.0, 500, h))   // 90%: floor(13.1) * 2
        assertEquals(28, ZrHud.fillRows(500.0, 500, h))   // full: the whole digit
        assertEquals(28, ZrHud.fillRows(700.0, 500, h))
        assertEquals(0, ZrHud.fillRows(1.0, 500, h))     // floor(0.528) = 0: the first row pair shows from juice 18
        assertEquals(2, ZrHud.fillRows(18.0, 500, h))
    }

    @Test fun fillGrowsInTwoRowSteps() {
        for (j in 1..499) {
            val r = ZrHud.fillRows(j.toDouble(), 500, h)
            assertEquals("juice $j", 0, r % 2); assertTrue(r in 0..h)
        }
    }

    @Test fun harderModeReadsJuiceShowOutOfFiveTwelve() {
        val g = ZrHud.gauge(difficulty = 1.0, juiceOne = 100.0, juiceShow = 256.0)!!
        assertEquals(256.0, g.juice, 0.0); assertEquals(512, g.jmax)
        assertEquals(14, ZrHud.fillRows(g.juice, g.jmax, h))
        assertEquals(28, ZrHud.fillRows(512.0, 512, h))
    }

    @Test fun easierModesReadJuiceOneOutOfFiveHundred() {
        for (d in listOf(0.0, -1.0)) {
            val g = ZrHud.gauge(d, juiceOne = 250.0, juiceShow = 999.0)!!
            assertEquals(250.0, g.juice, 0.0); assertEquals(500, g.jmax)
        }
        assertNull(ZrHud.gauge(0.0, Double.NaN, 3.0))
        assertNull(ZrHud.gauge(1.0, 3.0, Double.NaN))
    }

    @Test fun theHudCarriesTheGauge() {
        val v = ZrHud.read(true, 1.0, 0.0, 0.0, 2.0, Double.NaN, 5.0, 0.0, 0.0, 0.0, juiceOne = 300.0)!!
        assertEquals(ZrHud.Gauge(300.0, 500), v.gauge)
    }

    @Test fun theXAndTheDotAreNeverFilled() {
        // only digit tokens of the plan take a fill: the pieces the drawing fills are exactly the digits
        val plan = ZrLayout.multiplierPlan(ZrLayout.multiplierTokens("x1.5"), 160, 78, 12, 12, { 14 }, 28, 4)
        assertEquals(listOf('x', '1', '.', '5'), plan.map { it.token })
        assertEquals(listOf('1', '5'), plan.filter { ZrLayout.fillable(it.token) }.map { it.token })
        assertFalse(ZrLayout.fillable('x')); assertFalse(ZrLayout.fillable('.'))
    }
}

class LivesRowTest {
    private val iconW = 9; private val scoreW = 9 // widest score glyph plus its gap, per character
    private fun clockLeft(w: Int, clock: String) = w - 8 - (clock.length * scoreW - 1)

    @Test fun everyCountStaysClearOfTheTimeLabelInTate() {
        val w = 240
        for (clock in listOf("0:42.17", "9:59.99")) {
            val limit = clockLeft(w, clock) - ZrLayout.CLOCK_LABEL_W - ZrLayout.LIVES_MARGIN
            for (n in 0..99) {
                val plan = ZrLayout.livesPlan(n, 50, iconW, limit)
                val textW = plan.count?.let { it.length * scoreW } ?: 0
                val end = if (plan.count != null) 50 + iconW + 4 + textW else 50 + plan.icons * (iconW + ZrLayout.LIFE_GAP) - ZrLayout.LIFE_GAP
                if (n > 0) assertTrue("lives $n clock $clock ends at $end, limit $limit", end <= limit)
            }
        }
    }

    @Test fun fewLivesStayAsIcons_manyBecomeOneIconAndACount() {
        val limit = 240 - 8 - 62 - ZrLayout.CLOCK_LABEL_W - ZrLayout.LIVES_MARGIN
        assertEquals(ZrLayout.LivesPlan(3, null), ZrLayout.livesPlan(3, 50, iconW, limit))
        assertEquals(ZrLayout.LivesPlan(1, "x9"), ZrLayout.livesPlan(9, 50, iconW, limit))
        assertEquals(ZrLayout.LivesPlan(0, null), ZrLayout.livesPlan(0, 50, iconW, limit))
    }

    @Test fun withoutAClockTheRowRunsToTheMargin() {
        assertEquals(ZrLayout.LivesPlan(8, null), ZrLayout.livesPlan(8, 50, iconW, 240 - 9))
    }
}

/**
 * Renders the chain gauge at 0, 50, 90 and 100 percent, and the tate top row with 9 lives and the longest clock, through the layout functions the app
 * draws with ([ZrHud.fillRows], [ZrLayout.fillable], [ZrLayout.multiplierPlan], [ZrLayout.livesPlan]). Runs only when ZR_FRAME_DUMP names a folder of
 * `<sprite>_<frame>.bin` files (host-query format, from the user's own data.win) and ZR_RENDER_DIR a folder for the pictures; neither is kept in this repo.
 */
class GaugeRenderTest {
    private class Canvas(val w: Int, val h: Int) {
        val px = IntArray(w * h) { 0xFF000000.toInt() }
        fun draw(f: Frame, x: Int, y: Int, tint: Int?, rows: Int = f.h) {
            for (j in f.h - rows until f.h) for (i in 0 until f.w) {
                val c = f.px[j * f.w + i]; val X = x + i; val Y = y + j
                if (c ushr 24 != 0 && X in 0 until w && Y in 0 until h) px[Y * w + X] = tint ?: c
            }
        }
    }

    @Test fun rendersTheGaugeAndTheTateTopRow() {
        val dump = System.getenv("ZR_FRAME_DUMP"); val outDir = System.getenv("ZR_RENDER_DIR")
        org.junit.Assume.assumeTrue(dump != null && outDir != null)
        fun read(s: Int, i: Int): Frame? = File(dump, "${s}_$i.bin").takeIf { it.isFile }?.readBytes()?.let { ZrWeapons.decode(it) }?.let { Frame(it.first, it.second, it.third) }
        val digits = (0..9).map { read(ZrArt.MULT_DIGITS, it)!!.trimmed()!! }
        val mx = read(ZrArt.MULT_STUFF, 0)!!.trimmed()!!; val dot = read(ZrArt.MULT_STUFF, 2)!!.trimmed()!!
        // the gauge, four panels, the digits' fill as the app draws it
        val S = 4; val pw = 120; val ph = 56
        val g = Canvas(pw * 4, ph)
        for ((n, juice) in listOf(0.0, 250.0, 450.0, 500.0).withIndex()) {
            val sub = Canvas(pw, ph)
            for (piece in ZrLayout.multiplierPlan(ZrLayout.multiplierTokens("x1.5"), pw / 2, 14, mx.w, mx.h, { digits[it].w }, digits[0].h, dot.w)) when (piece.token) {
                'x' -> sub.draw(mx, piece.x, piece.y, ZrColors.ORANGE)
                '.' -> sub.draw(dot, piece.x, piece.y, ZrColors.ORANGE)
                else -> { val d = digits[piece.token - '0']; sub.draw(d, piece.x, piece.y, ZrColors.PEACH); if (ZrLayout.fillable(piece.token)) sub.draw(d, piece.x, piece.y, ZrColors.ORANGE, ZrHud.fillRows(juice, 500, d.h)) }
            }
            for (y in 0 until ph) for (x in 0 until pw) g.px[y * g.w + n * pw + x] = sub.px[y * pw + x]
        }
        File(outDir, "gauge_0_50_90_100.png").writeBytes(png(g.w * S, g.h * S) { x, y -> g.px[y / S * g.w + x / S] })
        // the tate top row: 9 lives, then 3, with the longest clock
        fun face(sprite: Int, chars: String, space: Int): Pair<Map<Char, Frame>, Int> =
            chars.withIndex().mapNotNull { (i, c) -> read(sprite, i)?.trimmedSideways()?.let { c to it } }.toMap() to space
        val white = face(ZrArt.WHITE_FONT, String(CharArray(ZrArt.WHITE_CHARS) { (32 + it).toChar() }), 5)
        val score = face(ZrArt.SCORE_FONT, ZrArt.SCORE_CHARS, 8)
        fun width(f: Pair<Map<Char, Frame>, Int>, s: String) = s.sumOf { c -> (if (c != ' ') f.first[c]?.let { it.w + 1 } else null) ?: f.second } - 1
        fun text(cv: Canvas, f: Pair<Map<Char, Frame>, Int>, x: Int, y: Int, s: String, col: Int) { var cx = x; for (c in s) { val gl = if (c != ' ') f.first[c] else null; if (gl == null) cx += f.second else { cv.draw(gl, cx, y, col); cx += gl.w + 1 } } }
        val lifeIcon = read(ZrArt.LIVES, 0)!!.trimmed()!!
        val w = 240; val rows = listOf(9 to "9:59.99", 6 to "0:42.17", 3 to "0:42.17", 20 to "9:59.99")
        val t = Canvas(w, 26 * rows.size)
        for ((r, rowSpec) in rows.withIndex()) {
            val (n, clock) = rowSpec; val oy = r * 26
            for (x in 8 until w - 8) t.px[(oy + 24) * w + x] = ZrColors.DTEAL
            val clockX = w - 8 - width(score, clock)
            val plan = ZrLayout.livesPlan(n, 50, lifeIcon.w, clockX - ZrLayout.CLOCK_LABEL_W - ZrLayout.LIVES_MARGIN)
            text(t, white, 8, oy + 8, "LIVES", ZrColors.TEAL)
            for (i in 0 until plan.icons) t.draw(lifeIcon, 50 + i * (lifeIcon.w + ZrLayout.LIFE_GAP), oy + 5, ZrColors.ORANGE)
            plan.count?.let { text(t, score, 50 + lifeIcon.w + 4, oy + 6, it, ZrColors.ORANGE) }
            text(t, score, clockX, oy + 6, clock, ZrColors.PEACH); text(t, white, clockX - ZrLayout.CLOCK_LABEL_W, oy + 8, "TIME", ZrColors.TEAL)
        }
        File(outDir, "tate_lives_time.png").writeBytes(png(t.w * S, t.h * S) { x, y -> t.px[y / S * t.w + x / S] })
    }

    private fun png(w: Int, h: Int, rgb: (Int, Int) -> Int): ByteArray {
        val raw = java.io.ByteArrayOutputStream()
        java.util.zip.DeflaterOutputStream(raw).use { z -> for (y in 0 until h) { z.write(0); for (x in 0 until w) { val c = rgb(x, y); z.write(c shr 16); z.write(c shr 8); z.write(c) } } }
        val out = java.io.ByteArrayOutputStream(); val d = java.io.DataOutputStream(out)
        fun chunk(type: String, data: ByteArray) {
            val body = type.toByteArray(Charsets.US_ASCII) + data
            d.writeInt(data.size); d.write(body); d.writeInt(java.util.zip.CRC32().apply { update(body) }.value.toInt())
        }
        d.write(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A))
        chunk("IHDR", java.io.ByteArrayOutputStream().also { java.io.DataOutputStream(it).apply { writeInt(w); writeInt(h); write(byteArrayOf(8, 2, 0, 0, 0)) } }.toByteArray())
        chunk("IDAT", raw.toByteArray()); chunk("IEND", ByteArray(0))
        return out.toByteArray()
    }
}
