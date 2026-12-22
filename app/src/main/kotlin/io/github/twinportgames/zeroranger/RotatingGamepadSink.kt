package io.github.twinportgames.zeroranger

import io.github.twinportgames.core.ControlRotation
import io.github.twinportgames.zeroranger.engine.GamepadSink
import io.github.twinportgames.zeroranger.engine.Pad

/**
 * Sits between the GamepadRouter and the runner and turns the controller for TATE play (see [ControlRotation]) before
 * Butterscotch sees an event, so the game still reads a real gamepad (ADR 0014). With [rotation] OFF every event passes through
 * unchanged. All methods run on the main thread.
 *
 * The D-pad is remapped by its physical position. Face buttons are not: they pass through exactly as with [ControlRotation.OFF] at every
 * angle, and the player rebinds them in the game's own button-config menu. The two sticks are merged into the game's left stick
 * (ZeroRanger reads only gp_axislh/gp_axislv); the right stick is passed on rotated too. Shoulders, triggers, Start and Select
 * are not positional and pass through.
 */
class RotatingGamepadSink(private val inner: GamepadSink) : GamepadSink {
    var rotation: ControlRotation = ControlRotation.OFF
        private set

    private class SlotState {
        val axes = FloatArray(4)
        /** What the game has been told; a fresh controller starts with every axis at rest. */
        val sent = FloatArray(4)
        val held = BooleanArray(17)
    }
    private val slots = HashMap<Int, SlotState>()
    private fun state(slot: Int) = slots.getOrPut(slot) { SlotState() }

    /**
     * Changes the rotation. Every positional button held under the old mapping is released first (it would otherwise be released
     * under the new mapping and stick), and the sticks are re-sent under the new one. Held buttons must be pressed again.
     */
    fun setRotation(mode: ControlRotation) {
        if (mode == rotation) return
        for ((slot, st) in slots) {
            for (b in st.held.indices) if (st.held[b]) inner.gamepadButton(slot, map(b), false)
            st.held.fill(false)
        }
        rotation = mode
        for ((slot, st) in slots) emitAxes(slot, st)
    }

    private fun map(button: Int): Int = when (button) {
        in Pad.DPAD_UP..Pad.DPAD_RIGHT -> Pad.DPAD_UP + rotation.dpadSlot(button - Pad.DPAD_UP)
        else -> button
    }

    override fun gamepadConnected(slot: Int, name: String?) { slots[slot] = SlotState(); inner.gamepadConnected(slot, name) }

    override fun gamepadDisconnected(slot: Int) { slots.remove(slot); inner.gamepadDisconnected(slot) }

    override fun gamepadButton(slot: Int, button: Int, isDown: Boolean) {
        if (button in 0..16) state(slot).held[button] = isDown
        inner.gamepadButton(slot, map(button), isDown)
    }

    override fun gamepadAxis(slot: Int, axis: Int, value: Float) {
        val st = state(slot)
        if (axis !in 0..3) { inner.gamepadAxis(slot, axis, value); return }
        st.axes[axis] = value
        emitAxes(slot, st)
    }

    private fun emitAxes(slot: Int, st: SlotState) {
        val (lx, ly) = rotation.movement(st.axes[0], st.axes[1], st.axes[2], st.axes[3])
        val (rx, ry) = if (rotation == ControlRotation.OFF) st.axes[2] to st.axes[3] else rotation.rotate(st.axes[2], st.axes[3])
        send(slot, st, 0, lx); send(slot, st, 1, ly); send(slot, st, 2, rx); send(slot, st, 3, ry)
    }

    private fun send(slot: Int, st: SlotState, axis: Int, value: Float) {
        val v = value + 0f // turns -0.0 into 0.0
        if (st.sent[axis] == v) return
        st.sent[axis] = v
        inner.gamepadAxis(slot, axis, v)
    }
}
