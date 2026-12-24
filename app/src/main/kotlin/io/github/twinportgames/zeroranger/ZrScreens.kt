package io.github.twinportgames.zeroranger

import android.graphics.Bitmap
import io.github.twinportgames.zeroranger.ZrColors.DTEAL
import io.github.twinportgames.zeroranger.ZrColors.EMBLEM
import io.github.twinportgames.zeroranger.ZrColors.K
import io.github.twinportgames.zeroranger.ZrColors.ORANGE
import io.github.twinportgames.zeroranger.ZrColors.PEACH
import io.github.twinportgames.zeroranger.ZrColors.TEAL
import io.github.twinportgames.zeroranger.ZrColors.WHITE

/** What the in-game companion shows, copied from the game's own HUD and weapon state (see ZrHud, ZrWeapons). Null or empty means the game shows nothing there. */
class HudModel(
    val hudUp: Boolean = false, val lives: Int? = null, val bombs: Int? = null, val multiplier: String? = null, val clock: String? = null,
    /** The multiplier's fill (see [ZrHud.gauge]); null draws the digits unfilled. */
    val gauge: ZrHud.Gauge? = null,
    /** Frame of `spr_player_icons` for the chosen ship (global.player_ship[0] - 1), once the game has shown it. */
    val ship: Int? = null, val weapons: List<Int> = emptyList(),
    /** One entry per collectible slot of the stage, true when taken; null when the game has none. */
    val collectibles: List<Boolean>? = null,
    /** The current track's title as the game's own popup named it (see [ZrSong]); null for none. */
    val song: String? = null,
    /** The flash the game is drawing on the top screen right now (see [ZrFlashes]). */
    val flash: ZrFlash? = null,
    /** The boss bar while the game draws one (see [ZrBossBar]). */
    val bossBar: ZrBossBar.Bar? = null,
    /** The game is paused, by its own pause menu or by Twinport's Back menu (see [ZrPause]). */
    val paused: Boolean = false,
)

/** Touch target ids and rectangles of the companion, in canvas pixels, shared by drawing and tests. */
object ZrLayout {
    const val ID_ITEM = 10
    /** Greedy word wrap by measured width; a word wider than the line stands alone. */
    fun wrap(text: String, maxWidth: Int, measure: (String) -> Int): List<String> {
        val out = ArrayList<String>()
        for (para in text.split('\n')) {
            var line = ""
            for (word in para.split(' ').filter { it.isNotEmpty() }) {
                val t = if (line.isEmpty()) word else "$line $word"
                if (line.isNotEmpty() && measure(t) > maxWidth) { out += line; line = word } else line = t
            }
            out += line
        }
        return out
    }

    /** The multiplier string ("x1.0", "x12") as the tokens drawn: the digits and the dot, without the leading x. */
    fun multiplierTokens(s: String): List<Char> = s.removePrefix("x").filter { it.isDigit() || it == '.' }.toList()

    /** One piece of the multiplier at its top-left corner: [token] is 'x', '.', or a digit. */
    data class Piece(val token: Char, val x: Int, val y: Int)

    /** How far above the digits' foot the dot starts: its 4x4 block ends on the foot and its tail hangs below, as the game's HUD shows it. */
    const val DOT_ABOVE_FOOT = 4

    /**
     * Where the multiplier's pieces go, as one row centred on [cx] with the digits' top at [y]: the x (3 pixels before the digits, 4 above
     * their foot), then the [tokens] one pixel apart. Sizes are the trimmed frames'. Empty without tokens.
     */
    fun multiplierPlan(tokens: List<Char>, cx: Int, y: Int, xW: Int, xH: Int, digitW: (Int) -> Int, digitH: Int, dotW: Int): List<Piece> {
        if (tokens.isEmpty()) return emptyList()
        val widths = tokens.map { if (it == '.') dotW else digitW(it - '0') }
        var x = cx - (xW + 3 + widths.sum() + (tokens.size - 1)) / 2
        val out = ArrayList<Piece>(tokens.size + 1)
        out += Piece('x', x, y + digitH - xH - 4); x += xW + 3
        for ((i, t) in tokens.withIndex()) { out += Piece(t, x, if (t == '.') y + digitH - DOT_ABOVE_FOOT else y); x += widths[i] + 1 }
        return out
    }

    /** Only the digits take the chain gauge's fill; draw_multiplier never fills the x or the dot. */
    fun fillable(token: Char): Boolean = token in '0'..'9'

    /** Gap between life icons, and between the last icon and the count that replaces a row too long to fit. */
    const val LIFE_GAP = 3

    /** What the LIVES row draws: [icons] ship icons, then [count] ("x9") in the score font when the row would run into the TIME label. */
    data class LivesPlan(val icons: Int, val count: String?)

