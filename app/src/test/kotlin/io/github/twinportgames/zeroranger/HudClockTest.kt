package io.github.twinportgames.zeroranger

import org.junit.Assert.*
import org.junit.Test

/** The wave clock as controller_hud_Draw_0 draws it (White Vanilla only: global.difficulty below 0 and global.timer_wave_goal above 0). */
class HudClockTest {
    private fun clock(goal: Double, secs: Double, frames: Double, mode: Double = 1.0, difficulty: Double = -1.0) =
        ZrHud.read(true, 1.0, 0.0, 0.0, 2.0, Double.NaN, 0.0, goal, secs, frames, multiplierMode = mode, difficulty = difficulty)?.clock

    @Test fun timedWaveShowsTheClockCountingUp() {
        assertEquals("0:42.17", clock(1800.0, 42.0, 10.0))
        assertEquals("1:05.00", clock(7200.0, 65.0, 0.0))
    }

    @Test fun clockStaysUpWhenTheWaveClockStops() {
        // vanilla_wave_end and the bosses set timer_wave_active to 0; the HUD keeps drawing the stopped time
        assertTrue(ZrHud.clockShown(1800.0, -1.0))
        assertEquals("0:42.17", clock(1800.0, 42.0, 10.0, mode = 0.0))
    }

    @Test fun miniBossModeShowsTheTimeLeft() {
        // multiplier_mode 2 or -2: the HUD counts down from the goal
        assertEquals("0:29.98", clock(1800.0, 0.0, 0.0, mode = 2.0))
        assertEquals("0:19.50", clock(1800.0, 10.0, 29.0, mode = -2.0))
        assertEquals("0:17.48", clock(1110.0, 1.0, 0.0, mode = 2.0))
        assertEquals("1:59.98", clock(7200.0, 0.0, 0.0, mode = 2.0))
        assertEquals("out of time", "0:00.00", clock(600.0, 10.0, 59.0, mode = 2.0))
    }

    @Test fun noClockWithoutAGoalOrOutsideWhiteVanilla() {
        assertNull(clock(0.0, 42.0, 10.0))
        assertNull("Green Orange", clock(1800.0, 42.0, 10.0, difficulty = 0.0))
        assertNull(clock(1800.0, 42.0, 10.0, difficulty = 1.0))
        assertEquals("difficulty probe unavailable", "0:42.17", clock(1800.0, 42.0, 10.0, difficulty = Double.NaN))
        assertEquals("mode probe unavailable", "0:42.17", clock(1800.0, 42.0, 10.0, mode = Double.NaN))
    }

    @Test fun probesReadTheGlobalsTheHudTests() {
        assertTrue("difficulty" in ZrProbes.GLOBALS)
        val g = DoubleArray(ZrProbes.GLOBALS.size)
        fun set(name: String, v: Double) { g[ZrProbes.GLOBALS.indexOf(name)] = v }
        set("timer_wave_goal", 1800.0); set("timer_wave", 12.0); set("timer_wave_frames", 10.0); set("difficulty", -1.0); set("entry_one", 1.0)
        val s = io.github.twinportgames.zeroranger.engine.RunnerSnapshot(globals = g, objectVars = doubleArrayOf(2.0), presence = intArrayOf(1))
        assertEquals("0:17.82", ZrProbes.hud(s)?.clock)
    }
}
