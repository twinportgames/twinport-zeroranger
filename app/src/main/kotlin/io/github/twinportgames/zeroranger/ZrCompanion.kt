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
    fun fpsEnabled(): Boolean
    fun setFpsEnabled(enabled: Boolean)
}

/** The look of Twinport's own widgets that sit on the game's screen (the drawer tab): ZeroRanger's dark field with its fire-orange accent (ADR 0012). Colours are our own. */
object ZrStyle {
    fun create(density: Float) = PixelStyle(0xFF0A0A12.toInt(), 0xFFF2F2F2.toInt(), Math.round(density * 1.5f).coerceAtLeast(2), 0xFFFF5A1F.toInt())
}

/** The companion's picture: one native canvas drawn by [ZrScreens.companion] from the game's own art. No touch targets at any time, paused or not: pausing stays with the game's own controls. */
class ZrCompanionView(context: Context, private val host: CompanionHost) : NativeView(context) {
    var model = HudModel()
    var fps = 0

    override fun paint(p: Pen, w: Int, h: Int) {
        // a scrolling flash animates on its own clock (the game's values only say that it is up), so the view redraws itself while one shows
        val moving = !model.paused && model.flash.let { it is ZrFlash.Alert || it is ZrFlash.Columns || it is ZrFlash.Warning }
        ZrScreens.companion(p, ZrArtStore.art, w, h, model, if (host.fpsEnabled()) "$fps FPS" else null, (android.os.SystemClock.uptimeMillis() / 16).toInt())
        if (moving) postInvalidateOnAnimation()
    }
}

/**
 * The companion screen (ADR 0015): the game's HUD values, the chosen ship and owned weapons, the stage's collectibles and, when it is
 * on in the launcher settings, the FPS counter, in the game's own native style. On the companion display its content is turned to match the game's own screen rotation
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

    private val song = ZrSong()
    private var menuOpen = false
    private var last: RunnerSnapshot? = null

    /** Twinport's Back menu opened or closed: the game is parked while it is open, so no snapshot follows and the paused state is set from here. */
    fun setMenuOpen(open: Boolean) {
        if (menuOpen == open) return
        menuOpen = open
        last?.let { onSnapshot(it) }
    }

    /** Called about every 400 ms with the latest values the render thread published. */
    fun onSnapshot(s: RunnerSnapshot) {
        last = s
        screen.fps = s.fps
        val v = ZrProbes.hud(s)
        screen.model = HudModel(
            hudUp = v != null, lives = v?.lives, bombs = v?.bombs, multiplier = v?.multiplier, clock = v?.clock, gauge = v?.gauge,
            ship = ZrProbes.ship(s), weapons = ZrProbes.weapons(s), collectibles = ZrProbes.collectibles(s),
            song = ZrProbes.song(s, song), flash = ZrProbes.flash(s), bossBar = ZrProbes.bossBar(s),
            paused = ZrPause.paused(ZrProbes.gamePause(s), menuOpen),
        )
        screen.invalidate()
    }

    /** The art finished loading. */
    fun refreshArt() = screen.postInvalidate()

    fun refreshText() = screen.postInvalidate()
}