    /**
     * The LIVES row from [left], one icon [iconW] wide and [LIFE_GAP] apart, must end by [limit] (the TIME label's left edge less a margin, or the screen's
     * right margin). All [n] icons when they fit; otherwise a single icon followed by "x[n]" in the score font, which is far shorter than the row it replaces.
     */
    fun livesPlan(n: Int, left: Int, iconW: Int, limit: Int): LivesPlan {
        if (n <= 0) return LivesPlan(0, null)
        if (left + n * (iconW + LIFE_GAP) - LIFE_GAP <= limit) return LivesPlan(n, null)
        return LivesPlan(1, "x$n")
    }

    /** Where the TIME label starts: [CLOCK_LABEL_W] left of the clock, which ends at the screen's right margin. */
    const val CLOCK_LABEL_W = 34
    /** Clear space kept between the LIVES row and the TIME label. */
    const val LIVES_MARGIN = 6

    // ---- the song title's row ----

    /** A stretch of the title in one colour: [light] is the part after the game's " - ", which its popup draws in the lighter fire colour. */
    data class Run(val text: String, val light: Boolean)

    /** Line height of the song rows, and how far above the canvas's foot the last one starts (the row above the FPS counter). */
    const val SONG_STEP = 11; const val SONG_ABOVE_FOOT = 36

    /**
     * The title as rows of runs: one row when it fits [maxWidth], otherwise wrapped at spaces (the turned 240-wide canvas). The colour changes
     * where the game's popup changes it, see [ZrSong.parts]; a run never holds both colours. Runs of a row are drawn a space apart.
     */
    fun songRows(title: String, maxWidth: Int, measure: (String) -> Int): List<List<Run>> {
        val (a, b) = ZrSong.parts(title)
        val words = a.split(' ').filter { it.isNotEmpty() }.map { it to false } + (b?.split(' ')?.filter { it.isNotEmpty() }?.map { it to true } ?: emptyList())
        val lines = ArrayList<ArrayList<Pair<String, Boolean>>>(); var line = ArrayList<Pair<String, Boolean>>()
        for (word in words) {
            if (line.isNotEmpty() && measure((line + word).joinToString(" ") { it.first }) > maxWidth) { lines += line; line = ArrayList() }
            line += word
        }
        if (line.isNotEmpty()) lines += line
        return lines.map { l ->
            val runs = ArrayList<Run>()
            for ((text, light) in l) {
                val last = runs.lastOrNull()
                if (last != null && last.light == light) runs[runs.size - 1] = Run(last.text + " " + text, light) else runs += Run(text, light)
            }
            runs
        }
    }

    /** Top of each of [rows] song rows on a canvas [h] tall: the last sits above the FPS counter, earlier ones stack upwards. */
    fun songRowYs(h: Int, rows: Int): List<Int> = List(rows) { h - SONG_ABOVE_FOOT - (rows - 1 - it) * SONG_STEP }

    /** Where the rows at the foot begin (3 pixels of clear space above the song's first row, or above the FPS counter), or null when the foot is empty. */
    fun footTop(h: Int, songRows: Int, fps: Boolean): Int? = when {
        songRows > 0 -> songRowYs(h, songRows).first() - 3
        fps -> h - 23
        else -> null
    }

    // ---- the boss bar ----

    /** How the boss bar's picture sits on the canvas: [scale] of its pixels, left edge [x], top [y]. */
    data class BarPlan(val scale: Int, val x: Int, val y: Int)

    /** The game draws the bar picture ([artW] wide) at twice its pixels, 290 wide; the 320-wide canvas does the same, the turned 240-wide one shows it once, both centred. */
    fun barPlan(w: Int, artW: Int): BarPlan { val scale = if (w >= artW * 2 + 16) 2 else 1; return BarPlan(scale, (w - artW * scale) / 2, 27) }

    /** A game x (its picture starts at x 16, in twice-pixel units) on the canvas. */
    fun barX(plan: BarPlan, gameX: Int): Int = plan.x + (gameX - 16) * plan.scale / 2

    // ---- the block under the top rows ----

    /** Vertical places of the stage companion's pieces. [multiplierY] is null while the multiplier is not drawn. */
    data class Middle(val emblemCy: Int, val ruleY: Int, val multiplierY: Int?, val shipY: Int, val weaponsY: Int, val slotsY: Int)

    /**
     * The usual layout puts the multiplier under the rule and the ship, weapons and collectibles under it. While a boss bar is up ([boss]) the rule moves
     * below the bar; if the game also hides its multiplier then (it does in boss fights), the ship, weapons and collectibles move up to the middle of the emblem.
     */
    fun middle(w: Int, h: Int, boss: Boolean, multiplierUp: Boolean, hasShip: Boolean): Middle {
        val rule = if (boss) 47 else 24
        if (boss && !multiplierUp) { val cy = h / 2 + 6; return Middle(cy, rule, null, cy - 18, cy, cy + 24) }
        val my = if (h > w) 88 else 64; val ry = my + 62; val wy = if (hasShip) ry + 22 else ry
        return Middle(h / 2 + 2, rule, if (multiplierUp) my else null, ry + 2, wy, wy + 28)
    }

    /** Whether the PAUSE word ([wordH] tall, 2 clear pixels each side) fits between the rule and a piece that starts at [nextY]. */
    fun pauseFits(ruleY: Int, nextY: Int, wordH: Int): Boolean = nextY - ruleY - 1 >= wordH + 4

