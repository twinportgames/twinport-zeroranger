package io.github.twinportgames.zeroranger

import android.graphics.Bitmap
import io.github.twinportgames.zeroranger.engine.SpriteReader

/** One decoded sprite frame: ARGB pixels, row by row. Game pixels live only in memory, read from the user's own data.win at run time. */
class Frame(val w: Int, val h: Int, val px: IntArray) {
    /** The smallest box holding every pixel with alpha above 0, or null when the frame is empty. Returns (x0, y0, x1, y1) with x1 and y1 exclusive. */
    fun bounds(): IntArray? {
        var x0 = w; var y0 = h; var x1 = -1; var y1 = -1
        for (y in 0 until h) for (x in 0 until w) if (px[y * w + x] ushr 24 != 0) {
            if (x < x0) x0 = x; if (x + 1 > x1) x1 = x + 1; if (y < y0) y0 = y; if (y + 1 > y1) y1 = y + 1
        }
        return if (x1 < 0) null else intArrayOf(x0, y0, x1, y1)
    }

    fun crop(x0: Int, y0: Int, x1: Int, y1: Int): Frame {
        val nw = x1 - x0; val nh = y1 - y0
        return Frame(nw, nh, IntArray(nw * nh) { i -> px[(y0 + i / nw) * w + x0 + i % nw] })
    }

    /** Trimmed on all four sides (what the mockups use for icons and digits). Null when empty. */
    fun trimmed(): Frame? = bounds()?.let { crop(it[0], it[1], it[2], it[3]) }

    /** Trimmed sideways only, keeping the full cell height so every glyph keeps its baseline (what font glyphs use). Null for an empty cell. */
    fun trimmedSideways(): Frame? = bounds()?.let { crop(it[0], 0, it[2], h) }

    fun bitmap(): Bitmap = Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)

    companion object {
        /**
         * The part of an animated sprite that never moves: each pixel's most common value over [frames]. Pixels with alpha 0 count as one
         * value whatever their colour. Null for no frames or frames of different sizes.
         */
        fun steady(frames: List<Frame>): Frame? {
            val first = frames.firstOrNull() ?: return null
            if (frames.any { it.w != first.w || it.h != first.h }) return null
            val counts = HashMap<Int, Int>()
            return Frame(first.w, first.h, IntArray(first.w * first.h) { i ->
                counts.clear()
                for (f in frames) { val c = f.px[i]; counts.merge(if (c ushr 24 == 0) 0 else c, 1, Int::plus) }
                counts.maxByOrNull { it.value }!!.key
            })
        }
    }
}

/**
 * The frames of the multiplier and the collectible row, chosen as the game draws them. Pure (no bitmaps), so the choice can be tested.
 *  - [multX], [multDot]: `spr_multiplier_stuff` frames 0 and 2. draw_multiplier draws each in the main colour and frames 1 and 3, their
 *    shadows, under them; frame 1 is the shadow of the x, not a dot.
 *  - [bonus]: the taken collectible, see [ZrCollectibles.takenIcon]. [bonusFill] and [bonusOutline]: the slot's shape and its outline
 *    (`spr_bonus_hide` frames 0 and 11), which controller_stageclear draws in black and in teal for a collectible not taken.
 */
class HudPieces(val digits: List<Frame>, val multX: Frame, val multDot: Frame, val bonus: Frame, val bonusFill: Frame, val bonusOutline: Frame)

/** A bitmap font made of the game's own glyph frames. Advance is the glyph width plus one pixel; [space] stands in for a space or a missing glyph. */
class SpriteFace(val glyphs: Map<Char, Bitmap>, val space: Int, val height: Int) {
    fun width(text: String): Int = if (text.isEmpty()) 0 else text.sumOf { c -> if (c != ' ' && glyphs.containsKey(c)) glyphs.getValue(c).width + 1 else space } - 1
}

/**
 * Everything the native-style screens draw from the game's own sprites. Sprite numbers belong to the pinned build (ADR 0005);
 * every decoded frame is checked against the size it should have, so a different build gives null and the screens fall back to
 * Twinport's own font and shapes.
 */
