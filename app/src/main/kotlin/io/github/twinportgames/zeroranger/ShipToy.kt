package io.github.twinportgames.zeroranger

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sign

/**
 * The launcher's ship toy (ADR 0017): the player's ship on the companion screen. Grab it and drag, flick it and it glides, banks
 * and spins with momentum, bouncing off the field's edges. Pure logic in canvas pixels, no Android, no art, no clock of its own:
 * the caller feeds [update] the elapsed time and the pointer events. It never reads or writes game state and shows no hints.
 */
class ShipToy(val shipCount: Int) {
    var x = 0f; private set
    var y = 0f; private set
    var vx = 0f; private set
    var vy = 0f; private set
    /** The turn about the ship's own vertical axis, in radians; spins freely after a flick and then settles upright. */
    var spin = 0f; private set
    var spinV = 0f; private set
    /** Bank from the sideways speed, -1 (full left) to 1 (full right); eases back to 0 once the ship stops. */
    var bank = 0f; private set
    var grabbed = false; private set
    var ship = 0; private set

    private var minX = 0f; private var minY = 0f; private var maxX = 0f; private var maxY = 0f
    private var offX = 0f; private var offY = 0f
    private var downX = 0f; private var downY = 0f; private var downT = 0L
    private var lastX = 0f; private var lastY = 0f; private var lastT = 0L
    private var travel = 0f

    /** The rectangle the ship's centre may move in. The first call puts the ship in the middle; later ones keep it inside. */
    fun setField(x0: Int, y0: Int, x1: Int, y1: Int) {
        val first = minX == maxX && minY == maxY
        minX = x0.toFloat(); minY = y0.toFloat(); maxX = x1.toFloat(); maxY = y1.toFloat()
        if (first) { x = (minX + maxX) / 2; y = (minY + maxY) / 2 } else { x = x.coerceIn(minX, maxX); y = y.coerceIn(minY, maxY) }
    }

    /** True while anything is still moving, so the view knows whether to keep animating. */
    val moving get() = grabbed || abs(vx) > STOP_V || abs(vy) > STOP_V || abs(spinV) > STOP_SPIN || abs(spin - settleTarget()) > 0.02f

    private fun settleTarget(): Float = (spin / TURN).roundToInt() * TURN

    /** The ship's roll about its own vertical axis in radians, positive to the right: the free spin plus the bank toward the direction of travel. */
    val roll get() = spin + bank * BANK_ROLL

    /** The sprite's roll in radians, clockwise positive: toward the direction of sideways travel (right leans right, left leans left), level at rest. */
    val tilt get() = bank * MAX_TILT

    private val rolled get() = rollFor(roll)

    /** Index into the ship's roll frames: 0 is upright (the game's frame 10), [LEAN_STEPS] the back (the game's frame 0). */
    val frame get() = rolled.frame

    /** True when the frame is drawn flipped left to right: the ship rolled to its right. The game draws that half of its turn as the mirror of the left half. */
    val mirror get() = rolled.mirror

    fun hit(px: Int, py: Int) = hypot(px - x, py - y) <= GRAB_R

    // ---- pointer ----

    /** A finger went down. Returns true when it grabbed the ship. */
    fun down(px: Int, py: Int, tMs: Long): Boolean {
        if (!hit(px, py)) return false
        grabbed = true; offX = x - px; offY = y - py
        downX = px.toFloat(); downY = py.toFloat(); downT = tMs
        lastX = downX; lastY = downY; lastT = tMs; travel = 0f
        vx = 0f; vy = 0f; spinV = 0f
        return true
    }

    fun move(px: Int, py: Int, tMs: Long) {
        if (!grabbed) return
        val dt = (tMs - lastT).coerceAtLeast(1L)
        val ix = (px - lastX) / dt * 1000f; val iy = (py - lastY) / dt * 1000f
        vx = vx * 0.4f + ix * 0.6f; vy = vy * 0.4f + iy * 0.6f
        travel = maxOf(travel, hypot(px - downX, py - downY))
        lastX = px.toFloat(); lastY = py.toFloat(); lastT = tMs
        x = (px + offX).coerceIn(minX, maxX); y = (py + offY).coerceIn(minY, maxY)
    }

