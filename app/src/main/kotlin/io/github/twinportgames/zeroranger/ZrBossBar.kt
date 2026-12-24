package io.github.twinportgames.zeroranger

import io.github.twinportgames.zeroranger.ZrColors.K
import io.github.twinportgames.zeroranger.ZrColors.ORANGE
import io.github.twinportgames.zeroranger.ZrColors.PEACH
import io.github.twinportgames.zeroranger.ZrColors.WHITE

/**
 * The boss bar as controller_boss_Draw_0 builds it, in the game's own 320-wide units: two halves that meet at x 161, each drained towards the centre through
 * three layers of 36 (boss_hp for the left half, boss_hp_b for the right, 108 when full). A layer is drawn over the one below it: white over light fire above 72,
 * light fire over fire above 36, fire over black below. While hp_fill is not -1 the bar is still filling in: one fire block growing from the centre, 4 units a step each way.
 * The game then draws its boss_bar picture (background 48) over the blocks in black, which cuts them into ticks; [ZrScreens] does the same.
 */
object ZrBossBar {
    data class Bar(val fill: Double, val hp: Double, val hpB: Double)
    /** A filled block from [x0] to [x1] inclusive. */
    data class Seg(val x0: Int, val x1: Int, val color: Int)

    const val LEFT = 18; const val MID = 161; const val RIGHT = 304
    /** The game's background number of the bar picture in the pinned build, and its size. */
    const val ART = 48; const val ART_W = 145; const val ART_H = 8

    fun read(bossPresent: Boolean, fill: Double, hp: Double, hpB: Double): Bar? {
        if (!bossPresent || fill.isNaN()) return null
        return Bar(fill, if (hp.isNaN()) 0.0 else hp, if (hpB.isNaN()) 0.0 else hpB)
    }

    fun segments(b: Bar): List<Seg> {
        if (b.fill != -1.0) {
            val half = (b.fill.coerceIn(0.0, 36.0) * 4).toInt()
            return listOf(Seg(LEFT, RIGHT, K), Seg(MID - half, MID + half, ORANGE))
        }
        val out = ArrayList<Seg>(4)
        val l = b.hp.coerceIn(0.0, 108.0).toInt()
        when {
            l > 72 -> { out += Seg(LEFT, MID, PEACH); out += Seg(450 - l * 4, MID, WHITE) }
            l > 36 -> { out += Seg(LEFT, MID, ORANGE); out += Seg(306 - l * 4, MID, PEACH) }
            else -> { out += Seg(LEFT, MID, K); if (l > 0) out += Seg(MID - l * 4, MID, ORANGE) }
        }
        val r = b.hpB.coerceIn(0.0, 108.0).toInt()
        when {
            r > 72 -> { out += Seg(MID, RIGHT, PEACH); out += Seg(MID, -128 + r * 4, WHITE) }
            r > 36 -> { out += Seg(MID, RIGHT, ORANGE); out += Seg(MID, 16 + r * 4, PEACH) }
            else -> { out += Seg(MID, RIGHT, K); if (r > 0) out += Seg(MID, MID + r * 4, ORANGE) }
        }
        return out
    }
}
