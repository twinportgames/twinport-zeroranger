package io.github.twinportgames.zeroranger

import io.github.twinportgames.zeroranger.engine.ArrayProbe
import io.github.twinportgames.zeroranger.engine.ListProbe
import io.github.twinportgames.zeroranger.engine.ObjectArrayProbe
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
    private const val GUN_B = 9
    private const val GUN_C = 10
    private const val GUN_D = 11
    private const val DIFFICULTY = 12
    private const val JUICE_ONE = 13

    /** global.tate_angle is the game's own screen orientation (0, 90, 180 or 270). The rest feed the game's HUD (see [ZrHud]); global.difficulty is below 0 in White Vanilla, the only mode with a wave clock. */
    val GLOBALS = listOf("tate_angle", "multiplier_one", "timer_wave", "timer_wave_frames", "timer_wave_goal", "entry_one", "dreaming", "determination", "fb_fire", "gunb_one", "gunc_one", "gund_one", "difficulty", "juice_one")
    /** The stage clock changes every frame; it is shown a few times a second, not every frame. */
    val SLOW_GLOBALS = setOf("timer_wave", "timer_wave_frames")
    val ARRAYS = listOf(ArrayProbe("player_lives", 0), ArrayProbe("player_ship", 0))
    /** controller_hud.multiplier_mode: the HUD clock shows the time left, not the time taken, while it is 2 or -2. controller_hud.juice_show: the eased fill the multiplier draws while global.difficulty is above 0. */
    val OBJECT_VARS = listOf(ObjectVarProbe("controller_hud", "multiplier_mode"), ObjectVarProbe("controller_hud", "juice_show"))
    /** The HUD draws bombs only in dream stages, from controller_dream.bombs[0]. */
    val OBJECT_ARRAYS = listOf(ObjectArrayProbe("controller_dream", "bombs", 0))
    /** controller_hud is the object that draws the HUD; no instance means no stage, so the companion shows nothing. */
    val PRESENCE = listOf("controller_hud")
    /** global.bonuses is a ds_list of the stage's collectibles (0 not taken, 1 taken): its size, then entries 0 to 2 (host query, patch 0019). */
    val LISTS = listOf(ListProbe("bonuses", -1), ListProbe("bonuses", 0), ListProbe("bonuses", 1), ListProbe("bonuses", 2))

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
            lives = s.arrays.getOrNull(0) ?: Double.NaN, bombs = s.objectArrays.getOrNull(0) ?: Double.NaN,
            multiplier = g(MULTIPLIER), timerGoal = g(TIMER_GOAL), timerSeconds = g(TIMER_WAVE), timerFrames = g(TIMER_FRAMES),
            multiplierMode = s.objectVars.getOrNull(0) ?: Double.NaN, difficulty = g(DIFFICULTY),
            juiceOne = g(JUICE_ONE), juiceShow = s.objectVars.getOrNull(1) ?: Double.NaN,
        )
    }

    /**
     * The ship player one chose: global.player_ship[0] is 1 or more (the game's own HUD draws frame player_ship - 1 of spr_player_icons, draw_hud_part),
     * set on the start menu. Shown only while the HUD exists, i.e. once the game has shown the choice. Null otherwise. Returns the icon frame.
     */
    fun ship(s: RunnerSnapshot): Int? {
        if ((s.presence.getOrNull(0) ?: 0) <= 0) return null
        val v = s.arrays.getOrNull(1) ?: return null
        return if (!v.isNaN() && v >= 1 && v <= 7) v.toInt() - 1 else null
    }

    /** Which of the stage's collectibles are taken, or null when the HUD is not up or the game has no list yet. See [ZrCollectibles]. */
    fun collectibles(s: RunnerSnapshot): List<Boolean>? {
        if ((s.presence.getOrNull(0) ?: 0) <= 0) return null
        return ZrCollectibles.read(s.lists.getOrNull(0) ?: Double.NaN, s.lists.drop(1))
    }

    /** The weapon ids (0..5) player one owns, in the order the game numbers them; empty when the game's own rules hide them. */
    fun weapons(s: RunnerSnapshot): List<Int> {
        fun g(i: Int) = s.globals.getOrNull(i) ?: Double.NaN
        return ZrWeapons.owned(
            hudPresent = (s.presence.getOrNull(0) ?: 0) > 0, entryOne = g(ENTRY_ONE), dreaming = g(DREAMING),
            gunB = g(GUN_B), gunC = g(GUN_C), gunD = g(GUN_D),
        )
    }
}