    /** Top of the PAUSE word ([wordH] tall), centred in the clear space between the rule and the next piece below it. */
    fun pauseY(ruleY: Int, nextY: Int, wordH: Int): Int = ruleY + 1 + (nextY - ruleY - 1 - wordH) / 2

    enum class SlotPiece { TAKEN, FILL, OUTLINE }

    /** One layer of a collectible slot: the piece and the colour it is drawn in, null for its own colours. */
    data class SlotLayer(val piece: SlotPiece, val tint: Int?)

    /**
     * What is drawn in a collectible's slot, bottom layer first, as controller_stageclear does: taken, the icon in its own colours (it brings
     * its own black body, so nothing goes under it); not taken, the slot's shape in black and its outline in teal on top.
     */
    fun collectibleLayers(taken: Boolean): List<SlotLayer> =
        if (taken) listOf(SlotLayer(SlotPiece.TAKEN, null)) else listOf(SlotLayer(SlotPiece.FILL, K), SlotLayer(SlotPiece.OUTLINE, TEAL))
}

/** Drawing of every ZeroRanger screen, from the mockups in work/nm1/mockups (zr_mock.py). Pure drawing: state comes in, pixels and touch targets go out. */
object ZrScreens {
    // ---- pieces of the game's look ----

    fun emblem(p: Pen, a: ZrArt, cx: Int, cy: Int) {
        p.bitmap(a.hatchLeft, cx - a.hatchLeft.width, cy - a.hatchLeft.height / 2, EMBLEM)
        p.bitmap(a.hatchRight, cx, cy - a.hatchRight.height / 2, EMBLEM)
    }

    /** The game's text-frame corner pieces around the box; [orange] picks the orange set. */
    fun corners(p: Pen, a: ZrArt, x0: Int, y0: Int, x1: Int, y1: Int, orange: Boolean) {
        val c = if (orange) a.cornersOrange else a.cornersTeal
        p.bitmap(c[0], x0, y0); p.bitmap(c[1], x1 - c[1].width + 1, y0)
        p.bitmap(c[2], x0, y1 - c[2].height + 1); p.bitmap(c[3], x1 - c[3].width + 1, y1 - c[3].height + 1)
    }

    private fun button(p: Pen, a: ZrArt, b: IntArray, text: String, on: Boolean, id: Int) {
        if (on) p.rect(b[0] + 3, b[1] + 3, b[2] - 3, b[3] - 3, ORANGE)
        corners(p, a, b[0], b[1], b[2], b[3], on)
        p.center(a.score, (b[0] + b[2] + 1) / 2, (b[1] + b[3]) / 2 - 5, text, if (on) K else PEACH)
        p.hit(b[0], b[1], b[2], b[3], id)
    }

    private fun multiplier(p: Pen, a: ZrArt, cx: Int, y: Int, text: String, gauge: ZrHud.Gauge?) {
        // the x and the dot in orange, the digits in peach, as the game's HUD colours them
        for (piece in ZrLayout.multiplierPlan(ZrLayout.multiplierTokens(text), cx, y, a.multX.width, a.multX.height, { a.digits[it].width }, a.digits[0].height, a.multDot.width)) when (piece.token) {
            'x' -> p.bitmap(a.multX, piece.x, piece.y, ORANGE)
            '.' -> p.bitmap(a.multDot, piece.x, piece.y, ORANGE)
            else -> if (ZrLayout.fillable(piece.token)) {
                // the digit in peach, its bottom rows again in orange as far as the chain gauge reaches (draw_multiplier's draw_sprite_part_ext)
                val d = a.digits[piece.token - '0']
                p.bitmap(d, piece.x, piece.y, PEACH)
                val rows = if (gauge == null) 0 else ZrHud.fillRows(gauge.juice, gauge.jmax, d.height)
                if (rows > 0) p.bitmapRows(d, piece.x, piece.y, rows, ORANGE)
            }
        }
    }

    // ---- companion in a stage: pure layout, so tests can check the centring ----

    const val SLOT = 23; const val WEAPON_W = 16; private const val WEAPON_GAP = 8; private const val SLOT_STEP = 34

    /** Left edge of an item [w] wide centred on [cx]; the margins either side differ by at most one pixel. */
    fun centredX(cx: Int, w: Int): Int = cx - w / 2

    /** Left edges of [n] weapon icons ([WEAPON_W] wide, [WEAPON_GAP] apart) as one row centred on [cx]. */
    fun weaponRowXs(cx: Int, n: Int): IntArray {
        val total = n * WEAPON_W + (n - 1).coerceAtLeast(0) * WEAPON_GAP
        val x0 = centredX(cx, total)
        return IntArray(n) { x0 + it * (WEAPON_W + WEAPON_GAP) }
    }

