package io.github.twinportgames.zeroranger

/**
 * Which weapons player one has, by the game's own rules (script has_weapon): global.gunb_one is 1 or 2 for weapons 0 and 1,
 * gunc_one for 2 and 3, gund_one for 4 and 5, and 0 for none. The game answers "none" while global.dreaming is above 0. Only
 * owned weapons are listed: no empty slots, no counts, nothing about weapons not owned (ADR 0012).
 *
 * The icon is the pickup's: sprite [ICON_SPRITE] (spr_powerups, 16x17), frame 2 * weapon id (the pickup draws frame
 * powerid * 2 + side). Sprite numbers belong to the pinned build (ADR 0005). The pixels are read at run time from the user's
 * own data.win and never stored.
 */
object ZrWeapons {
    const val ICON_SPRITE = 58
    fun iconFrame(weapon: Int) = weapon * 2

    fun owned(hudPresent: Boolean, entryOne: Double, dreaming: Double, gunB: Double, gunC: Double, gunD: Double): List<Int> {
        if (!hudPresent || entryOne != 1.0 || dreaming > 0) return emptyList()
        val out = ArrayList<Int>(3)
        fun slot(v: Double, first: Int) { if (v == 1.0) out += first else if (v == 2.0) out += first + 1 }
        slot(gunB, 0); slot(gunC, 2); slot(gunD, 4)
        return out
    }

    /** Converts the host query's bytes (8 header bytes: width, height as little-endian int32; then RGBA) to ARGB ints, or null if malformed. */
    fun decode(bytes: ByteArray): Triple<Int, Int, IntArray>? {
        if (bytes.size < 8) return null
        fun i32(o: Int) = (bytes[o].toInt() and 0xFF) or ((bytes[o + 1].toInt() and 0xFF) shl 8) or ((bytes[o + 2].toInt() and 0xFF) shl 16) or ((bytes[o + 3].toInt() and 0xFF) shl 24)
        val w = i32(0); val h = i32(4)
        if (w <= 0 || h <= 0 || w > 1024 || h > 1024 || bytes.size != 8 + w * h * 4) return null
        val px = IntArray(w * h) { i ->
            val o = 8 + i * 4
            ((bytes[o + 3].toInt() and 0xFF) shl 24) or ((bytes[o].toInt() and 0xFF) shl 16) or ((bytes[o + 1].toInt() and 0xFF) shl 8) or (bytes[o + 2].toInt() and 0xFF)
        }
        return Triple(w, h, px)
    }
}
