package io.github.twinportgames.core

import org.junit.Assert.assertEquals
import org.junit.Test

class CompanionTurnTest {
    private fun near(a: Pair<Float, Float>, x: Float, y: Float) { assertEquals(x, a.first, 0.001f); assertEquals(y, a.second, 0.001f) }

    @Test fun anglesBecomeQuarterTurns() {
        assertEquals(0, CompanionTurn.quarterTurns(0.0))
        assertEquals(1, CompanionTurn.quarterTurns(90.0))
        assertEquals(2, CompanionTurn.quarterTurns(180.0))
        assertEquals(3, CompanionTurn.quarterTurns(270.0))
        assertEquals(3, CompanionTurn.quarterTurns(-90.0))
        assertEquals(1, CompanionTurn.quarterTurns(450.0))
        assertEquals(0, CompanionTurn.quarterTurns(Double.NaN))
        assertEquals(0, CompanionTurn.quarterTurns(45.0))
    }

    @Test fun viewRotationIsCounterClockwise() {
        assertEquals(0f, CompanionTurn.viewRotation(0), 0f)
        assertEquals(-90f, CompanionTurn.viewRotation(1), 0f)
        assertEquals(-180f, CompanionTurn.viewRotation(2), 0f)
        assertEquals(-270f, CompanionTurn.viewRotation(3), 0f)
    }

    @Test fun portraitCanvasOnTheDuoCompanionAtQuarterTurns() {
        assertEquals(1280 to 960, CompanionTurn.logicalSize(0, 1280, 960))
        assertEquals(960 to 1280, CompanionTurn.logicalSize(1, 1280, 960))
        assertEquals(1280 to 960, CompanionTurn.logicalSize(2, 1280, 960))
        assertEquals(960 to 1280, CompanionTurn.logicalSize(3, 1280, 960))
    }

    // Content turned 90 degrees counter-clockwise: its top-left corner ends up at the display's bottom-left.
    @Test fun cornersLandWhereATurnPutsThem() {
        val w = 1280; val h = 960
        near(CompanionTurn.toPhysical(1, 0f, 0f, w, h), 0f, 960f)       // logical top-left -> bottom-left
        near(CompanionTurn.toPhysical(1, 960f, 0f, w, h), 0f, 0f)       // logical top-right -> top-left
        near(CompanionTurn.toPhysical(1, 960f, 1280f, w, h), 1280f, 0f) // logical bottom-right -> top-right
        near(CompanionTurn.toPhysical(2, 0f, 0f, w, h), 1280f, 960f)    // upside down: top-left -> bottom-right
        near(CompanionTurn.toPhysical(3, 0f, 0f, w, h), 1280f, 0f)      // 270: top-left -> top-right
        near(CompanionTurn.toPhysical(0, 10f, 20f, w, h), 10f, 20f)
    }

    // A touch is mapped back to the same logical point the content was drawn at, for every turn and a spread of points.
    @Test fun touchMappingInvertsTheDrawing() {
        val w = 1280; val h = 960
        for (t in 0..3) {
            val (cw, ch) = CompanionTurn.logicalSize(t, w, h)
            for (fx in listOf(0f, 0.25f, 0.5f, 0.9f, 1f)) for (fy in listOf(0f, 0.3f, 0.5f, 1f)) {
                val lx = cw * fx; val ly = ch * fy
                val (px, py) = CompanionTurn.toPhysical(t, lx, ly, w, h)
                near(CompanionTurn.toLogical(t, px, py, w, h), lx, ly)
            }
        }
    }

    // The tap on the physical bottom-left corner of a 90 turn hits the logical top-left (where a title would sit).
    @Test fun aTapOnAPhysicalCornerHitsTheRightLogicalCorner() {
        near(CompanionTurn.toLogical(1, 0f, 960f, 1280, 960), 0f, 0f)
        near(CompanionTurn.toLogical(2, 1280f, 960f, 1280, 960), 0f, 0f)
        near(CompanionTurn.toLogical(3, 1280f, 0f, 1280, 960), 0f, 0f)
        // physical centre is always the logical centre
        for (t in 0..3) { val (cw, ch) = CompanionTurn.logicalSize(t, 1280, 960); near(CompanionTurn.toLogical(t, 640f, 480f, 1280, 960), cw / 2f, ch / 2f) }
    }
}