    /** The [SLOT] square (x, y) of collectible [i] of [n], the row centred on [cx], top at [y]. */
    fun collectibleSlot(cx: Int, i: Int, n: Int, y: Int): IntArray {
        val rowW = (n - 1) * SLOT_STEP + SLOT
        return intArrayOf(centredX(cx, rowW) + i * SLOT_STEP, y)
    }

    // ---- companion in a stage ----

    /**
     * The in-game companion, touch-free: HUD copy, the chosen ship and owned weapons, the stage's collectibles, and the FPS counter when it is on
     * (FPS on and off are a launcher setting, not a control here). Canvas is 320x240 or, turned with the game, 240x320.
     */
    fun companion(p: Pen, art: ZrArt?, w: Int, h: Int, m: HudModel, fpsText: String?, tick: Int = 0) {
        val cx = w / 2
        if (art == null) { companionOwn(p, w, h, m, fpsText); return }
        if (m.hudUp) {
            p.dim = m.paused // the HUD stays readable at half brightness; the PAUSE word and the FPS counter are drawn at full
            val bar = m.bossBar?.takeIf { art.bossBar != null }
            val shipIcon = m.ship?.let { art.ships.getOrNull(it) }
            val ruleY = if (bar != null) 47 else 24
            val bandY = (if (h > w) 88 else 64) - 4
            // a banner wide enough to reach the BOMBS count (the turned canvas, dream stages) starts a row lower
            val bannerY = ruleY + 6 + if (m.bombs != null && m.flash is ZrFlash.Banner && cx - art.white.width(m.flash.a) / 2 < 68) 14 else 0
            val flashTop = when (m.flash) { is ZrFlash.Alert -> bandY; is ZrFlash.Warning -> bandY - 4; is ZrFlash.Columns -> ruleY + 2; is ZrFlash.Banner -> bannerY; null -> null }
            // paused: the PAUSE word needs the space under the rule; a flash that leaves none waits, undrawn, until the game goes on (it is frozen meanwhile)
            val flash = m.flash?.takeUnless { m.paused && art.big != null && !ZrLayout.pauseFits(ruleY, flashTop!!, art.big.height) }
            // the game hides its own multiplier under the ALERT band, and the band sits where the multiplier does
            val mid = ZrLayout.middle(w, h, bar != null, m.multiplier != null && flash !is ZrFlash.Alert, shipIcon != null)
            emblem(p, art, cx, mid.emblemCy)
            val songLines = m.song?.let { ZrLayout.songRows(it, w - 16 - songLead(art)) { t -> art.white.width(t) } }
            if (flash is ZrFlash.Columns) {
                // the columns run the whole field, as on the top screen; the top rows and the song and FPS rows stay clear of them
                warningColumns(p, art, w, h, mid.ruleY + 2, tick); p.rect(0, 0, w - 1, mid.ruleY + 1, K)
                ZrLayout.footTop(h, songLines?.size ?: 0, fpsText != null)?.let { p.rect(0, it, w - 1, h - 1, K) }
            }
            p.hline(8, w - 9, mid.ruleY, DTEAL)
            // the TIME label's left edge bounds the LIVES row: the row shrinks to one icon and a count rather than run into it
            val clockX = m.clock?.let { w - 8 - art.score.width(it) }
            val livesLimit = if (clockX != null) clockX - ZrLayout.CLOCK_LABEL_W - ZrLayout.LIVES_MARGIN else w - 9
            m.lives?.let { n ->
                p.text(art.white, 8, 8, "LIVES", TEAL)
                val plan = ZrLayout.livesPlan(n, 50, art.lives.width, livesLimit)
                for (i in 0 until plan.icons) p.bitmap(art.lives, 50 + i * (art.lives.width + ZrLayout.LIFE_GAP), 5, ORANGE)
                plan.count?.let { p.text(art.score, 50 + art.lives.width + 4, 6, it, ORANGE) }
            }
            m.clock?.let { t ->
                p.text(art.score, clockX!!, 6, t, PEACH); p.text(art.white, clockX - ZrLayout.CLOCK_LABEL_W, 8, "TIME", TEAL)
            }
            if (bar != null) bossBar(p, art.bossBar!!, art.bossBar2 ?: art.bossBar, w, bar)
            val belowRule = mid.ruleY + 4
            m.bombs?.let { n -> p.text(art.white, 8, belowRule + 2, "BOMBS", TEAL); p.text(art.score, 50, belowRule, n.toString(), PEACH) }
            val wide = flash is ZrFlash.Columns || flash is ZrFlash.Warning // these two take the whole field under the top rows, as they do on the top screen
            // the multiplier follows the game's own HUD alone: the game takes it off itself when a warning starts (set_multiplier_mode), a moment after the columns come up
            mid.multiplierY?.let { my -> m.multiplier?.let { s -> p.center(art.white, cx, my, "MULTIPLIER", PEACH); multiplier(p, art, cx, my + 14, s, m.gauge) } }
            if (!wide) {
                // the chosen ship centred on its own row, the owned weapons centred on the row below, then the stage's collectibles
                val weaponIcons = m.weapons.mapNotNull { art.powerups.getOrNull(it) }
                if (shipIcon != null) p.bitmap(shipIcon, centredX(cx, shipIcon.width), mid.shipY, ORANGE)
                weaponRowXs(cx, weaponIcons.size).forEachIndexed { i, x -> p.bitmap(weaponIcons[i], x, mid.weaponsY) }
                // the stage's collectibles, in the game's own icons and drawn as its stage-clear screen draws them
                m.collectibles?.let { c ->
                    c.forEachIndexed { i, taken ->
                        val slot = collectibleSlot(cx, i, c.size, mid.slotsY)
                        for (layer in ZrLayout.collectibleLayers(taken)) {
                            val b = when (layer.piece) { ZrLayout.SlotPiece.TAKEN -> art.bonus; ZrLayout.SlotPiece.FILL -> art.bonusFill; ZrLayout.SlotPiece.OUTLINE -> art.bonusOutline }
                            p.bitmap(b, slot[0] + (SLOT - b.width) / 2, slot[1] + (SLOT - b.height) / 2, layer.tint)
                        }
                    }
                }
            }
            when (flash) {
                is ZrFlash.Alert -> alertBand(p, art, w, bandY, flash, tick)
                is ZrFlash.Warning -> warningBand(p, art, w, bandY - 4, flash, tick)
                is ZrFlash.Banner -> { p.center(art.white, cx, bannerY, flash.a, WHITE); p.center(art.white, cx, bannerY + 13, flash.b, PEACH) }
                else -> {}
            }
            songLines?.let { songRows(p, art, w, h, it) }
            p.dim = false
            if (m.paused) art.big?.let { big ->
                // the game's own word in its own pause-title letters, in the clear space under the rule
                val next = (if (flash != null) flashTop else null) ?: mid.multiplierY ?: mid.shipY
                bigWord(p, big, cx, ZrLayout.pauseY(mid.ruleY, next, big.height), PAUSE_WORD)
            }
        } else {
            idleCard(p, art, w, h, null, null)
        }
        fpsText?.let { p.center(art.white, cx, h - 20, it, TEAL) }
    }

