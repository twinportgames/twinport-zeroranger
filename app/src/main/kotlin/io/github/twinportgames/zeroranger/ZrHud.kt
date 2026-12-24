package io.github.twinportgames.zeroranger

/**
 * The values ZeroRanger's own HUD draws (controller_hud and draw_hud_part). Bombs are drawn by the HUD only in dream stages (global.dreaming above 0), as many icons as controller_dream.bombs[0], copied to the companion screen. Only what the HUD
 * shows is read (ADR 0012; the duplication is the user's recorded exception for this game, docs/candidates.md in the core repo):
 *  - lives: global.player_lives[0], drawn as ship icons while global.entry_one is 1; a dream stage (global.dreaming above 0)
 *    always draws 2; nothing is drawn for a negative count unless global.determination is 1;
 *  - multiplier: global.multiplier_one plus 10 in tenths (plus 1 in a dream stage), as draw_multiplier builds it; controller_hud_Draw_0 calls draw_multiplier only
 *    while controller_hud.multiplier_mode is not 0 and controller_hud.multiplier_change is below 80 (the HUD slides it off for bosses), see [multiplierShown];
 *  - wave clock (White Vanilla only): drawn while global.difficulty is below 0 and global.timer_wave_goal is above 0; global.timer_wave seconds
 *    and timer_wave_frames counting up, or the time left to the goal while controller_hud.multiplier_mode is 2 or -2 (mini-bosses);
 *  - boss time (every other mode): controller_boss_Draw_0 draws "TIME" and global.timer as three digits while global.difficulty is 0 or above and
 *    controller_boss.mode is not 1, see [bossClock].
 * Score is not part of this HUD and is not read. Everything is hidden when the HUD object does not exist (title, menus, cutscenes).
 */
object ZrHud {
    /** The multiplier's fill, as draw_multiplier reads it: [juice] out of [jmax]. */
    data class Gauge(val juice: Double, val jmax: Int)

    data class Values(val lives: Int?, val bombs: Int?, val multiplier: String?, val clock: String?, val gauge: Gauge? = null) {
        val isEmpty: Boolean get() = lives == null && bombs == null && multiplier == null && clock == null
    }

    fun read(
        hudPresent: Boolean, entryOne: Double, dreaming: Double, determination: Double, lives: Double, bombs: Double,
        multiplier: Double, timerGoal: Double, timerSeconds: Double, timerFrames: Double,
        multiplierMode: Double = Double.NaN, difficulty: Double = Double.NaN,
        juiceOne: Double = Double.NaN, juiceShow: Double = Double.NaN,
        multiplierChange: Double = Double.NaN, bossPresent: Boolean = false, bossMode: Double = Double.NaN, bossTimer: Double = Double.NaN,
    ): Values? {
        if (!hudPresent) return null
        val playerOne = entryOne == 1.0
        val shownLives = when {
            !playerOne -> null
            dreaming > 0 -> 2
            lives.isNaN() -> null
            lives >= 0 || determination == 1.0 -> lives.toInt().coerceAtLeast(0)
            else -> null
        }
        val shownBombs = if (playerOne && dreaming > 0 && !bombs.isNaN() && bombs >= 0) bombs.toInt() else null
        val frames = if (timerFrames.isNaN()) 0.0 else timerFrames
        val shownClock = when {
            bossClockShown(bossPresent, difficulty, bossMode) -> if (bossTimer.isNaN()) null else bossClock(bossTimer)
            !clockShown(timerGoal, difficulty) || timerSeconds.isNaN() -> null
            multiplierMode == 2.0 || multiplierMode == -2.0 -> countdown(timerGoal, timerSeconds, frames)
            else -> clock(timerSeconds, frames)
        }
        val multiplierUp = multiplierShown(multiplierMode, multiplierChange)
        return Values(
            shownLives, shownBombs, if (multiplierUp) multiplier(multiplier, dreaming > 0) else null, shownClock,
            if (multiplierUp) gauge(difficulty, juiceOne, juiceShow) else null,
        )
    }

    /** Where controller_hud_Step_2 stops sliding the multiplier: at this multiplier_change it is off the screen and no longer drawn. */
    const val MULTIPLIER_GONE = 80.0

    /**
     * Whether controller_hud_Draw_0 calls draw_multiplier: multiplier_mode is not 0 and multiplier_change is below 80. set_multiplier_mode turns the mode negative for
     * bosses and Step_2 then slides multiplier_change up to 80, so the multiplier leaves the HUD and its value stands still. An unreadable value does not hide it.
     */
    fun multiplierShown(mode: Double, change: Double): Boolean = mode != 0.0 && !(change >= MULTIPLIER_GONE)

