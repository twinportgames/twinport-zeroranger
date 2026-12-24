package io.github.twinportgames.zeroranger

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.Rect
import android.view.MotionEvent
import android.view.View

/** ZeroRanger's palette as the mockups use it (ADR 0012 native style). */
object ZrColors {
    const val K = 0xFF000000.toInt(); const val ORANGE = 0xFFFF8000.toInt(); const val PEACH = 0xFFFFC073.toInt()
    const val TEAL = 0xFF009479.toInt(); const val DTEAL = 0xFF004F4D.toInt(); const val WHITE = 0xFFFFFFFF.toInt()
    /** A colour at half brightness, alpha kept: how the companion dims its HUD while the game is paused. */
    fun dim(color: Int): Int = (color and 0xFF000000.toInt()) or ((color ushr 1) and 0x7F7F7F)
    /** The menu emblem's backdrop tint. */
    const val EMBLEM = 0xFF003232.toInt()
}

/** The geometry of one native canvas shown at a whole-number scale: no smoothing, black bars around it. Pure, so it can be tested. */
object NativeFit {
    const val PW = 240; const val PH = 320; const val LW = 320; const val LH = 240

    /** The canvas that suits a view of [w] x [h]: portrait 240x320 when taller than wide, else landscape 320x240. [portrait] forces one. */
    fun canvas(w: Int, h: Int, portrait: Boolean? = null): Pair<Int, Int> = if (portrait ?: (h > w)) PW to PH else LW to LH

    fun scale(w: Int, h: Int, cw: Int, ch: Int): Int = minOf(w / cw, h / ch).coerceAtLeast(1)

    /** Where the canvas sits in the view: left and top offsets (can be negative when the view is smaller than the canvas). */
    fun origin(w: Int, h: Int, cw: Int, ch: Int, s: Int): Pair<Int, Int> = (w - cw * s) / 2 to (h - ch * s) / 2

    /** A touch in view pixels to canvas pixels (floor, so the pixel under the finger). */
    fun toCanvas(x: Float, y: Float, w: Int, h: Int, cw: Int, ch: Int): Pair<Int, Int> {
        val s = scale(w, h, cw, ch); val (ox, oy) = origin(w, h, cw, ch, s)
        return Math.floorDiv((x - ox).toInt(), s) to Math.floorDiv((y - oy).toInt(), s)
    }
}

/** A touch target on the native canvas, inclusive edges, with the id the screen gave it. */
class Hit(val x0: Int, val y0: Int, val x1: Int, val y1: Int, val id: Int) {
    fun contains(x: Int, y: Int) = x in x0..x1 && y in y0..y1
}

/** Draws into the native bitmap: flat rectangles, bitmaps (optionally in one colour), the game's sprite fonts and Twinport's own font. Edges are inclusive like the mockup tool. */
open class Pen(private val canvas: Canvas, private val hits: MutableList<Hit>) {
    private val fill = Paint().apply { isAntiAlias = false; style = Paint.Style.FILL }
    private val bmp = Paint().apply { isAntiAlias = false; isFilterBitmap = false }
    private val tints = HashMap<Int, PorterDuffColorFilter>()
    private val halve = PorterDuffColorFilter(0xFF808080.toInt(), PorterDuff.Mode.MULTIPLY)
    /** While true every rectangle and bitmap is drawn at half brightness ([ZrColors.dim]): the paused companion. */
    var dim = false

    open fun rect(x0: Int, y0: Int, x1: Int, y1: Int, color: Int) { fill.color = if (dim) ZrColors.dim(color) else color; canvas.drawRect(x0.toFloat(), y0.toFloat(), (x1 + 1).toFloat(), (y1 + 1).toFloat(), fill) }
    fun hline(x0: Int, x1: Int, y: Int, color: Int) = rect(x0, y, x1, y, color)
    fun dot(x: Int, y: Int, color: Int) = rect(x, y, x, y, color)
    fun clear() = canvas.drawColor(ZrColors.K)

    open fun bitmap(b: Bitmap, x: Int, y: Int, tint: Int? = null) {
        val shade = if (dim && tint != null) ZrColors.dim(tint) else tint
        bmp.colorFilter = shade?.let { t -> tints.getOrPut(t) { PorterDuffColorFilter(t, PorterDuff.Mode.SRC_IN) } } ?: if (dim) halve else null
        canvas.drawBitmap(b, x.toFloat(), y.toFloat(), bmp)
    }

    /** Only the bottom [rows] rows of [b] at [x], [y], in one colour (the game's draw_sprite_part_ext of a digit's lower part). */
    fun bitmapRows(b: Bitmap, x: Int, y: Int, rows: Int, tint: Int) {
        canvas.save()
        canvas.clipRect(x.toFloat(), (y + b.height - rows).toFloat(), (x + b.width).toFloat(), (y + b.height).toFloat())
        bitmap(b, x, y, tint)
        canvas.restore()
    }

