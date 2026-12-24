package io.github.twinportgames.zeroranger

import io.github.twinportgames.zeroranger.engine.RunnerSnapshot
import org.junit.Assert.*
import org.junit.Test

/**
 * The companion in a boss phase, fed as the app is fed: a [RunnerSnapshot] laid out by [ZrProbes]' own lists. The game state is the one seen on the
 * Duo (Green Orange, a stage boss): controller_boss exists and draws "TIME" and global.timer as three digits, and controller_hud has slid the
 * multiplier off the screen (multiplier_mode below 0, multiplier_change at 80).
 */
class BossPhaseHudTest {
    private fun snapshot(
        globals: Map<String, Double>, hudVars: Map<String, Double> = emptyMap(), bossVars: Map<String, Double> = emptyMap(), boss: Boolean = false, lives: Double = 3.0,
    ): RunnerSnapshot {
        val g = DoubleArray(ZrProbes.GLOBALS.size) { Double.NaN }
        for ((k, v) in globals) { val i = ZrProbes.GLOBALS.indexOf(k); assertTrue("global $k is probed", i >= 0); g[i] = v }
        val o = DoubleArray(ZrProbes.OBJECT_VARS.size) { Double.NaN }
        for ((obj, vars) in listOf("controller_hud" to hudVars, "controller_boss" to bossVars)) for ((k, v) in vars) {
            val i = ZrProbes.OBJECT_VARS.indexOfFirst { it.objectName == obj && it.variableName == k }; assertTrue("$obj.$k is probed", i >= 0); o[i] = v
        }
        val p = IntArray(ZrProbes.PRESENCE.size)
        p[ZrProbes.PRESENCE.indexOf("controller_hud")] = 1
        if (boss) { val i = ZrProbes.PRESENCE.indexOf("controller_boss"); assertTrue("controller_boss presence is probed", i >= 0); p[i] = 1 }
        return RunnerSnapshot(globals = g, arrays = doubleArrayOf(lives, 1.0), objectVars = o, presence = p)
    }

    private val stage = mapOf("entry_one" to 1.0, "dreaming" to 0.0, "determination" to 0.0, "multiplier_one" to 35.0, "difficulty" to 0.0, "timer_wave_goal" to 0.0, "timer_wave" to 0.0, "timer_wave_frames" to 0.0)
    private fun boss(timer: Double, bossMode: Double = 0.0, difficulty: Double = 0.0, change: Double = 80.0, hudMode: Double = -1.0) = ZrProbes.hud(snapshot(
        stage + mapOf("timer" to timer, "difficulty" to difficulty), mapOf("multiplier_mode" to hudMode, "multiplier_change" to change), mapOf("mode" to bossMode), boss = true,
    ))!!

    @Test fun bossTimeShowsAsTheBossHudDrawsIt() {
        assertEquals("073", boss(73.0).clock)
        assertEquals("120", boss(120.0).clock)
        assertEquals("007", boss(7.0).clock)
        assertEquals("out of time stays at zero (max(global.timer, 0))", "000", boss(-2.0).clock)
        assertEquals("harder modes too (difficulty at or above 0)", "070", boss(70.0, difficulty = 1.0).clock)
    }

    @Test fun bossTimeFollowsTheGamesOwnGate() {
        assertNull("controller_boss.mode 1 draws no TIME", boss(73.0, bossMode = 1.0).clock)
        assertNull("White Vanilla bosses draw no boss TIME (its wave clock has no goal here)", boss(73.0, difficulty = -1.0).clock)
        assertNull("no boss, no TIME", ZrProbes.hud(snapshot(stage + mapOf("timer" to 73.0), mapOf("multiplier_mode" to 1.0, "multiplier_change" to 0.0)))!!.clock)
        assertNull("timer unreadable", boss(Double.NaN).clock)
    }

    @Test fun whiteVanillaWaveClockIsUntouched() {
        val v = ZrProbes.hud(snapshot(stage + mapOf("difficulty" to -1.0, "timer_wave_goal" to 1800.0, "timer_wave" to 42.0, "timer_wave_frames" to 10.0, "timer" to 73.0), mapOf("multiplier_mode" to 1.0, "multiplier_change" to 0.0)))!!
        assertEquals("0:42.17", v.clock)
    }

    @Test fun multiplierLeavesWhenTheGameSlidesItOff() {
        // controller_hud_Draw_0 calls draw_multiplier only while multiplier_mode is not 0 and multiplier_change is below 80
        assertNull("boss: slid off", boss(73.0).multiplier)
        assertEquals("still sliding out", "x4.5", boss(73.0, change = 40.0).multiplier)
        assertNull("multiplier_mode 0", boss(73.0, change = 0.0, hudMode = 0.0).multiplier)
        assertNull("no stale gauge either", boss(73.0).gauge)
    }

    @Test fun multiplierShowsInAStageAndWhenTheGateIsUnreadable() {
        val inStage = ZrProbes.hud(snapshot(stage + mapOf("juice_one" to 100.0), mapOf("multiplier_mode" to 1.0, "multiplier_change" to 0.0)))!!
        assertEquals("x4.5", inStage.multiplier); assertNotNull(inStage.gauge)
        assertEquals("x4.5", ZrProbes.hud(snapshot(stage))!!.multiplier)
    }

    @Test fun livesStayLiveInTheBoss() {
        assertEquals(2, ZrProbes.hud(snapshot(stage + mapOf("timer" to 70.0), mapOf("multiplier_mode" to -1.0, "multiplier_change" to 80.0), mapOf("mode" to 0.0), boss = true, lives = 2.0))!!.lives)
    }
}
