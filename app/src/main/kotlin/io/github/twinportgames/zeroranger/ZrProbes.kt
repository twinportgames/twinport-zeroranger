package io.github.twinportgames.zeroranger

import io.github.twinportgames.zeroranger.engine.ArrayProbe
import io.github.twinportgames.zeroranger.engine.ObjectVarProbe
import io.github.twinportgames.zeroranger.engine.RunnerSnapshot

/**
 * The game state the app reads from the running game each few frames (see RunnerHost). Values are looked up by position in the
 * lists below, through the host queries of Butterscotch patches 0007 and 0011. Nothing here changes the game.
 */
object ZrProbes {
    private const val TATE_ANGLE = 0
    private const val MULTIPLIER = 1
    private const val TIMER_WAVE = 2
    private const val TIMER_FRAMES = 3
    private const val TIMER_GOAL = 4
    private const val ENTRY_ONE = 5
    private const val DREAMING = 6
    private const val DETERMINATION = 7
    private const val FB_FIRE = 8

    /** global.tate_angle is the game's own screen orientation (0, 90, 180 or 270). The rest feed the game's HUD (see [ZrHud]). */
    val GLOBALS = listOf("tate_angle", "multiplier_one", "timer_wave", "timer_wave_frames", "timer_wave_goal", "entry_one", "dreaming", "determination", "fb_fire")
    val ARRAYS = listOf(ArrayProbe("player_lives", 0))
    /** None needed now: the HUD's bombs live in an array of controller_dream (dream stages only), which no host query reads. */
    val OBJECT_VARS = emptyList<ObjectVarProbe>()
    /** controller_hud is the object that draws the HUD; no instance means no stage, so the companion shows nothing. */
    val PRESENCE = listOf("controller_hud")

    fun tateAngle(globals: DoubleArray): Double = globals.getOrNull(TATE_ANGLE) ?: Double.NaN

    /** The game's own accent colour (global.fb_fire, a GameMaker BGR integer) as ARGB, or null while it is not set. */
    fun fireColor(globals: DoubleArray): Int? {
        val v = globals.getOrNull(FB_FIRE) ?: return null
        if (v.isNaN() || v < 0 || v > 0xFFFFFF) return null
        val bgr = v.toInt()
        return (0xFF shl 24) or ((bgr and 0xFF) shl 16) or (bgr and 0xFF00) or ((bgr shr 16) and 0xFF)
    }

    fun hud(s: RunnerSnapshot): ZrHud.Values? {
        fun g(i: Int) = s.globals.getOrNull(i) ?: Double.NaN
        return ZrHud.read(
            hudPresent = (s.presence.getOrNull(0) ?: 0) > 0,
            entryOne = g(ENTRY_ONE), dreaming = g(DREAMING), determination = g(DETERMINATION),
            lives = s.arrays.getOrNull(0) ?: Double.NaN,
            multiplier = g(MULTIPLIER), timerGoal = g(TIMER_GOAL), timerSeconds = g(TIMER_WAVE), timerFrames = g(TIMER_FRAMES),
        )
    }
}
