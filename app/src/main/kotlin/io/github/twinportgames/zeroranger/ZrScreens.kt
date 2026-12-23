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
    fun companion(p: Pen, art: ZrArt?, w: Int, h: Int, m: HudModel, fpsText: String?) {
        val portrait = h > w; val cx = w / 2
        if (art == null) { companionOwn(p, w, h, m, fpsText); return }
        if (m.hudUp) {
            emblem(p, art, cx, h / 2 + 2)
            p.hline(8, w - 9, 24, DTEAL)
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
            m.bombs?.let { n -> p.text(art.white, 8, 30, "BOMBS", TEAL); p.text(art.score, 50, 28, n.toString(), PEACH) }
            val my = if (portrait) 88 else 64
            m.multiplier?.let { s -> p.center(art.white, cx, my, "MULTIPLIER", PEACH); multiplier(p, art, cx, my + 14, s, m.gauge) }
            // the chosen ship centred on its own row, the owned weapons centred on the row below, then the stage's collectibles
            val shipIcon = m.ship?.let { art.ships.getOrNull(it) }
            val weaponIcons = m.weapons.mapNotNull { art.powerups.getOrNull(it) }
            val ry = my + 62
            if (shipIcon != null) p.bitmap(shipIcon, centredX(cx, shipIcon.width), ry + 2, ORANGE)
            val wy = if (shipIcon != null) ry + 22 else ry
            weaponRowXs(cx, weaponIcons.size).forEachIndexed { i, x -> p.bitmap(weaponIcons[i], x, wy) }
            // the stage's collectibles, in the game's own icons and drawn as its stage-clear screen draws them
            m.collectibles?.let { c ->
                val ty = wy + 28
                c.forEachIndexed { i, taken ->
                    val slot = collectibleSlot(cx, i, c.size, ty)
                    for (layer in ZrLayout.collectibleLayers(taken)) {
                        val b = when (layer.piece) { ZrLayout.SlotPiece.TAKEN -> art.bonus; ZrLayout.SlotPiece.FILL -> art.bonusFill; ZrLayout.SlotPiece.OUTLINE -> art.bonusOutline }
                        p.bitmap(b, slot[0] + (SLOT - b.width) / 2, slot[1] + (SLOT - b.height) / 2, layer.tint)
                    }
                }
            }
        } else {
            idleCard(p, art, w, h, null, null)
        }
        fpsText?.let { p.center(art.white, cx, h - 20, it, TEAL) }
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
