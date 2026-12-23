package io.github.twinportgames.zeroranger

import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File
import java.util.zip.CRC32
import java.util.zip.DeflaterOutputStream

private const val T = 0; private const val BLACK = 0xFF000000.toInt(); private const val RING = 0xFF008080.toInt(); private const val FIRE = 0xFFFF8000.toInt()

/** A frame from rows of characters: '.' transparent, '0' black, '1' teal, 'S' orange. */
private fun art(vararg rows: String) = Frame(rows[0].length, rows.size, IntArray(rows[0].length * rows.size) { i ->
    when (rows[i / rows[0].length][i % rows[0].length]) { '0' -> BLACK; '1' -> RING; 'S' -> FIRE; else -> T }
})

/** The host query's bytes for a frame: width and height as little-endian int32, then RGBA. */
private fun bytes(f: Frame): ByteArray {
    val out = ByteArray(8 + f.w * f.h * 4)
    fun i32(o: Int, v: Int) { for (k in 0..3) out[o + k] = (v shr (8 * k)).toByte() }
    i32(0, f.w); i32(4, f.h)
    f.px.forEachIndexed { i, c -> val o = 8 + i * 4; out[o] = (c shr 16).toByte(); out[o + 1] = (c shr 8).toByte(); out[o + 2] = c.toByte(); out[o + 3] = (c ushr 24).toByte() }
    return out
}

class SteadyFrameTest {
    // a small pickup: a body that never changes, and a comet pixel that is somewhere else in every frame, once on top of the body
    private val frames = listOf(
        art(".....", ".010S", ".1S1.", ".010.", "....."),
        art("S....", ".010.", ".1S1.", ".010.", "....."),
        art(".....", ".010.", ".1S1.", ".01S.", "....."),
        art(".....", ".010.", ".1S1.", ".010.", "..S.."),
    )
    private val body = art(".....", ".010.", ".1S1.", ".010.", ".....")

    @Test fun steadyKeepsOnlyWhatNeverMoves() {
        assertArrayEquals(body.px, Frame.steady(frames)!!.px)
    }

    @Test fun oneFrameIsItself_andNoFramesOrMixedSizesAreNothing() {
        assertArrayEquals(frames[0].px, Frame.steady(listOf(frames[0]))!!.px)
        assertNull(Frame.steady(emptyList()))
        assertNull(Frame.steady(listOf(frames[0], art("..", ".."))))
    }

    @Test fun transparentPixelsCountAsOneValueWhateverTheirColour() {
        val a = Frame(1, 1, intArrayOf(0x00112233)); val b = Frame(1, 1, intArrayOf(0x00445566)); val c = Frame(1, 1, intArrayOf(FIRE))
        assertEquals(0, Frame.steady(listOf(a, b, c))!!.px[0])
    }

    @Test fun takenIconIsTheSteadyBodyTrimmed() {
        val icon = ZrCollectibles.takenIcon(frames)!!
        assertEquals(3, icon.w); assertEquals(3, icon.h)
        assertEquals(0, icon.px.count { it == FIRE } - 1) // the S pixel only: no comet
    }
}

class HudPiecesTest {
    private fun solid(w: Int, h: Int, x0: Int, y0: Int, x1: Int, y1: Int) = Frame(w, h, IntArray(w * h) { i -> if (i % w in x0 until x1 && i / w in y0 until y1) -1 else 0 })

    /** A stand-in data.win holding frames of the pinned build's sizes; the multiplier sprite's four frames are told apart by their width. */
    private fun source(sprite: Int, index: Int): ByteArray? = when (sprite) {
        ZrArt.MULT_DIGITS -> if (index in 0..9) bytes(solid(20, 28, 2, 3, 16, 25)) else null
        ZrArt.MULT_STUFF -> when (index) { 0 -> bytes(solid(15, 14, 0, 1, 12, 13)); 1 -> bytes(solid(15, 14, 2, 1, 14, 13)); 2 -> bytes(solid(15, 14, 0, 1, 4, 9)); 3 -> bytes(solid(15, 14, 2, 1, 6, 9)); else -> null }
        ZrCollectibles.TAKEN_SPRITE -> if (index in 0 until ZrCollectibles.TAKEN_FRAMES) bytes(Frame(23, 23, IntArray(23 * 23) { i -> val x = i % 23; val y = i / 23; if (x in 4..18 && y in 4..18) RING else if (x == index && y == 0) FIRE else 0 })) else null
        ZrCollectibles.HIDE_SPRITE -> if (index == 0 || index == 11) bytes(solid(15, 15, 0, 0, 15, 15)) else null
        else -> null
    }

