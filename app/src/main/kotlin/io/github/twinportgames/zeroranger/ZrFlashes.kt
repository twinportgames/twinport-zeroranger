package io.github.twinportgames.zeroranger

/** One of the game's own full-width flashes, mirrored on the companion while the game draws it on the top screen (ADR 0012: only what the game shows, when it shows it). */
sealed class ZrFlash {
    /** The mini-boss ALERT band (spr_alert_text scrolling between two lines) with its subtitle lines; empty until the game draws them. */
    data class Alert(val upper: String, val lower: String) : ZrFlash()
    /** The boss WARNING's first beat: columns of warning_text_v down the screen. */
    object Columns : ZrFlash()
    /** The boss WARNING band (warning_text scrolling between two lines) and the boss title under it. */
    data class Warning(val name: String) : ZrFlash()
    /** The two lines the game types out after a mini-boss ("... HAS BEEN BANISHED", "PROCEEDING WITH THE MISSION"), as far as it has typed them. */
    data class Banner(val a: String, val b: String) : ZrFlash()
}

/**
 * Reads the flash from the objects that draw it:
 *  - miniwarning_a, _b, _c, _d (children of miniwarning_parent): its Draw shows the band and the scrolling ALERT while phase is 3 to 5, and the lines
 *    warning_subtitle_upper and warning_subtitle while phase is 4 or 5;
 *  - warning_text_a, _a_ex, _b, _b_ex, _c, _erasure, _dream (children of warning_parent): columns of WARNING while phase is 2 or less, then the band; boss_name is the title;
 *  - miniwarning_after: texta_show and textb_show, the text typed so far.
 */
object ZrFlashes {
    /** Probed through the parents: the runner lists an instance under its own object and under every ancestor, so one name covers the children. */
    val MINI = listOf("miniwarning_parent")
    val WARNINGS = listOf("warning_parent")
    const val AFTER = "miniwarning_after"

    fun read(
        miniPhases: List<Double>, miniUpper: List<String?>, miniLower: List<String?>, warningPhases: List<Double>, warningNames: List<String?>,
        afterPresent: Boolean, afterA: String?, afterB: String?,
    ): ZrFlash? {
        for ((i, phase) in miniPhases.withIndex()) if (phase >= 3 && phase < 6) {
            val text = phase >= 4
            return ZrFlash.Alert(if (text) miniUpper.getOrNull(i).orEmpty() else "", if (text) miniLower.getOrNull(i).orEmpty() else "")
        }
        for ((i, phase) in warningPhases.withIndex()) if (!phase.isNaN()) return if (phase <= 2) ZrFlash.Columns else ZrFlash.Warning(warningNames.getOrNull(i).orEmpty())
        if (afterPresent && (!afterA.isNullOrEmpty() || !afterB.isNullOrEmpty())) return ZrFlash.Banner(afterA.orEmpty(), afterB.orEmpty())
        return null
    }

    /** How far the scrolling text has moved left at [tick] (two pixels a tick), as the x of the copy that starts the row, within one [period]. */
    fun scroll(tick: Int, period: Int): Int = (period - Math.floorMod(tick * 2, period)) % period

    /** Left edges of the copies that cover a row [width] wide: one period before [offset], then every [period]. */
    fun copies(offset: Int, period: Int, width: Int): List<Int> {
        val out = ArrayList<Int>(); var x = offset - period
        while (x < width) { out += x; x += period }
        return out
    }
}

/** The paused state every companion shows (ADR 0012, 22 Dec): by the game's own pause menu (a controller_pause exists) or by Twinport's Back menu. */
object ZrPause {
    const val OBJECT = "controller_pause"
    fun paused(gamePauseObjects: Int, menuOpen: Boolean): Boolean = gamePauseObjects > 0 || menuOpen
}
