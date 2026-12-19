package io.github.twinportgames.zeroranger

import io.github.twinportgames.zeroranger.engine.ObjectVarProbe

/** The game state the app reads from the running game each few frames (see RunnerHost). Values are looked up by position. */
object ZrProbes {
    /** global.tate_angle: the game's own screen orientation (0, 90, 180 or 270; the Screen settings page cycles it). */
    const val TATE_ANGLE = 0

    val GLOBALS = listOf("tate_angle")
    val OBJECT_VARS = emptyList<ObjectVarProbe>()
    val PRESENCE = emptyList<String>()

    fun tateAngle(globals: DoubleArray): Double = globals.getOrNull(TATE_ANGLE) ?: Double.NaN
}