    @Test fun theDotIsTheGamesDotFrameNotTheShadowOfTheX() {
        // draw_multiplier draws spr_multiplier_stuff frame 0 (the x) and frame 2 (the dot) in the main colour; frames 1 and 3 are their shadows
        assertEquals(0, ZrArt.MULT_X_FRAME); assertEquals(2, ZrArt.MULT_DOT_FRAME)
        val p = ZrArt.hudPieces(::source)!!
        assertEquals(12, p.multX.w); assertEquals(12, p.multX.h)
        assertEquals(4, p.multDot.w); assertEquals(8, p.multDot.h)
        assertEquals(10, p.digits.size)
    }

    @Test fun theTakenCollectibleHasNoCometAndFitsTheSlotShape() {
        val p = ZrArt.hudPieces(::source)!!
        assertEquals(15, p.bonus.w); assertEquals(15, p.bonus.h)
        assertEquals(0, p.bonus.px.count { it == FIRE })
        assertEquals(15, p.bonusFill.w); assertEquals(15, p.bonusOutline.w)
    }

    @Test fun aDifferentBuildGivesNothing() {
        assertNull(ZrArt.hudPieces { _, _ -> null })
        assertNull(ZrArt.hudPieces { s, i -> if (s == ZrCollectibles.TAKEN_SPRITE && i == 7) null else source(s, i) })
    }
}

class HudPlanTest {
    @Test fun multiplierPlanCentresTheRowAndHangsTheDotBelowTheBaseline() {
        // x 12x12, digits 14 wide and 22 tall, dot 4 wide: 12 + 3 + 14 + 1 + 4 + 1 + 14 = 49
        val plan = ZrLayout.multiplierPlan(listOf('1', '.', '5'), cx = 160, y = 78, xW = 12, xH = 12, digitW = { 14 }, digitH = 22, dotW = 4)
        assertEquals(listOf('x', '1', '.', '5'), plan.map { it.token })
        val x0 = 160 - 49 / 2
        assertEquals(listOf(x0, x0 + 15, x0 + 30, x0 + 35), plan.map { it.x })
        assertEquals(78 + 22 - 12 - 4, plan[0].y)          // the x sits 4 above the digits' foot
        assertEquals(78, plan[1].y); assertEquals(78, plan[3].y)
        assertEquals(78 + 22 - ZrLayout.DOT_ABOVE_FOOT, plan[2].y) // the dot's block ends on the digits' foot, its tail hangs below
        assertEquals(4, ZrLayout.DOT_ABOVE_FOOT)
    }

    @Test fun multiplierPlanWithoutDigitsIsEmpty() {
        assertTrue(ZrLayout.multiplierPlan(emptyList(), 160, 78, 12, 12, { 14 }, 22, 4).isEmpty())
    }

    @Test fun collectibleSlotsAreDrawnAsTheStageClearScreenDoes() {
        // taken: the icon in its own colours, nothing under it; not taken: the slot shape in black, then its outline in teal
        assertEquals(listOf(ZrLayout.SlotLayer(ZrLayout.SlotPiece.TAKEN, null)), ZrLayout.collectibleLayers(true))
        assertEquals(listOf(ZrLayout.SlotLayer(ZrLayout.SlotPiece.FILL, ZrColors.K), ZrLayout.SlotLayer(ZrLayout.SlotPiece.OUTLINE, ZrColors.TEAL)), ZrLayout.collectibleLayers(false))
    }
}

/**
 * Renders the multiplier and the collectible row from real frames through the same code the app uses ([ZrArt.hudPieces], [ZrLayout.multiplierPlan],
 * [ZrLayout.collectibleLayers], [ZrScreens.collectibleSlot]). Runs only when ZR_FRAME_DUMP names a folder of `<sprite>_<frame>.bin` files in the host
 * query's format, dumped from the user's own data.win; the picture goes to ZR_RENDER_OUT. Neither is kept in this repo.
 */