class ZrArt(
    val white: SpriteFace, val score: SpriteFace,
    val digits: List<Bitmap>, val multX: Bitmap, val multDot: Bitmap,
    val lives: Bitmap, val powerups: List<Bitmap?>, val ships: List<Bitmap?>,
    val cornersTeal: List<Bitmap>, val cornersOrange: List<Bitmap>,
    val hatchLeft: Bitmap, val hatchRight: Bitmap,
    val logoMenu: Bitmap, val logoSmall: Bitmap, val arrow: Bitmap,
    /** The collectible row's pieces, see [HudPieces]: the taken icon, and the shape and outline of a slot still to find. */
    val bonus: Bitmap, val bonusFill: Bitmap, val bonusOutline: Bitmap,
    /** The launcher toy's ships (Green Kite, White Vulture), each its roll frames from upright (index 0) to the back (index 10), as the game draws them while turning (the other half of the turn is these mirrored). Empty when this build's sprites don't match. */
    val toyShips: List<List<Bitmap>> = emptyList(),
    /** The game's own flash art, null or empty when this build's sprites differ: the ALERT and WARNING texts (their flashing frames), the vertical WARNING, the big two-tone letters of PAUSE, the tall letters of the boss titles, the BGM note and the boss bar's picture. */
    val alert: List<Bitmap> = emptyList(), val warning: List<Bitmap> = emptyList(), val warningV: List<Bitmap> = emptyList(),
    val big: SpriteFace? = null, val tall: SpriteFace? = null, val note: Bitmap? = null, val bossBar: Bitmap? = null,
    /** [bossBar] at twice its pixels, as the game draws it. */
    val bossBar2: Bitmap? = null,
) {
    companion object {
        const val WHITE_FONT = 1211; const val SCORE_FONT = 1217; const val MULT_DIGITS = 1129; const val MULT_STUFF = 1133
        const val LIVES = 1194; const val POWERUPS = 58; const val PLAYER_ICONS = 1204; const val TEXT_FRAME = 1206
        const val KITE = 28; const val VULTURE = 35; const val HATCH = 1046; const val LOGO = 1004; const val MENU_ARROW = 1208
        const val MULT_X_FRAME = 0; const val MULT_DOT_FRAME = 2
        const val WHITE_CHARS = 59
        /** spr_alert_text, warning_text, warning_text_v: 7 frames each, cycling orange, white, orange. sprite_bossfont: "?", "!" then A to Z (the game adds it from character 63). sprite_rybbfont: the boss titles' letters. spr_bgmnote. */
        const val ALERT = 795; const val WARNING = 793; const val WARNING_V = 794; const val BIG_FONT = 1216; const val TALL_FONT = 1214; const val NOTE = 1225
        const val BIG_CHARS = "?!ABCDEFGHIJKLMNOPQRSTUVWXYZ"; const val TALL_CHARS = "ABCDEFGHIJKLMNOPQRSTUVWXYZ2dfno01"
        const val FLASH_FRAMES = 7
        const val SCORE_CHARS = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ+.:x,"

        /** Reads and checks one frame: the decoder's header must say the expected size. */
        private fun frame(read: (Int, Int) -> ByteArray?, sprite: Int, index: Int, w: Int, h: Int): Frame? {
            val d = ZrWeapons.decode(read(sprite, index) ?: return null) ?: return null
            return if (d.first == w && d.second == h) Frame(d.first, d.second, d.third) else null
        }
        private fun frame(read: SpriteReader, sprite: Int, index: Int, w: Int, h: Int): Frame? = frame(read::frame, sprite, index, w, h)

        /** The multiplier's and the collectible row's frames from [read] (sprite number, frame number to the host query's bytes), or null when a frame is missing or has another size. */
        fun hudPieces(read: (Int, Int) -> ByteArray?): HudPieces? {
            fun trimmed(sprite: Int, index: Int, w: Int, h: Int) = frame(read, sprite, index, w, h)?.trimmed()
            val digits = (0..9).map { trimmed(MULT_DIGITS, it, 20, 28) ?: return null }
            val taken = (0 until ZrCollectibles.TAKEN_FRAMES).map { frame(read, ZrCollectibles.TAKEN_SPRITE, it, 23, 23) ?: return null }
            return HudPieces(
                digits, trimmed(MULT_STUFF, MULT_X_FRAME, 15, 14) ?: return null, trimmed(MULT_STUFF, MULT_DOT_FRAME, 15, 14) ?: return null,
                ZrCollectibles.takenIcon(taken) ?: return null,
                trimmed(ZrCollectibles.HIDE_SPRITE, ZrCollectibles.HIDE_FILL_FRAME, 15, 15) ?: return null,
                trimmed(ZrCollectibles.HIDE_SPRITE, ZrCollectibles.HIDE_OUTLINE_FRAME, 15, 15) ?: return null,
            )
        }

        /** Frames 10 down to 0 of a player ship sprite: upright, edge-on (5), back (0); the game's frames 11 to 19 are their mirror images, so ShipToy mirrors these. Null unless every one decodes at the expected size. */
        private fun toyShip(read: SpriteReader, sprite: Int, w: Int, h: Int): List<Bitmap>? =
            (10 downTo 0).map { frame(read, sprite, it, w, h)?.bitmap() ?: return null }

        private fun face(read: SpriteReader, sprite: Int, cell: Int, chars: String, space: Int): SpriteFace? = face(read, sprite, cell, cell, chars, space)

        private fun face(read: SpriteReader, sprite: Int, cellW: Int, cellH: Int, chars: String, space: Int): SpriteFace? {
            val out = HashMap<Char, Bitmap>()
            for ((i, c) in chars.withIndex()) {
                val f = frame(read, sprite, i, cellW, cellH) ?: return null
                f.trimmedSideways()?.let { out[c] = it.bitmap() }
            }
            return SpriteFace(out, space, cellH)
        }

        /** All [FLASH_FRAMES] frames of a flash text, or an empty list when one is missing or has another size. */
        private fun frames(read: SpriteReader, sprite: Int, w: Int, h: Int): List<Bitmap> {
            return (0 until FLASH_FRAMES).map { frame(read, sprite, it, w, h)?.bitmap() ?: return emptyList() }
        }

        /** Decodes everything, or null when the data.win does not hold the expected sprites. Blocking; run it off the UI thread. */
        fun load(read: SpriteReader): ZrArt? {
            val white = face(read, WHITE_FONT, 10, String(CharArray(WHITE_CHARS) { (32 + it).toChar() }), 5) ?: return null
            val score = face(read, SCORE_FONT, 14, SCORE_CHARS, 8) ?: return null
            fun trimmed(sprite: Int, index: Int, w: Int, h: Int) = frame(read, sprite, index, w, h)?.trimmed()?.bitmap()
            val hud = hudPieces(read::frame) ?: return null
            val corners = (0..7).map { trimmed(TEXT_FRAME, it, 14, 14) ?: return null }
            val hatchA = frame(read, HATCH, 0, 92, 176)?.bitmap() ?: return null
            val hatchB = frame(read, HATCH, 1, 92, 176)?.bitmap() ?: return null
            val bar = ZrWeapons.decode(read.background(ZrBossBar.ART) ?: ByteArray(0))?.takeIf { it.first == ZrBossBar.ART_W && it.second == ZrBossBar.ART_H }?.let { Frame(it.first, it.second, it.third).bitmap() }
            return ZrArt(
                white, score, hud.digits.map { it.bitmap() }, hud.multX.bitmap(), hud.multDot.bitmap(),
                trimmed(LIVES, 0, 9, 13) ?: return null,
                (0..5).map { frame(read, POWERUPS, it * 2, 16, 17)?.bitmap() },
                (0..6).map { frame(read, PLAYER_ICONS, it, 15, 13)?.trimmed()?.bitmap() },
                corners.subList(0, 4), corners.subList(4, 8), hatchA, hatchB,
                frame(read, LOGO, 11, 146, 22)?.bitmap() ?: return null, frame(read, LOGO, 10, 146, 22)?.bitmap() ?: return null,
                frame(read, MENU_ARROW, 1, 6, 11)?.bitmap() ?: return null,
                hud.bonus.bitmap(), hud.bonusFill.bitmap(), hud.bonusOutline.bitmap(),
                listOfNotNull(toyShip(read, KITE, 17, 21), toyShip(read, VULTURE, 23, 18)),
                frames(read, ALERT, 77, 16), frames(read, WARNING, 141, 16), frames(read, WARNING_V, 17, 124),
                face(read, BIG_FONT, 17, 18, BIG_CHARS, 8), face(read, TALL_FONT, 10, 64, TALL_CHARS, 6),
                trimmed(NOTE, 0, 8, 9),
                bar, bar?.let { Bitmap.createScaledBitmap(it, it.width * 2, it.height * 2, false) },
            )
        }
    }
}

