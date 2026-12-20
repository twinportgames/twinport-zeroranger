package io.github.twinportgames.zeroranger

import android.content.Context
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import io.github.twinportgames.core.CompanionTurn
import io.github.twinportgames.core.DitherBar
import io.github.twinportgames.core.PixelButton
import io.github.twinportgames.core.PixelLabel
import io.github.twinportgames.core.PixelStyle
import io.github.twinportgames.core.RotatedFrame
import io.github.twinportgames.zeroranger.engine.RunnerSnapshot

/** What the companion screen may ask of the game activity. */
interface CompanionHost {
    /** True on the roomy companion screen, false in the narrow single-screen drawer. */
    val wide: Boolean
    fun pressPause()
    fun fpsEnabled(): Boolean
    fun setFpsEnabled(enabled: Boolean)
    /** The pickup icon of a weapon, read from the user's own game data at run time; null until it has loaded. */
    fun weaponIcon(weapon: Int): android.graphics.Bitmap?
}

/** The look of the companion: ZeroRanger's dark field with its fire-orange accent (ADR 0012). Colours are our own. */
object ZrStyle {
    fun create(density: Float) = PixelStyle(0xFF0A0A12.toInt(), 0xFFF2F2F2.toInt(), Math.round(density * 1.5f).coerceAtLeast(2), 0xFFFF5A1F.toInt())
}

/**
 * The companion screen (touch-only, ADR 0015): the game's HUD values and owned weapons, a touch PAUSE button and an FPS toggle.
 * On the companion display its content is turned to match the game's own screen rotation (`tate_angle`, see [setAngle]); in the
 * narrow single-screen drawer it stays upright.
 */
class ZrCompanion(context: Context, private val host: CompanionHost) {
    private val density = context.resources.displayMetrics.density
    private var style = ZrStyle.create(density)
    private val skins = mutableListOf<(PixelStyle) -> Unit>()
    private val root = RotatedFrame(context)
    private val content = FrameLayout(context)

    private val heading = PixelLabel(context, { "ZERORANGER" }, 3)
    private val pauseButton = PixelButton(context, { "PAUSE" }) { host.pressPause() }.also { it.textScale = 3 }
    private val fpsButton = PixelButton(context, { if (host.fpsEnabled()) "FPS: ON" else "FPS: OFF" }) { host.setFpsEnabled(!host.fpsEnabled()); refreshText() }.also { it.textScale = 2 }
    private val fpsLabel = PixelLabel(context, { if (host.fpsEnabled()) "$fps FPS" else "" }, 1)
    private var fps = 0
    private val buttons = LinearLayout(context)
    private val pad = (14 * density).toInt()
    private var turns = 0

    // The game's own HUD values, copied (see ZrHud). Hidden whenever the game's HUD is not on screen.
    private val hudLabels = List(4) { i -> PixelLabel(context, { hudLines.getOrNull(i) ?: "" }, 3) }
    private var hudLines: List<String> = emptyList()
    private val icons = IconStrip(context)
    private val hudBox = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

    val view: View get() = if (host.wide) root else content

