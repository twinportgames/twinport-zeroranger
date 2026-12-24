package io.github.twinportgames.zeroranger

import io.github.twinportgames.zeroranger.engine.ArrayProbe
import io.github.twinportgames.zeroranger.engine.ListProbe
import io.github.twinportgames.zeroranger.engine.ObjectArrayProbe
import io.github.twinportgames.zeroranger.engine.ObjectVarProbe
import io.github.twinportgames.zeroranger.engine.RunnerSnapshot
import io.github.twinportgames.zeroranger.engine.StringProbe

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
    private const val BOSS_TIMER = 14
    private const val BGM_SHOW = 15
    private const val MUSIC_VOLUME = 16
    private const val MUSIC_PLAYING = 17
    private const val BGMS_PHASE = 18
    private const val HUD_PRESENT = 0
    private const val BOSS_PRESENT = 1
    private const val HUD_MULT_MODE = 0
    private const val HUD_JUICE_SHOW = 1
    private const val HUD_MULT_CHANGE = 2
    private const val BOSS_MODE = 3

    /** global.tate_angle is the game's own screen orientation (0, 90, 180 or 270). The rest feed the game's HUD (see [ZrHud]); global.difficulty is below 0 in White Vanilla, the only mode with a wave clock; global.timer is the boss time-out the other modes draw as TIME. */
    val GLOBALS = listOf("tate_angle", "multiplier_one", "timer_wave", "timer_wave_frames", "timer_wave_goal", "entry_one", "dreaming", "determination", "fb_fire", "gunb_one", "gunc_one", "gund_one", "difficulty", "juice_one", "timer", "bgmshow", "music_volume", "music_playing", "bgms_phase")
    /** The stage clock changes every frame; it is shown a few times a second, not every frame. */
    val SLOW_GLOBALS = setOf("timer_wave", "timer_wave_frames")
    val ARRAYS = listOf(ArrayProbe("player_lives", 0), ArrayProbe("player_ship", 0))
    /**
     * controller_hud.multiplier_mode: the HUD clock shows the time left, not the time taken, while it is 2 or -2, and the multiplier is not drawn while it is 0.
     * controller_hud.juice_show: the eased fill the multiplier draws while global.difficulty is above 0. controller_hud.multiplier_change: how far the HUD has slid
     * the multiplier off the screen (80 is gone: bosses). controller_boss.mode: the boss HUD draws no TIME while it is 1.
     */
    val OBJECT_VARS = listOf(
        ObjectVarProbe("controller_hud", "multiplier_mode"), ObjectVarProbe("controller_hud", "juice_show"),
        ObjectVarProbe("controller_hud", "multiplier_change"), ObjectVarProbe("controller_boss", "mode"),
        ObjectVarProbe("controller_boss", "hp_fill"), ObjectVarProbe("controller_boss", "boss_hp"), ObjectVarProbe("controller_boss", "boss_hp_b"),
    ) + ZrFlashes.MINI.map { ObjectVarProbe(it, "phase", visibleOnly = true) } + ZrFlashes.WARNINGS.map { ObjectVarProbe(it, "phase", visibleOnly = true) }
    // The flash objects are read only from an instance the game is drawing (patch 0027): a stage's warning object is in the room, invisible, from the stage's start.
    private const val BOSS_HP_FILL = 4
    private const val BOSS_HP = 5
    private const val BOSS_HP_B = 6
    private const val MINI_PHASE = 7
    private val WARNING_PHASE = MINI_PHASE + ZrFlashes.MINI.size

    /**
     * Strings (patch 0025): the title the game's BGM popup has typed (global.bgms_show, see [ZrSong]); each mini-boss ALERT's two subtitle lines; each boss
     * WARNING's title; the two lines typed after a mini-boss. See [ZrFlashes].
     */
    val STRINGS = listOf(StringProbe(null, "bgms_show")) +
        ZrFlashes.MINI.map { StringProbe(it, "warning_subtitle_upper", visibleOnly = true) } + ZrFlashes.MINI.map { StringProbe(it, "warning_subtitle", visibleOnly = true) } +
        ZrFlashes.WARNINGS.map { StringProbe(it, "boss_name", visibleOnly = true) } +
        listOf(StringProbe(ZrFlashes.AFTER, "texta_show"), StringProbe(ZrFlashes.AFTER, "textb_show"))
    private const val S_SONG = 0
    private const val S_MINI_UPPER = 1
    private val S_MINI_LOWER = S_MINI_UPPER + ZrFlashes.MINI.size
    private val S_WARNING_NAME = S_MINI_LOWER + ZrFlashes.MINI.size
    private val S_AFTER_A = S_WARNING_NAME + ZrFlashes.WARNINGS.size
    /** The HUD draws bombs only in dream stages, from controller_dream.bombs[0]. */
    val OBJECT_ARRAYS = listOf(ObjectArrayProbe("controller_dream", "bombs", 0))
    /** controller_hud is the object that draws the HUD; no instance means no stage, so the companion shows nothing. controller_boss draws the boss bar and its TIME. */
    val PRESENCE = listOf("controller_hud", "controller_boss", ZrPause.OBJECT, ZrFlashes.AFTER)
    private const val PAUSE_PRESENT = 2
    private const val AFTER_PRESENT = 3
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
            hudPresent = (s.presence.getOrNull(HUD_PRESENT) ?: 0) > 0,
            entryOne = g(ENTRY_ONE), dreaming = g(DREAMING), determination = g(DETERMINATION),
            lives = s.arrays.getOrNull(0) ?: Double.NaN, bombs = s.objectArrays.getOrNull(0) ?: Double.NaN,
            multiplier = g(MULTIPLIER), timerGoal = g(TIMER_GOAL), timerSeconds = g(TIMER_WAVE), timerFrames = g(TIMER_FRAMES),
            multiplierMode = s.objectVars.getOrNull(HUD_MULT_MODE) ?: Double.NaN, difficulty = g(DIFFICULTY),
            juiceOne = g(JUICE_ONE), juiceShow = s.objectVars.getOrNull(HUD_JUICE_SHOW) ?: Double.NaN,
            multiplierChange = s.objectVars.getOrNull(HUD_MULT_CHANGE) ?: Double.NaN,
            bossPresent = (s.presence.getOrNull(BOSS_PRESENT) ?: 0) > 0, bossMode = s.objectVars.getOrNull(BOSS_MODE) ?: Double.NaN, bossTimer = g(BOSS_TIMER),
        )
    }

    /** Feeds [song] with this snapshot's popup state and returns the title to show; null while the HUD is not up (title, menus, cutscenes) or the game names no track. */
    fun song(s: RunnerSnapshot, song: ZrSong): String? {
        fun g(i: Int) = s.globals.getOrNull(i) ?: Double.NaN
        val title = song.update(g(BGM_SHOW), g(MUSIC_VOLUME), g(MUSIC_PLAYING), g(BGMS_PHASE), s.strings.getOrNull(S_SONG))
        return if ((s.presence.getOrNull(HUD_PRESENT) ?: 0) > 0) title else null
    }

    /** The flash the game is drawing, see [ZrFlashes]; null without the HUD. */
    fun flash(s: RunnerSnapshot): ZrFlash? {
        if ((s.presence.getOrNull(HUD_PRESENT) ?: 0) <= 0) return null
        fun v(i: Int) = s.objectVars.getOrNull(i) ?: Double.NaN
        fun str(i: Int) = s.strings.getOrNull(i)
        return ZrFlashes.read(
            ZrFlashes.MINI.indices.map { v(MINI_PHASE + it) }, ZrFlashes.MINI.indices.map { str(S_MINI_UPPER + it) }, ZrFlashes.MINI.indices.map { str(S_MINI_LOWER + it) },
            ZrFlashes.WARNINGS.indices.map { v(WARNING_PHASE + it) }, ZrFlashes.WARNINGS.indices.map { str(S_WARNING_NAME + it) },
            (s.presence.getOrNull(AFTER_PRESENT) ?: 0) > 0, str(S_AFTER_A), str(S_AFTER_A + 1),
        )
    }

    /** The boss bar while a controller_boss exists and the HUD is up, see [ZrBossBar]. */
    fun bossBar(s: RunnerSnapshot): ZrBossBar.Bar? {
        if ((s.presence.getOrNull(HUD_PRESENT) ?: 0) <= 0) return null
        fun v(i: Int) = s.objectVars.getOrNull(i) ?: Double.NaN
        return ZrBossBar.read((s.presence.getOrNull(BOSS_PRESENT) ?: 0) > 0, v(BOSS_HP_FILL), v(BOSS_HP), v(BOSS_HP_B))
    }

    /** How many of the game's own pause menus exist (0 or 1), see [ZrPause]. */
    fun gamePause(s: RunnerSnapshot): Int = s.presence.getOrNull(PAUSE_PRESENT) ?: 0

    /**
     * The ship player one chose: global.player_ship[0] is 1 or more (the game's own HUD draws frame player_ship - 1 of spr_player_icons, draw_hud_part),
     * set on the start menu. Shown only while the HUD exists, i.e. once the game has shown the choice. Null otherwise. Returns the icon frame.
     */
    fun ship(s: RunnerSnapshot): Int? {
        if ((s.presence.getOrNull(HUD_PRESENT) ?: 0) <= 0) return null
        val v = s.arrays.getOrNull(1) ?: return null
        return if (!v.isNaN() && v >= 1 && v <= 7) v.toInt() - 1 else null
    }

    /** Which of the stage's collectibles are taken, or null when the HUD is not up or the game has no list yet. See [ZrCollectibles]. */
    fun collectibles(s: RunnerSnapshot): List<Boolean>? {
        if ((s.presence.getOrNull(HUD_PRESENT) ?: 0) <= 0) return null
        return ZrCollectibles.read(s.lists.getOrNull(0) ?: Double.NaN, s.lists.drop(1))
    }

    /** The weapon ids (0..5) player one owns, in the order the game numbers them; empty when the game's own rules hide them. */
    fun weapons(s: RunnerSnapshot): List<Int> {
        fun g(i: Int) = s.globals.getOrNull(i) ?: Double.NaN
        return ZrWeapons.owned(
            hudPresent = (s.presence.getOrNull(HUD_PRESENT) ?: 0) > 0, entryOne = g(ENTRY_ONE), dreaming = g(DREAMING),
            gunB = g(GUN_B), gunC = g(GUN_C), gunD = g(GUN_D),
        )
    }
}
