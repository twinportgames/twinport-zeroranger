package io.github.twinportgames.zeroranger

/**
 * The stage's collectibles as the game keeps them: global.bonuses, a ds_list whose entries are 0 (not taken) or 1 (taken); the game's
 * stage-clear screen draws one slot per entry (controller_stageclear_Draw_0). The user granted the companion a row of them during play
 * (ADR 0012 exception). Nothing here names them: the row is just the game's own icons, lit when taken.
 */
object ZrCollectibles {
    const val SLOTS = 3

    /** `spr_bonus`, the collectible itself (23x23, 12 frames), and `spr_bonus_hide` (15x15): frame 0 the slot's shape, frame 11 its outline. Numbers of the pinned build (ADR 0005). */
    const val TAKEN_SPRITE = 212; const val TAKEN_FRAMES = 12
    const val HIDE_SPRITE = 213; const val HIDE_FILL_FRAME = 0; const val HIDE_OUTLINE_FRAME = 11

    /**
     * The taken collectible's icon from all frames of `spr_bonus`. Every frame has a comet circling the icon drawn into it (frame 0 shows
     * its tail right of and above the S), so no single frame is the icon alone: the icon is what stays the same in all of them
     * ([Frame.steady]), trimmed to the slot's 15x15 shape. The game animates the comet on its stage-clear screen; the companion shows the still icon.
     */
    fun takenIcon(frames: List<Frame>): Frame? = Frame.steady(frames)?.trimmed()

    /** [size] is the list size (NaN when unavailable) and [entries] its first values (NaN when not a number). Null when the game has no such list yet. */
    fun read(size: Double, entries: List<Double>): List<Boolean>? {
        if (size.isNaN() || size < 1) return null
        // Every stage has three slots; the game's list may hold fewer entries early on, and a slot it has not filled is simply not taken.
        return List(SLOTS) { i -> i < size.toInt() && entries.getOrNull(i) == 1.0 }
    }
}
