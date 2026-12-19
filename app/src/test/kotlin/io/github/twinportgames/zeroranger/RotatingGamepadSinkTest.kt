package io.github.twinportgames.zeroranger

import io.github.twinportgames.core.ControlRotation
import io.github.twinportgames.zeroranger.engine.GamepadSink
import io.github.twinportgames.zeroranger.engine.Pad
import org.junit.Assert.assertEquals
import org.junit.Test

private class Recorder : GamepadSink {
    val events = mutableListOf<String>()
    val axes = FloatArray(4)
    override fun gamepadConnected(slot: Int, name: String?) { events += "connect $slot" }
    override fun gamepadDisconnected(slot: Int) { events += "disconnect $slot" }
    override fun gamepadButton(slot: Int, button: Int, isDown: Boolean) { events += "button $button ${if (isDown) "down" else "up"}" }
    override fun gamepadAxis(slot: Int, axis: Int, value: Float) { if (axis in 0..3) axes[axis] = value; events += "axis $axis $value" }
}

class RotatingGamepadSinkTest {
    private val rec = Recorder()
    private val sink = RotatingGamepadSink(rec).also { it.gamepadConnected(0, "pad"); rec.events.clear() }

    @Test fun offPassesEverythingThrough() {
        sink.gamepadButton(0, Pad.FACE1, true)
        sink.gamepadButton(0, Pad.DPAD_LEFT, true)
        sink.gamepadAxis(0, 0, 0.5f); sink.gamepadAxis(0, 1, -0.5f); sink.gamepadAxis(0, 2, 0.25f)
        assertEquals(listOf("button 0 down", "button 14 down"), rec.events.filter { it.startsWith("button") })
        assertEquals(0.5f, rec.axes[0], 1e-6f); assertEquals(-0.5f, rec.axes[1], 1e-6f); assertEquals(0.25f, rec.axes[2], 1e-6f)
    }

    @Test fun rightTurnMapsFaceButtonsAndDpadByPosition() {
        sink.setRotation(ControlRotation.RIGHT)
        sink.gamepadButton(0, Pad.FACE2, true) // east button is at the bottom now: A
        sink.gamepadButton(0, Pad.DPAD_LEFT, true) // device left is the picture's up
        sink.gamepadButton(0, Pad.SHOULDER_R, true) // not positional
        sink.gamepadButton(0, Pad.START, true)
        assertEquals(listOf("button 0 down", "button 12 down", "button 5 down", "button 9 down"), rec.events)
    }

    @Test fun rightStickPushedDeviceLeftMovesTheShipUp() {
        sink.setRotation(ControlRotation.RIGHT)
        sink.gamepadAxis(0, 2, -1f); sink.gamepadAxis(0, 3, 0f)
        assertEquals(0f, rec.axes[0], 1e-6f)
        assertEquals(-1f, rec.axes[1], 1e-6f)
    }

    @Test fun leftStickAlsoRotates() {
        sink.setRotation(ControlRotation.LEFT)
        sink.gamepadAxis(0, 0, 1f); sink.gamepadAxis(0, 1, 0f) // device right -> game up
        assertEquals(0f, rec.axes[0], 1e-6f)
        assertEquals(-1f, rec.axes[1], 1e-6f)
    }

    @Test fun changingTheModeReleasesHeldButtonsUnderTheOldMapping() {
        sink.setRotation(ControlRotation.RIGHT)
        sink.gamepadButton(0, Pad.FACE2, true) // sent as button 0
        rec.events.clear()
        sink.setRotation(ControlRotation.OFF)
        assertEquals(listOf("button 0 up"), rec.events)
        rec.events.clear()
        sink.gamepadButton(0, Pad.FACE2, false) // the physical release arrives later: nothing sticks, mapped under OFF
        assertEquals(listOf("button 1 up"), rec.events)
    }

    @Test fun changingTheModeResendsTheSticks() {
        sink.gamepadAxis(0, 0, 1f)
        rec.events.clear()
        sink.setRotation(ControlRotation.RIGHT) // device right -> game down
        assertEquals(1f, rec.axes[1], 1e-6f)
        assertEquals(0f, rec.axes[0], 1e-6f)
    }

    @Test fun disconnectForgetsTheSlot() {
        sink.gamepadButton(0, Pad.FACE1, true)
        sink.gamepadDisconnected(0)
        rec.events.clear()
        sink.setRotation(ControlRotation.RIGHT)
        assertEquals(emptyList<String>(), rec.events)
    }
}