    /** What the game's pause menu is headed (controller_pause_Draw_0 pushes this string). */
    const val PAUSE_WORD = "PAUSE"

    /** A word in the big two-tone letters, in their own colours, two pixels apart, centred on [cx]. */
    private fun bigWord(p: Pen, f: SpriteFace, cx: Int, y: Int, word: String) {
        val glyphs = word.mapNotNull { f.glyphs[it] }
        var x = cx - (glyphs.sumOf { it.width + 2 } - 2) / 2
        for (g in glyphs) { p.bitmap(g, x, y); x += g.width + 2 }
    }

    /** The song title's row or rows above the FPS counter: the game's note, then the title in the popup's two colours. */
    private fun songLead(a: ZrArt): Int = (a.note?.width ?: 0) + 4

    private fun songRows(p: Pen, a: ZrArt, w: Int, h: Int, rows: List<List<ZrLayout.Run>>) {
        val noteW = songLead(a)
        val ys = ZrLayout.songRowYs(h, rows.size)
        for ((i, row) in rows.withIndex()) {
            val textW = row.sumOf { a.white.width(it.text) } + (row.size - 1) * a.white.space
            val lead = if (i == 0) noteW else 0
            var x = w / 2 - (lead + textW) / 2
            if (i == 0) { a.note?.let { p.bitmap(it, x, ys[i] + 2, ORANGE) }; x += lead }
            for (run in row) { p.text(a.white, x, ys[i], run.text, if (run.light) PEACH else ORANGE); x += a.white.width(run.text) + a.white.space }
        }
    }

    /** The boss bar under the top row: the game's blocks ([ZrBossBar.segments]), then its bar picture in black over them, which leaves the ticks. */
    private fun bossBar(p: Pen, art: Bitmap, art2: Bitmap, w: Int, bar: ZrBossBar.Bar) {
        val plan = ZrLayout.barPlan(w, ZrBossBar.ART_W)
        val y0 = plan.y + plan.scale; val y1 = plan.y + 7 * plan.scale
        for (s in ZrBossBar.segments(bar)) p.rect(ZrLayout.barX(plan, s.x0), y0, ZrLayout.barX(plan, s.x1), y1, s.color)
        p.bitmap(if (plan.scale == 2) art2 else art, plan.x, plan.y, K)
    }

    /** Which of a flash text's 7 frames shows at [tick]: the game steps its image a little slower than once a frame. */
    private fun flashFrame(frames: List<Bitmap>, tick: Int): Bitmap = frames[Math.floorMod(tick / 4, frames.size)]

    /** The ALERT band where the multiplier sits: two white lines, the game's ALERT text scrolling between them, its subtitle lines under it. */
    private fun alertBand(p: Pen, a: ZrArt, w: Int, top: Int, f: ZrFlash.Alert, tick: Int) {
        if (a.alert.isEmpty()) return
        p.rect(0, top + 1, w - 1, top + 55, K)
        p.hline(0, w - 1, top, WHITE); p.hline(0, w - 1, top + 56, WHITE)
        val period = a.alert[0].width + 3
        for (x in ZrFlashes.copies(ZrFlashes.scroll(tick, period), period, w)) p.bitmap(flashFrame(a.alert, tick), x, top + 6)
        p.center(a.white, w / 2, top + 28, f.upper, WHITE); p.center(a.white, w / 2, top + 41, f.lower, WHITE)
    }

