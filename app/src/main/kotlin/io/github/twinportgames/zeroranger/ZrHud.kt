package io.github.twinportgames.zeroranger

/**
 * The values ZeroRanger's own HUD draws (controller_hud and draw_hud_part). Bombs are drawn by the HUD only in dream stages (global.dreaming above 0), as many icons as controller_dream.bombs[0], copied to the companion screen. Only what the HUD
 * shows is read (ADR 0012; the duplication is the user's recorded exception for this game, docs/candidates.md in the core repo):
 *  - lives: global.player_lives[0], drawn as ship icons while global.entry_one is 1; a dream stage (global.dreaming above 0)
 *    always draws 2; nothing is drawn for a negative count unless global.determination is 1;
 *  - multiplier: global.multiplier_one plus 10 in tenths (plus 1 in a dream stage), as draw_multiplier builds it;
 *  - wave clock: global.timer_wave seconds and timer_wave_frames, drawn only while global.timer_wave_goal is above 0.
 * Score is not part of this HUD and is not read. Everything is hidden when the HUD object does not exist (title, menus, cutscenes).
 */
object ZrHud {
    data class Values(val lives: Int?, val bombs: Int?, val multiplier: String?, val clock: String?) {
        val isEmpty: Boolean get() = lives == null && bombs == null && multiplier == null && clock == null
    }

    fun read(
        hudPresent: Boolean, entryOne: Double, dreaming: Double, determination: Double, lives: Double, bombs: Double,
        multiplier: Double, timerGoal: Double, timerSeconds: Double, timerFrames: Double,
        timerActive: Double = 1.0, multiplierMode: Double = Double.NaN,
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
        val shownClock = if (clockShown(timerGoal, timerActive, multiplierMode) && !timerSeconds.isNaN()) clock(timerSeconds, if (timerFrames.isNaN()) 0.0 else timerFrames) else null
        return Values(shownLives, shownBombs, multiplier(multiplier, dreaming > 0), shownClock)
    }

    /**
     * Whether controller_hud_Draw_0 draws the clock: global.timer_wave_goal above 0, controller_hud.multiplier_mode not 2 or -2, and the
     * clock text itself only while global.timer_wave_active is 1 (the bosses set it to 0). It also tests global.difficulty (the disassembly
     * reads `difficulty < 0`); that is not mirrored here, see the notes in README.
     */
    fun clockShown(goal: Double, active: Double, multiplierMode: Double): Boolean =
        goal > 0 && active == 1.0 && multiplierMode != 2.0 && multiplierMode != -2.0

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
}