    /**
     * Whether controller_boss_Draw_0 draws its TIME: a controller_boss exists, global.difficulty is 0 or above (White Vanilla has its wave clock instead) and
     * controller_boss.mode is not 1. An unreadable difficulty or mode does not hide it.
     */
    fun bossClockShown(bossPresent: Boolean, difficulty: Double, bossMode: Double): Boolean = bossPresent && !(difficulty < 0) && bossMode != 1.0

    /** The boss time as the boss HUD writes it: max(global.timer, 0) after as many zeros as make three digits. */
    fun bossClock(timer: Double): String = "%03d".format(Math.floor(timer).toInt().coerceAtLeast(0))

    /**
     * Whether controller_hud_Draw_0 draws the clock: global.difficulty below 0 (White Vanilla; vanilla_wave_start, which sets the goals, leaves at once
     * otherwise) and global.timer_wave_goal above 0. Nothing else hides it: global.timer_wave_active only stops the count (wave cleared, bosses) and the
     * stopped time stays on the HUD, and multiplier_mode 2 or -2 switches it to the time left ([countdown]). An unreadable difficulty does not hide it.
     */
    fun clockShown(goal: Double, difficulty: Double): Boolean = goal > 0 && !(difficulty >= 0)

    /**
     * The multiplier's gauge as draw_multiplier picks it: global.juice_one out of 500, or while global.difficulty is above 0 the eased controller_hud.juice_show
     * (out of 512 when global.difficulty is 1, the game's own switch). Null while the value is unreadable.
     */
    fun gauge(difficulty: Double, juiceOne: Double, juiceShow: Double): Gauge? {
        val harder = difficulty > 0
        val juice = if (harder) juiceShow else juiceOne
        if (juice.isNaN()) return null
        return Gauge(juice, if (difficulty == 1.0) 512 else 500)
    }

    /**
     * How many rows, counted from the foot of a digit [digitH] tall, draw_multiplier redraws in the fill colour: none at or below 0, the whole digit at or
     * above [jmax], otherwise floor(0.5 + juice * digitH / (jmax * 2)) * 2 (two-row steps).
     */
    fun fillRows(juice: Double, jmax: Int, digitH: Int): Int = when {
        juice.isNaN() || juice <= 0 -> 0
        juice >= jmax -> digitH
        else -> (Math.floor(0.5 + juice * digitH / (jmax * 2)).toInt() * 2).coerceIn(0, digitH)
    }

    /**
     * What draw_multiplier shows for global.multiplier_one: the game adds 10 outside dream stages and reads the sum in tenths ("x1.0" at 0), and adds 1 in a dream stage
     * (shown as a whole number; the dream format is read from the disassembly, not yet seen in play). Null while unset.
     */
    fun multiplier(raw: Double, dreaming: Boolean = false): String? {
        if (raw.isNaN()) return null
        val multi = raw + if (dreaming) 1 else 10
        if (multi <= 0) return null
        return if (dreaming) "x${multi.toInt()}" else "x" + String.format(java.util.Locale.US, "%.1f", multi / 10)
    }

    /** The clock as the HUD builds it: whole minutes (at most 9 carried from the seconds), seconds capped at 59, hundredths from the frame count. */
    fun clock(seconds: Double, frames: Double): String {
        var mins = 0
        var secs = seconds.toInt().coerceAtLeast(0)
        while (secs >= 60 && mins < 9) { mins++; secs -= 60 }
        val cs = Math.floor(0.5 + frames * 1.66667).toInt().coerceIn(0, 99)
        return "%d:%02d.%02d".format(mins, secs.coerceIn(0, 59), cs)
    }

    /**
     * The time left as the HUD builds it while multiplier_mode is 2 or -2: whole seconds to the goal (in frames, 60 a second) less one, the frame
     * count borrowed from or carried to the seconds, hundredths from the frames left in the second; 0:00.00 once the goal has passed.
     */
    fun countdown(goal: Double, seconds: Double, frames: Double): String {
        var secs = Math.floor(goal / 60).toInt() - 1 - seconds.toInt()
        var frams = frames.toInt() - goal.toInt() % 60
        if (frams < 0) { secs++; frams += 60 } else if (frams >= 60) { secs--; frams -= 60 }
        var mins = 0
        while (secs >= 60 && mins < 9) { mins++; secs -= 60 }
        val cs = Math.floor(0.5 + (59 - frams) * 1.66667).toInt().coerceIn(0, 99)
        return "%d:%02d.%02d".format(mins, secs.coerceIn(0, 59), cs)
    }
}