    /** The WARNING band and, under it, the boss title in the game's tall letters. */
    private fun warningBand(p: Pen, a: ZrArt, w: Int, top: Int, f: ZrFlash.Warning, tick: Int) {
        if (a.warning.isEmpty()) return
        p.hline(0, w - 1, top, WHITE); p.hline(0, w - 1, top + 24, WHITE)
        val period = a.warning[0].width + 6
        for (x in ZrFlashes.copies(ZrFlashes.scroll(tick, period), period, w)) p.bitmap(flashFrame(a.warning, tick), x, top + 4)
        a.tall?.let { p.center(it, w / 2, top + 32, f.name, ORANGE) }
    }

    /** Columns of the vertical WARNING from [top] to the foot, every second one half a text lower, as the top screen staggers them. */
    private fun warningColumns(p: Pen, a: ZrArt, w: Int, h: Int, top: Int, tick: Int) {
        if (a.warningV.isEmpty()) return
        val colW = a.warningV[0].width; val colH = a.warningV[0].height
        if (colH <= 0) return
        val n = (w - 40) / 38 + 1; val x0 = (w - ((n - 1) * 38 + colW)) / 2
        for (i in 0 until n) {
            var y = top + (i % 2) * (colH / 2) - colH
            while (y < h) { p.bitmap(a.warningV[Math.floorMod(tick / 4 + i, a.warningV.size)], x0 + i * 38, y); y += colH }
        }
    }

    private fun companionOwn(p: Pen, w: Int, h: Int, m: HudModel, fpsText: String?) {
        chevrons(p, w, h)
        p.ownCenter(w / 2, 40, "ZERORANGER", ORANGE, slant = true, bold = true)
        val lines = listOfNotNull(m.lives?.let { "LIVES $it" }, m.bombs?.let { "BOMBS $it" }, m.multiplier?.let { "MULTIPLIER ${it.uppercase()}" }, m.clock?.let { "TIME $it" })
        lines.forEachIndexed { i, t -> p.ownCenter(w / 2, 72 + i * 14, t, PEACH, slant = true) }
        fpsText?.let { p.ownCenter(w / 2, h - 30, it, TEAL, slant = true) }
    }

    // ---- logo and file status card (launcher companion, and the stage companion before the HUD exists) ----

    private const val IDLE_BOX_H = 64; private const val LINE_H = 10; private const val LINE_GAP = 10

    /** Offsets from the box top of the logo and of the status line (null without one), whole pixels, so the logo, or the logo with its line under it, has equal margins above and below in a box [IDLE_BOX_H] high (an odd leftover goes below). */
    fun idleLayout(logoH: Int, hasLine: Boolean): Pair<Int, Int?> {
        val block = logoH + if (hasLine) LINE_GAP + LINE_H else 0
        val top = (IDLE_BOX_H - block) / 2
        return top to if (hasLine) top + logoH + LINE_GAP else null
    }

    private val EDGE_OFFSETS = listOf(-1 to -1, 0 to -1, 1 to -1, -1 to 0, 1 to 0, -1 to 1, 0 to 1, 1 to 1)

    /** The logo straight on the emblem, as the game's title draws it: a 1 px black edge round its opaque pixels (it drawn in black at the 8 neighbour offsets), then the logo itself. */
    private fun edgedLogo(p: Pen, b: Bitmap, x: Int, y: Int) {
        for ((dx, dy) in EDGE_OFFSETS) p.bitmap(b, x + dx, y + dy, K)
        p.bitmap(b, x, y)
    }

    /** [s] centred with the same 1 px black edge. */
    private fun edgedCenter(p: Pen, f: SpriteFace, cx: Int, y: Int, s: String, color: Int) {
        for ((dx, dy) in EDGE_OFFSETS) p.center(f, cx + dx, y + dy, s, K)
        p.center(f, cx, y, s, color)
    }

    /** No box and no corner pieces: the logo (and the file line under it) sit straight on the emblem with a 1 px black edge. */
    fun idleCard(p: Pen, a: ZrArt, w: Int, h: Int, line: String?, footer: String?) {
        val cx = w / 2; val cy = h / 2
        emblem(p, a, cx, cy)
        val y0 = cy - IDLE_BOX_H / 2
        val (logoDy, lineDy) = idleLayout(a.logoSmall.height, line != null)
        edgedLogo(p, a.logoSmall, cx - a.logoSmall.width / 2, y0 + logoDy)
        line?.let { edgedCenter(p, a.white, cx, y0 + lineDy!!, it, PEACH) }
        footer?.let { p.center(a.white, cx, h - 18, it, TEAL) }
    }