    /** [b] (flipped left to right when [mirror]) rolled by [radians] (clockwise positive) about its centre, its unrotated top-left at [x], [y]. */
    fun bitmapRolled(b: Bitmap, x: Int, y: Int, radians: Float, mirror: Boolean = false) {
        canvas.save()
        canvas.rotate(Math.toDegrees(radians.toDouble()).toFloat(), x + b.width / 2f, y + b.height / 2f)
        if (mirror) canvas.scale(-1f, 1f, x + b.width / 2f, y + b.height / 2f)
        bitmap(b, x, y)
        canvas.restore()
    }

    fun text(f: SpriteFace, x: Int, y: Int, s: String, color: Int): Int {
        var cx = x
        for (c in s) {
            val g = if (c != ' ') f.glyphs[c] else null
            if (g == null) { cx += f.space; continue }
            bitmap(g, cx, y, color); cx += g.width + 1
        }
        return cx
    }
    fun center(f: SpriteFace, cx: Int, y: Int, s: String, color: Int) = text(f, cx - f.width(s) / 2, y, s, color)
    fun right(f: SpriteFace, rx: Int, y: Int, s: String, color: Int) = text(f, rx - f.width(s), y, s, color)

    /** Twinport's own font. [slant] shears it, [bold] doubles the columns. */
    fun own(x: Int, y: Int, s: String, color: Int, slant: Boolean = false, bold: Boolean = false) {
        fill.color = color
        ZrOwnFont.pixels(s.uppercase(), x, y, slant, bold) { px, py -> canvas.drawRect(px.toFloat(), py.toFloat(), px + 1f, py + 1f, fill) }
    }
    fun ownCenter(cx: Int, y: Int, s: String, color: Int, slant: Boolean = false, bold: Boolean = false) = own(cx - ZrOwnFont.measure(s, bold) / 2, y, s, color, slant, bold)

    fun hit(x0: Int, y0: Int, x1: Int, y1: Int, id: Int) { hits += Hit(x0, y0, x1, y1, id) }
}

/**
 * A view that draws one native-resolution canvas (240x320 or 320x240, see [NativeFit]) and shows it at the largest whole-number
 * scale that fits, with nearest-neighbour pixels. Subclasses paint in canvas pixels and register touch targets with [Pen.hit]; touches
 * arrive already turned by the parent (RotatedFrame), so hit testing is in the view's own upright space.
 */
abstract class NativeView(context: Context, private val forcePortrait: Boolean? = null) : View(context) {
    private var bitmap: Bitmap? = null
    private val hits = ArrayList<Hit>()
    private val dst = Rect()
    private val blit = Paint().apply { isAntiAlias = false; isFilterBitmap = false }
    private var pressed: Hit? = null
    protected var cw = NativeFit.LW; protected set
    protected var ch = NativeFit.LH; protected set

    protected abstract fun paint(p: Pen, w: Int, h: Int)
    protected open fun onHit(id: Int) {}

    /** Sees every touch in canvas pixels first (the licence page's drag); returning true consumes it. */
    protected open fun onCanvasTouch(action: Int, x: Int, y: Int): Boolean = false

    override fun onDraw(c: Canvas) {
        val (nw, nh) = NativeFit.canvas(width, height, forcePortrait)
        cw = nw; ch = nh
        var b = bitmap
        if (b == null || b.width != nw || b.height != nh) { b = Bitmap.createBitmap(nw, nh, Bitmap.Config.ARGB_8888); bitmap = b }
        hits.clear()
        val pen = Pen(Canvas(b), hits)
        pen.clear()
        paint(pen, nw, nh)
        val s = NativeFit.scale(width, height, nw, nh); val (ox, oy) = NativeFit.origin(width, height, nw, nh, s)
        c.drawColor(Color.BLACK)
        dst.set(ox, oy, ox + nw * s, oy + nh * s)
        c.drawBitmap(b, null, dst, blit)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val (x, y) = NativeFit.toCanvas(e.x, e.y, width, height, cw, ch)
        if (onCanvasTouch(e.actionMasked, x, y)) return true
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { pressed = hits.lastOrNull { it.contains(x, y) }; return pressed != null }
            MotionEvent.ACTION_UP -> {
                val p = pressed; pressed = null
                if (p != null && p.contains(x, y)) { onHit(p.id); performClick() }
                return p != null
            }
            MotionEvent.ACTION_CANCEL -> pressed = null
        }
        return pressed != null
    }

    override fun performClick(): Boolean { super.performClick(); return true }
}