    /** The finger lifted. Returns true when it was a tap that swapped the ship. */
    fun up(tMs: Long): Boolean {
        if (!grabbed) return false
        grabbed = false
        if (travel <= TAP_SLOP && tMs - downT <= TAP_MS) {
            vx = 0f; vy = 0f
            if (shipCount > 1) { ship = (ship + 1) % shipCount; spinV = SWAP_SPIN; return true }
            return false
        }
        if (tMs - lastT > HOLD_MS) { vx = 0f; vy = 0f; return false }   // held still before letting go: no flick
        val sp = hypot(vx, vy)
        if (sp > MAX_V) { vx *= MAX_V / sp; vy *= MAX_V / sp }
        val s = hypot(vx, vy)
        if (s > SPIN_MIN_V) spinV = (if (vx != 0f) sign(vx) else 1f) * s * SPIN_PER_V
        return false
    }

    // ---- time ----

    fun update(dtMs: Int) {
        val dt = dtMs.coerceIn(0, 100) / 1000f
        if (dt == 0f) return
        if (grabbed) {          // the bank follows the finger's sideways speed while held
            bank += (( vx / BANK_V).coerceIn(-1f, 1f) - bank) * minOf(1f, BANK_RATE * dt)
            return
        }
        x += vx * dt; y += vy * dt
        if (x < minX) { x = minX; vx = abs(vx) * BOUNCE; spinV += SPIN_KICK * sign(vy) }
        if (x > maxX) { x = maxX; vx = -abs(vx) * BOUNCE; spinV -= SPIN_KICK * sign(vy) }
        if (y < minY) { y = minY; vy = abs(vy) * BOUNCE }
        if (y > maxY) { y = maxY; vy = -abs(vy) * BOUNCE }
        val drag = exp(-DRAG * dt)
        vx *= drag; vy *= drag
        if (abs(vx) < STOP_V && abs(vy) < STOP_V) { vx = 0f; vy = 0f }
        spin += spinV * dt
        spinV *= exp(-SPIN_DRAG * dt)
        if (abs(spinV) < STOP_SPIN) {            // slow enough: ease to the nearest upright turn
            spinV = 0f
            spin += (settleTarget() - spin) * minOf(1f, SETTLE_RATE * dt)
            if (abs(spin - settleTarget()) < 0.02f) spin = settleTarget()
        }
        bank += ((vx / BANK_V).coerceIn(-1f, 1f) - bank) * minOf(1f, BANK_RATE * dt)
    }

    /** Selects a ship (clamped), for the view restoring the last choice. */
    fun select(i: Int) { ship = i.coerceIn(0, maxOf(0, shipCount - 1)) }

    /** One roll frame: [frame] steps from upright (0 to [LEAN_STEPS]) and whether to draw it [mirror]ed. */
    data class Roll(val frame: Int, val mirror: Boolean)

    companion object {
        /** Maps a roll angle (radians, positive to the right, a full turn is [TURN]) onto the game's 20-frame turn cycle, which runs upright, edge-on, back, edge-on, upright; its second half is the mirror of its first. */
        fun rollFor(angle: Float): Roll {
            val k = Math.floorMod((angle / TURN * ROLL_CYCLE).roundToInt(), ROLL_CYCLE)
            return Roll(minOf(k, ROLL_CYCLE - k), k in 1 until ROLL_CYCLE / 2)
        }

        const val ROLL_CYCLE = 20
        const val TURN = (2 * PI).toFloat()
        const val LEAN_STEPS = 10
        const val GRAB_R = 22f
        const val TAP_SLOP = 5f
        const val TAP_MS = 350L
        const val HOLD_MS = 100L
        const val MAX_V = 520f
        const val SPIN_MIN_V = 90f
        const val SPIN_PER_V = 0.045f
        const val SPIN_KICK = 3f
        const val SWAP_SPIN = 14f
        const val BANK_V = 260f
        const val BANK_RATE = 9f
        const val MAX_TILT = 0.5f
        const val BANK_ROLL = 0.9f
        const val DRAG = 1.1f
        const val SPIN_DRAG = 1.6f
        const val BOUNCE = 0.72f
        const val STOP_V = 4f
        const val STOP_SPIN = 0.6f
        const val SETTLE_RATE = 7f
    }
}
