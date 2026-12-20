package io.github.twinportgames.zeroranger

import android.content.Context
import android.view.View
import io.github.twinportgames.core.CompanionTurn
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
}

/** The look of Twinport's own widgets that sit on the game's screen (the drawer tab): ZeroRanger's dark field with its fire-orange accent (ADR 0012). Colours are our own. */
object ZrStyle {
    fun create(density: Float) = PixelStyle(0xFF0A0A12.toInt(), 0xFFF2F2F2.toInt(), Math.round(density * 1.5f).coerceAtLeast(2), 0xFFFF5A1F.toInt())
}

/** The companion's picture: one native canvas drawn by [ZrScreens.companion] from the game's own art, with PAUSE and FPS as touch targets. */
class ZrCompanionView(context: Context, private val host: CompanionHost) : NativeView(context) {
    var model = HudModel()
    var fps = 0
    var showPause = true

    override fun paint(p: Pen, w: Int, h: Int) {
        val fpsText = if (host.fpsEnabled()) "$fps FPS" else "FPS OFF"
        ZrScreens.companion(p, ZrArtStore.art, w, h, model, fpsText, showPause)
    }

    override fun onHit(id: Int) {
        when (id) {
            ZrLayout.ID_PAUSE -> host.pressPause()
            ZrLayout.ID_FPS -> { host.setFpsEnabled(!host.fpsEnabled()); invalidate() }
        }
    }
}

/**
 * The companion screen (touch-only, ADR 0015): the game's HUD values, the chosen ship and owned weapons, a touch PAUSE button and an
 * FPS toggle, in the game's own native style. On the companion display its content is turned to match the game's own screen rotation
 * (`tate_angle`, see [setAngle]); in the narrow single-screen drawer it stays upright.
 */
class ZrCompanion(context: Context, private val host: CompanionHost) {
    private val screen = ZrCompanionView(context, host)
    private val root = RotatedFrame(context)
    private var turns = 0

    val view: View get() = if (host.wide) root else screen

    init { if (host.wide) root.addView(screen) }

    /** Turns the content to the game's screen angle (degrees, counter-clockwise). Only the companion display turns; the drawer stays upright. */
    fun setAngle(angleDegrees: Double) {
        if (!host.wide) return
        val t = CompanionTurn.quarterTurns(angleDegrees)
        if (t == turns) return
        turns = t; root.turns = t
        screen.invalidate()
    }

    /** Called about every 400 ms with the latest values the render thread published. */
    fun onSnapshot(s: RunnerSnapshot) {
        screen.fps = s.fps
        val v = ZrProbes.hud(s)
        screen.model = HudModel(
            hudUp = v != null, lives = v?.lives, bombs = v?.bombs, multiplier = v?.multiplier, clock = v?.clock,
            ship = ZrProbes.ship(s), weapons = ZrProbes.weapons(s),
        )
        screen.invalidate()
    }

    /** The art finished loading. */
    fun refreshArt() = screen.postInvalidate()

    fun refreshText() = screen.postInvalidate()

    fun setTouchButtonsVisible(visible: Boolean) { screen.showPause = visible; screen.postInvalidate() }
}
