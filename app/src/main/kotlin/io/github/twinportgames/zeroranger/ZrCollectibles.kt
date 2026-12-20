package io.github.twinportgames.zeroranger

/**
 * The stage's collectibles as the game keeps them: global.bonuses, a ds_list whose entries are 0 (not taken) or 1 (taken); the game's
 * stage-clear screen draws one slot per entry (controller_stageclear_Draw_0). The user granted the companion a row of them during play
 * (ADR 0012 exception). Nothing here names them: the row is just the game's own icons, lit when taken.
 */
object ZrCollectibles {
    const val SLOTS = 3

    /** [size] is the list size (NaN when unavailable) and [entries] its first values (NaN when not a number). Null when the game has no such list yet. */
    fun read(size: Double, entries: List<Double>): List<Boolean>? {
        if (size.isNaN() || size < 1) return null
        val n = minOf(size.toInt(), SLOTS, entries.size)
        return List(n) { entries[it] == 1.0 }
    }
}