    /** The play field of the launcher's ship toy on a canvas of [w] x [h]: the rectangle the ship's centre moves in, inside the frame drawn by [toyCard]. */
    fun toyField(w: Int, h: Int): IntArray = intArrayOf(TOY_PAD + 12, TOY_TOP + 12, w - TOY_PAD - 13, h - TOY_BOTTOM - 13)

    private const val TOY_PAD = 14; private const val TOY_TOP = 58; private const val TOY_BOTTOM = 30

    /** The launcher companion with the ship toy (ADR 0017): logo and file line on top, the ship loose in a text frame, the footer below. Needs the toy ships in [a]. */
    fun toyCard(p: Pen, a: ZrArt, w: Int, h: Int, line: String?, footer: String?, toy: ShipToy) {
        val cx = w / 2
        emblem(p, a, cx, h / 2 + 8)
        p.bitmap(a.logoSmall, cx - a.logoSmall.width / 2, 10)
        line?.let { p.center(a.white, cx, 38, it, PEACH) }
        val x0 = TOY_PAD; val y0 = TOY_TOP; val x1 = w - TOY_PAD - 1; val y1 = h - TOY_BOTTOM - 1
        corners(p, a, x0, y0, x1, y1, false)
        val frames = a.toyShips.getOrNull(toy.ship) ?: a.toyShips[0]
        val b = frames[toy.frame.coerceIn(0, frames.size - 1)]
        p.bitmapRolled(b, Math.round(toy.x) - b.width / 2, Math.round(toy.y) - b.height / 2, toy.tilt, toy.mirror)
        footer?.let { p.center(a.white, cx, h - 18, it, TEAL) }
    }

    // ---- launcher with the game's art ----

    class Menu(val items: List<String>, val selected: Int)

    /** The launcher on the 240x320 main screen after import: logo, emblem, and the actions in the game's own menu frame. [lines] replaces the menu with a message page. */
    fun launcher(p: Pen, a: ZrArt, menu: Menu, lines: List<String>?, okLabel: String?, footer: String) {
        emblem(p, a, 120, 176)
        p.bitmap(a.logoMenu, (240 - a.logoMenu.width) / 2, 36)
        if (lines == null) {
            val n = menu.items.size
            val half = maxOf(72, (menu.items.maxOfOrNull { a.score.width(it) } ?: 0) / 2 + 14).coerceAtMost(118)
            val x0 = 120 - half; val x1 = 120 + half - 1; val y0 = 96; val y1 = y0 + n * 20 + 19
            p.rect(x0 + 4, y0 + 4, x1 - 4, y1 - 4, K)
            corners(p, a, x0, y0, x1, y1, false)
            menu.items.forEachIndexed { i, t ->
                val y = 112 + i * 20; val sel = i == menu.selected
                p.center(a.score, 120, y, t, if (sel) ORANGE else WHITE)
                if (sel) p.bitmap(a.arrow, 120 - a.score.width(t) / 2 - 12, y)
                p.hit(x0, y - 4, x1, y + 15, ZrLayout.ID_ITEM + i)
            }
        } else {
            val wrapped = lines.flatMap { ZrLayout.wrap(it, 196) { s -> a.white.width(s) } }.take(14)
            val x0 = 12; val x1 = 227; val y0 = 96; val y1 = y0 + wrapped.size * 11 + (if (okLabel != null) 34 else 16) + 8
            p.rect(x0 + 4, y0 + 4, x1 - 4, y1 - 4, K)
            corners(p, a, x0, y0, x1, y1, false)
            wrapped.forEachIndexed { i, t -> p.center(a.white, 120, y0 + 12 + i * 11, t, PEACH) }
            if (okLabel != null) {
                val y = y1 - 28
                p.center(a.score, 120, y, okLabel, ORANGE); p.bitmap(a.arrow, 120 - a.score.width(okLabel) / 2 - 12, y)
                p.hit(x0, y - 4, x1, y + 15, ZrLayout.ID_ITEM)
            }
        }
        p.center(a.white, 120, 300, footer, TEAL)
    }

    // ---- Twinport's own style: first run, damaged data, and when the game's art cannot be read ----

    fun chevrons(p: Pen, w: Int, h: Int) {
        for (k in 0..2) {
            val o = 6 + k * 4; val c = if (k == 0) ORANGE else DTEAL
            p.rect(o, o, o, o + 14, c); p.rect(o, o, o + 14, o, c)
            p.rect(w - 1 - o, h - 15 - o, w - 1 - o, h - 1 - o, c); p.rect(w - 15 - o, h - 1 - o, w - 1 - o, h - 1 - o, c)
        }
    }

    private fun ownButton(p: Pen, b: IntArray, text: String, on: Boolean, id: Int) {
        val x0 = b[0]; val y0 = b[1]; val x1 = b[2]; val y1 = b[3]
        if (on) for (y in y0..y1) { val cut = 4 * (y1 - y) / (y1 - y0).coerceAtLeast(1); p.rect(x0 + cut, y, x1 - 4 + cut, y, ORANGE) }
        else { p.hline(x0 + 4, x1, y0, TEAL); p.hline(x0, x1 - 4, y1, TEAL) }
        p.ownCenter((x0 + x1) / 2, (y0 + y1) / 2 - 3, text, if (on) K else PEACH, slant = true)
        p.hit(x0, y0, x1, y1, id)
    }