class HudRenderTest {
    @Test fun rendersTheMultiplierAndTheCollectibleRow() {
        val dump = System.getenv("ZR_FRAME_DUMP"); val out = System.getenv("ZR_RENDER_OUT")
        assumeTrue(dump != null && out != null)
        val p = ZrArt.hudPieces { s, i -> File(dump, "${s}_$i.bin").takeIf { it.isFile }?.readBytes() }
        assertNotNull("the dumped frames do not match the pinned build", p); p!!
        // what the bug looked like: no orange outside the S in the taken icon, and the icon is the slot's own shape
        assertEquals(15, p.bonus.w); assertEquals(15, p.bonus.h)
        for (i in p.bonus.px.indices) if (p.bonusFill.px[i] ushr 24 == 0) assertEquals("pixel $i outside the slot shape", 0, p.bonus.px[i] ushr 24)
        val w = 320; val h = 240; val cx = w / 2
        val img = IntArray(w * h) { i -> if ((i % w / 4 + i / w / 4) % 2 == 0) 0xFF000000.toInt() else 0xFF001C1C.toInt() } // a backdrop that shows what is see-through
        fun draw(f: Frame, x: Int, y: Int, tint: Int?) {
            for (j in 0 until f.h) for (i in 0 until f.w) { val c = f.px[j * f.w + i]; if (c ushr 24 != 0 && x + i in 0 until w && y + j in 0 until h) img[(y + j) * w + x + i] = tint ?: c }
        }
        var row = 0
        for (text in listOf("x1.5", "x1.0", "x12.7", "x3")) {
            val y = 12 + row++ * 34
            for (piece in ZrLayout.multiplierPlan(ZrLayout.multiplierTokens(text), cx, y, p.multX.w, p.multX.h, { p.digits[it].w }, p.digits[0].h, p.multDot.w)) when (piece.token) {
                'x' -> draw(p.multX, piece.x, piece.y, ZrColors.ORANGE)
                '.' -> draw(p.multDot, piece.x, piece.y, ZrColors.ORANGE)
                else -> draw(p.digits[piece.token - '0'], piece.x, piece.y, ZrColors.PEACH)
            }
        }
        for ((n, taken) in listOf(listOf(true, false, false), listOf(true, true, true), listOf(false, false, false)).withIndex()) taken.forEachIndexed { i, t ->
            val slot = ZrScreens.collectibleSlot(cx, i, taken.size, 152 + n * 28)
            for (layer in ZrLayout.collectibleLayers(t)) {
                val f = when (layer.piece) { ZrLayout.SlotPiece.TAKEN -> p.bonus; ZrLayout.SlotPiece.FILL -> p.bonusFill; ZrLayout.SlotPiece.OUTLINE -> p.bonusOutline }
                draw(f, slot[0] + (ZrScreens.SLOT - f.w) / 2, slot[1] + (ZrScreens.SLOT - f.h) / 2, layer.tint)
            }
        }
        File(out).writeBytes(png(w * 4, h * 4) { x, y -> img[y / 4 * w + x / 4] })
    }

    /** A plain RGB PNG (the Android unit-test classpath has no java.awt). */
    private fun png(w: Int, h: Int, rgb: (Int, Int) -> Int): ByteArray {
        val raw = ByteArrayOutputStream()
        DeflaterOutputStream(raw).use { z -> for (y in 0 until h) { z.write(0); for (x in 0 until w) { val c = rgb(x, y); z.write(c shr 16); z.write(c shr 8); z.write(c) } } }
        val out = ByteArrayOutputStream(); val d = DataOutputStream(out)
        fun chunk(type: String, data: ByteArray) {
            val body = type.toByteArray(Charsets.US_ASCII) + data
            d.writeInt(data.size); d.write(body); d.writeInt(CRC32().apply { update(body) }.value.toInt())
        }
        d.write(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A))
        chunk("IHDR", ByteArrayOutputStream().also { DataOutputStream(it).apply { writeInt(w); writeInt(h); write(byteArrayOf(8, 2, 0, 0, 0)) } }.toByteArray())
        chunk("IDAT", raw.toByteArray()); chunk("IEND", ByteArray(0))
        return out.toByteArray()
    }
}