    init {
        val bar = DitherBar(context); val bar2 = DitherBar(context)
        val col = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
            addView(heading, LinearLayout.LayoutParams(-2, -2).apply { bottomMargin = pad / 2 })
            addView(bar, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = pad })
            hudBox.addView(icons, LinearLayout.LayoutParams(-2, -2).apply { bottomMargin = pad / 2 })
            hudLabels.forEach { hudBox.addView(it, LinearLayout.LayoutParams(-2, -2).apply { bottomMargin = pad / 2 }) }
            addView(hudBox, LinearLayout.LayoutParams(-1, 0, 1f))
            addView(fpsLabel, LinearLayout.LayoutParams(-2, -2).apply { gravity = Gravity.END })
            addView(bar2, LinearLayout.LayoutParams(-1, -2).apply { topMargin = pad / 2; bottomMargin = pad / 2 })
            addView(buttons, LinearLayout.LayoutParams(-1, -2))
        }
        content.addView(col, FrameLayout.LayoutParams(-1, -1))
        content.setBackgroundColor(style.bg)
        root.setBackgroundColor(style.bg)
        if (host.wide) root.addView(content)
        layoutButtons()
        skins += listOf<(PixelStyle) -> Unit>(heading::applyStyle, fpsLabel::applyStyle, pauseButton::applyStyle, fpsButton::applyStyle, bar::applyStyle, bar2::applyStyle)
        skins += hudLabels.map { l -> { st: PixelStyle -> l.applyStyle(st) } }
        skins.forEach { it(style) }
        refreshText()
    }

    /** PAUSE and FPS side by side on a landscape canvas (0, 180), stacked on a portrait one (90, 270). */
    private fun layoutButtons() {
        val portrait = turns and 1 == 1
        buttons.removeAllViews()
        buttons.orientation = if (portrait) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
        fun cell(weight: Float) = if (portrait) LinearLayout.LayoutParams(-1, (if (weight > 1f) 84 else 56).times(density).toInt()).apply { setMargins(0, pad / 2, 0, pad / 2) }
            else LinearLayout.LayoutParams(0, (56 * density).toInt(), weight).apply { setMargins(pad / 2, 0, pad / 2, 0) }
        buttons.addView(pauseButton, cell(1.4f)); buttons.addView(fpsButton, cell(1f))
    }

    /** Turns the content to the game's screen angle (degrees, counter-clockwise). Only the companion display turns; the drawer stays upright. */
    fun setAngle(angleDegrees: Double) {
        if (!host.wide) return
        val t = CompanionTurn.quarterTurns(angleDegrees)
        if (t == turns) return
        turns = t; root.turns = t; layoutButtons()
    }

    /** Called about every 400 ms with the latest values the render thread published. */
    fun onSnapshot(s: RunnerSnapshot) {
        fps = s.fps
        // The accent follows the game's own fire colour (global.fb_fire) once the game has set it.
        ZrProbes.fireColor(s.globals)?.let { c ->
            if (c != style.accent) { style = PixelStyle(style.bg, style.fg, style.unit, c); skins.forEach { it(style) } }
        }
        hudLines = ZrProbes.hud(s)?.let { v ->
            listOfNotNull(v.lives?.let { "LIVES $it" }, v.bombs?.let { "BOMBS $it" }, v.multiplier?.let { "MULTIPLIER $it" }, v.clock?.let { "TIME $it" })
        } ?: emptyList()
        hudLabels.forEach { it.update() }
        icons.setIcons(ZrProbes.weapons(s).mapNotNull { host.weaponIcon(it) }, style.unit * 4)
        refreshText()
    }

    fun refreshText() { fpsLabel.update(); fpsButton.update() }

    fun setTouchButtonsVisible(visible: Boolean) { pauseButton.visibility = if (visible) View.VISIBLE else View.INVISIBLE }
}

/** A row of the owned weapons' icons, scaled by a whole number with nearest-neighbour so the pixels stay crisp. Empty when none. */
class IconStrip(context: Context) : View(context) {
    private var bitmaps: List<android.graphics.Bitmap> = emptyList()
    private var scale = 1
    private val paint = android.graphics.Paint().apply { isFilterBitmap = false; isAntiAlias = false }
    private val gap get() = scale * 2

    fun setIcons(list: List<android.graphics.Bitmap>, unit: Int) {
        if (list == bitmaps && unit == scale) return
        bitmaps = list; scale = unit.coerceAtLeast(1)
        requestLayout(); invalidate()
    }

    override fun onMeasure(w: Int, h: Int) {
        val width = bitmaps.sumOf { it.width * scale } + gap * (bitmaps.size - 1).coerceAtLeast(0)
        val height = bitmaps.maxOfOrNull { it.height * scale } ?: 0
        setMeasuredDimension(width, height)
    }

    override fun onDraw(c: android.graphics.Canvas) {
        var x = 0
        for (b in bitmaps) {
            c.drawBitmap(b, null, android.graphics.Rect(x, 0, x + b.width * scale, b.height * scale), paint)
            x += b.width * scale + gap
        }
    }
}
