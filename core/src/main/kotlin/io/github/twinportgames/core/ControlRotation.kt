package io.github.twinportgames.core

/**
 * The TATE controls setting: how the physical controller is turned to suit a game that is drawn sideways (the TATE input profile,
 * docs/candidates.md in the Twinport core repo). Engine-agnostic: no Android and no runner types, so core can absorb it as it is.
 *
 * The names describe the **device**, not the picture: [RIGHT] means the player has turned the handheld clockwise (right-hand
 * controls along the bottom edge: the left thumb takes the right stick, the right thumb the face buttons). [LEFT] is the
 * counter-clockwise turn. The game's picture is drawn turned the opposite way so it reads upright.
 *
 * Screen coordinates: x grows to the right, y grows downwards. All functions map a **physical** input (what the controller
 * reports) to the **game** input (what the game should see when the picture is upright).
 */
enum class ControlRotation(val label: String) {
    OFF("Off"), LEFT("Rotate left"), RIGHT("Rotate right");

    fun next(): ControlRotation = entries[(ordinal + 1) % entries.size]

    /** Maps a physical direction (x, y) to the game's. RIGHT: up becomes right (clockwise turn of the device). */
    fun rotate(x: Float, y: Float): Pair<Float, Float> = when (this) {
        OFF -> x to y
        RIGHT -> -y to x
        LEFT -> y to -x
    }

    /** The same turn for the four cardinal positions. Slots: 0 = south, 1 = east, 2 = west, 3 = north (A, B, X, Y of an Xbox pad). */
    fun faceSlot(physical: Int): Int = cardinalSlot(physical, FACE)

    /** D-pad slots: 0 = up, 1 = down, 2 = left, 3 = right. */
    fun dpadSlot(physical: Int): Int = cardinalSlot(physical, DPAD)

    private fun cardinalSlot(physical: Int, table: Array<IntArray>): Int {
        if (this == OFF || physical !in table.indices) return physical
        val (x, y) = table[physical]
        val (rx, ry) = rotate(x.toFloat(), y.toFloat())
        val rotated = table.indexOfFirst { it[0] == rx.toInt() && it[1] == ry.toInt() }
        return if (rotated >= 0) rotated else physical
    }

    /**
     * The movement stick the game reads. Held sideways the left thumb works the physical right stick, so both sticks are turned
     * and the one pushed further wins; a game that only reads its left stick then still moves.
     */
    fun movement(lx: Float, ly: Float, rx: Float, ry: Float): Pair<Float, Float> {
        if (this == OFF) return lx to ly
        val l = rotate(lx, ly); val r = rotate(rx, ry)
        return if (r.first * r.first + r.second * r.second > l.first * l.first + l.second * l.second) r else l
    }

    companion object {
        private val FACE = arrayOf(intArrayOf(0, 1), intArrayOf(1, 0), intArrayOf(-1, 0), intArrayOf(0, -1))
        private val DPAD = arrayOf(intArrayOf(0, -1), intArrayOf(0, 1), intArrayOf(-1, 0), intArrayOf(1, 0))

        fun parse(s: String?) = entries.firstOrNull { it.name == s } ?: OFF

        /**
         * The rotation that matches a game screen turned by [angleDegrees] (GameMaker draws a positive angle counter-clockwise).
         * A picture turned 90 degrees counter-clockwise is read by turning the device clockwise, so 90 is [RIGHT] and 270 is [LEFT].
         * 0 and 180 (upside down) give [OFF]; so does anything that is not a quarter turn.
         */
        fun forGameAngle(angleDegrees: Double): ControlRotation {
            if (angleDegrees.isNaN()) return OFF
            return when (((Math.round(angleDegrees) % 360 + 360) % 360).toInt()) {
                90 -> RIGHT
                270 -> LEFT
                else -> OFF
            }
        }
    }
}