    /**
     * The 240x320 screen with no game pixels: [heading], [sub], buttons, and [body] lines (peach for the first [bodyPeach], teal after), [footer] in orange.
     * Up to four buttons are spaced like the mockup; more are packed tighter.
     */
    fun ownMenu(p: Pen, heading: String, sub: String, items: List<String>, selected: Int, body: List<String>, bodyPeach: Int, footer: String?) {
        chevrons(p, 240, 320)
        p.ownCenter(120, 44, heading, ORANGE, slant = true, bold = true)
        p.ownCenter(120, 58, sub, TEAL, slant = true)
        val step = if (items.size > 4) 22 else 26; val top = if (items.size > 4) 84 else 96
        items.forEachIndexed { i, t -> ownButton(p, intArrayOf(48, top + i * step, 191, top + i * step + 16), t, i == selected, ZrLayout.ID_ITEM + i) }
        body.forEachIndexed { i, t -> p.ownCenter(120, 196 + i * 11, t, if (i < bodyPeach) PEACH else TEAL) }
        footer?.let { p.ownCenter(120, 290, it, ORANGE) }
    }

    /** A message page in the own style (progress, results, errors): [lines] wrapped to the screen, one OK button when [okLabel] is set. */
    fun ownMessage(p: Pen, heading: String, lines: List<String>, okLabel: String?) {
        chevrons(p, 240, 320)
        p.ownCenter(120, 44, heading, ORANGE, slant = true, bold = true)
        val wrapped = lines.flatMap { ZrLayout.wrap(it.uppercase(), 200) { s -> ZrOwnFont.measure(s) } }.take(12)
        wrapped.forEachIndexed { i, t -> p.ownCenter(120, 80 + i * 12, t, PEACH) }
        if (okLabel != null) ownButton(p, intArrayOf(48, 250, 191, 266), okLabel, true, ZrLayout.ID_ITEM)
    }

    /** The LICENSES page (assets/licenses.txt) on the 240x320 main screen in our own pixels: [LicenseText.ROWS] lines at a time and a controls line at the foot. */
    const val LICENSE_WIDTH = 195
    const val LICENSE_BAR_Y = 292

    fun ownLicenses(p: Pen, lines: List<String>, scroll: Int) {
        chevrons(p, 240, 320)
        p.ownCenter(120, 12, "LICENSES", ORANGE, slant = true, bold = true)
        for (i in 0 until LicenseText.ROWS) lines.getOrNull(scroll + i)?.let { p.own(22, 30 + i * 10, it, PEACH) }
        val more = LicenseText.maxScroll(lines.size)
        if (more > 0) { // a thin scroll bar down the right
            val top = 30; val bottom = 30 + LicenseText.ROWS * 10 - 4; val h = ((bottom - top) * LicenseText.ROWS / lines.size).coerceAtLeast(6)
            p.rect(228, top + (bottom - top - h) * scroll / more, 229, top + (bottom - top - h) * scroll / more + h, TEAL)
        }
        p.ownCenter(120, 300, "UP DOWN: SCROLL   B: BACK", ORANGE)
    }

    /** The first-run instructions on the 320x240 companion, in the own style. */
    fun ownCompanionSteps(p: Pen, w: Int, h: Int) {
        chevrons(p, w, h)
        p.own(28, 28, "BEFORE YOU PLAY", ORANGE, slant = true, bold = true)
        val lines = listOf("1  BUY ZERORANGER ON STEAM", "2  COPY ITS FOLDER, OR A ZIP OF IT,", "   TO DOWNLOAD OR THE SD CARD", "3  TAP IMPORT FOLDER OR IMPORT ZIP",
            "4  EVERY FILE IS CHECKED AS IT COPIES", "", "NEEDED  DATA.WIN  OPTIONS.INI", "        THE MUSIC FILES NEXT TO THEM", "        ABOUT 137 MB IN ALL")
        lines.forEachIndexed { i, t -> p.own(28, 52 + i * 12, t, if (i < 5) PEACH else TEAL) }
        for (y in 196..212) p.rect(28 - (y - 196) / 4, y, 295 - (y - 196) / 4, y, ORANGE)
        p.ownCenter(158, 201, "NO GAME DATA IS INCLUDED IN THIS APP", K)
    }

    /** The launcher companion in the own style: heading and status lines, used when the art is not readable. */
    fun ownCompanionStatus(p: Pen, w: Int, h: Int, line: String?, footer: String?) {
        chevrons(p, w, h)
        p.ownCenter(w / 2, 90, "ZERORANGER", ORANGE, slant = true, bold = true)
        line?.let { p.ownCenter(w / 2, 120, it, PEACH, slant = true) }
        footer?.let { p.ownCenter(w / 2, h - 30, it, TEAL, slant = true) }
    }
}