/** Where art loads from and who wants to know when it is ready. One copy per process, shared by the launcher, its companion and the game. */
object ZrArtStore {
    @Volatile var art: ZrArt? = null
        private set
    /** True once a load for the current data.win has finished, whether or not it worked. */
    @Volatile var settled = false
        private set
    private var path: String? = null
    private var running = false
    private val waiting = ArrayList<() -> Unit>()

    /** Starts (once per data.win) the background load; [onDone] runs on that thread when it is finished. */
    @Synchronized fun ensure(dataWinPath: String, onDone: () -> Unit) {
        if (path == dataWinPath && settled) { onDone(); return }
        waiting += onDone
        if (running) return
        if (path != dataWinPath) { art = null; settled = false; path = dataWinPath }
        running = true
        Thread({
            val loaded = try { SpriteReader.open(dataWinPath)?.use { ZrArt.load(it) } } catch (e: Throwable) { android.util.Log.w("ZeroRanger", "art load failed", e); null }
            val todo: List<() -> Unit>
            synchronized(this) { art = loaded; settled = true; running = false; todo = ArrayList(waiting); waiting.clear() }
            todo.forEach { it() }
        }, "ZrArt").start()
    }

    /** Forget the art (the game data was removed or replaced). */
    @Synchronized fun reset() { art = null; settled = false; path = null }
}
