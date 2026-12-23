package io.github.twinportgames.zeroranger

import android.graphics.Bitmap
import android.graphics.Canvas
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The idle card is the logo straight on the emblem: no black box, no corner pieces, the logo's 1 px black edge drawn before the logo. */
class IdleCardTest {
    private class Rec : Pen(Canvas(), ArrayList()) {
        val rects = ArrayList<IntArray>()
        class Blit(val b: Bitmap, val x: Int, val y: Int, val tint: Int?)
        val blits = ArrayList<Blit>()
        override fun rect(x0: Int, y0: Int, x1: Int, y1: Int, color: Int) { rects += intArrayOf(x0, y0, x1, y1, color) }
        override fun bitmap(b: Bitmap, x: Int, y: Int, tint: Int?) { blits += Blit(b, x, y, tint) }
    }

    // android.jar's Bitmap has no public constructor; the tests only compare identities
    private fun bmp(): Bitmap {
        val u = Class.forName("sun.misc.Unsafe"); val f = u.getDeclaredField("theUnsafe"); f.isAccessible = true
        return u.getMethod("allocateInstance", Class::class.java).invoke(f.get(null), Bitmap::class.java) as Bitmap
    }

    private fun art(): ZrArt {
        val face = SpriteFace(mapOf('A' to bmp(), 'B' to bmp()), 4, 8)
        val list = List(4) { bmp() }
        return ZrArt(face, face, emptyList(), bmp(), bmp(), bmp(), emptyList(), emptyList(), list, list, bmp(), bmp(), bmp(), bmp(), bmp(), bmp(), bmp(), bmp())
    }

    private fun run(line: String?): Pair<Rec, ZrArt> { val a = art(); val r = Rec(); ZrScreens.idleCard(r, a, 320, 240, line, null); return r to a }

    @Test fun noFilledRectAndNoCornerPieces() {
        for (line in listOf(null, "AB")) {
            val (r, a) = run(line)
            assertTrue("no filled rect, line=$line", r.rects.isEmpty())
            val corners = (a.cornersTeal + a.cornersOrange).toSet()
            assertTrue("no corner piece, line=$line", r.blits.none { it.b in corners })
        }
    }

    @Test fun logoEdgeIsDrawnBeforeTheLogo() {
        val (r, a) = run(null)
        val logoDraws = r.blits.withIndex().filter { it.value.b === a.logoSmall }
        assertEquals(9, logoDraws.size)
        val plain = logoDraws.last()
        assertEquals(null, plain.value.tint)
        assertEquals("the logo is the last logo draw", r.blits.lastIndex, plain.index)
        val edge = logoDraws.dropLast(1).map { it.value }
        assertTrue("edge is black", edge.all { it.tint == ZrColors.K })
        val offs = edge.map { (it.x - plain.value.x) to (it.y - plain.value.y) }.toSet()
        assertEquals(setOf(-1 to -1, 0 to -1, 1 to -1, -1 to 0, 1 to 0, -1 to 1, 0 to 1, 1 to 1), offs)
    }

    @Test fun statusLineHasTheSameEdgeAndNoBox() {
        val (r, a) = run("AB")
        val glyphA = a.white.glyphs.getValue('A')
        val draws = r.blits.filter { it.b === glyphA }
        assertEquals(9, draws.size)
        assertEquals(8, draws.count { it.tint == ZrColors.K })
        assertEquals(ZrColors.PEACH, draws.last().tint)
    }

    /** Writes the draw ops of the real idleCard to app/build/idle-ops.json for the mock-comparison render (a tool reads it, nothing asserts on it). */
    @Test fun dumpOpsForRender() {
        val (r, a) = run(null)
        val names = mapOf(a.hatchLeft to "hatchLeft", a.hatchRight to "hatchRight", a.logoSmall to "logo")
        val ops = r.blits.joinToString(",") { """{"b":"${names[it.b] ?: "?"}","x":${it.x},"y":${it.y},"tint":${it.tint ?: "null"}}""" }
        val dir = java.io.File("build"); dir.mkdirs()
        java.io.File(dir, "idle-ops.json").writeText("""{"w":320,"h":240,"rects":${r.rects.size},"ops":[$ops]}""")
    }
}
