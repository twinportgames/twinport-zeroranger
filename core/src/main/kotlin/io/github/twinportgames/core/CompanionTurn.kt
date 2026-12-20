package io.github.twinportgames.core

import android.content.Context
import android.view.View
import android.view.ViewGroup

/**
 * The companion screen's content turned to match a game screen turned by `tate_angle` (0, 90, 180 or 270 counter-clockwise,
 * as GameMaker draws a positive angle). Pure math here, so it can be tested without Android: [RotatedFrame] feeds it the view's
 * size and Android's own view transform does the drawing and the touch hit-testing, which is the same matrix as [toPhysical]/[toLogical].
 *
 * Coordinates: x right, y down, origin top-left. "Logical" is the turned content's own upright space; "physical" is the display.
 */
object CompanionTurn {
    /** Counter-clockwise quarter turns (0..3) for a game angle; NaN and anything that is not a quarter turn give 0. */
    fun quarterTurns(angleDegrees: Double): Int {
        if (angleDegrees.isNaN()) return 0
        val a = ((Math.round(angleDegrees) % 360 + 360) % 360).toInt()
        return if (a % 90 == 0) a / 90 else 0
    }

    /** The Android view rotation (degrees, clockwise positive) that draws the content counter-clockwise by [turns]. */
    fun viewRotation(turns: Int): Float = -90f * (turns and 3)

    /** The size of the content's own canvas on a display of [w] x [h] physical pixels: swapped at 90 and 270. */
    fun logicalSize(turns: Int, w: Int, h: Int): Pair<Int, Int> = if (turns and 1 == 1) h to w else w to h

    /** Where a logical point lands on the physical display (content turned counter-clockwise by [turns] about the display's centre). */
    fun toPhysical(turns: Int, lx: Float, ly: Float, w: Int, h: Int): Pair<Float, Float> {
        val (cw, ch) = logicalSize(turns, w, h)
        val dx = lx - cw / 2f; val dy = ly - ch / 2f
        // A counter-clockwise turn on a y-down screen: (dx, dy) -> (dy, -dx) per quarter turn.
        val (rx, ry) = when (turns and 3) { 0 -> dx to dy; 1 -> dy to -dx; 2 -> -dx to -dy; else -> -dy to dx }
        return (w / 2f + rx) to (h / 2f + ry)
    }

    /** Where a touch at a physical point lands in the content's own upright space: the inverse of [toPhysical]. */
    fun toLogical(turns: Int, px: Float, py: Float, w: Int, h: Int): Pair<Float, Float> {
        val (cw, ch) = logicalSize(turns, w, h)
        val dx = px - w / 2f; val dy = py - h / 2f
        val (rx, ry) = when (turns and 3) { 0 -> dx to dy; 1 -> -dy to dx; 2 -> -dx to -dy; else -> dy to -dx }
        return (cw / 2f + rx) to (ch / 2f + ry)
    }
}

/** Holds one child laid out on its own upright canvas ([CompanionTurn.logicalSize]) and turned to the display. Touches reach the child through the view transform. */
class RotatedFrame(context: Context) : ViewGroup(context) {
    var turns = 0
        set(v) { val t = v and 3; if (field != t) { field = t; requestLayout() } }

    override fun onMeasure(wSpec: Int, hSpec: Int) {
        val w = MeasureSpec.getSize(wSpec); val h = MeasureSpec.getSize(hSpec)
        setMeasuredDimension(w, h)
        val (cw, ch) = CompanionTurn.logicalSize(turns, w, h)
        for (i in 0 until childCount) getChildAt(i).measure(MeasureSpec.makeMeasureSpec(cw, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(ch, MeasureSpec.EXACTLY))
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val w = r - l; val h = b - t
        val (cw, ch) = CompanionTurn.logicalSize(turns, w, h)
        for (i in 0 until childCount) getChildAt(i).apply<View> {
            layout((w - cw) / 2, (h - ch) / 2, (w - cw) / 2 + cw, (h - ch) / 2 + ch)
            pivotX = cw / 2f; pivotY = ch / 2f
            rotation = CompanionTurn.viewRotation(turns)
        }
    }
}
