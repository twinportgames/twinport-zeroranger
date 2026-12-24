package io.github.twinportgames.zeroranger

import android.graphics.Bitmap
import android.graphics.Canvas
import io.github.twinportgames.zeroranger.engine.RunnerSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * rc8 on the Duo: the WARNING columns came up at the start of a stage, stayed for the whole stage, hid the multiplier and kept the "... HAS BEEN BANISHED"
 * lines from showing. Each stage's warning_text_* object is in the room from the start, invisible (visible = 0, phase 0) until the scroll reaches it;
 * the companion took "the object exists" for "the game is drawing it".
 */
class WarningStuckTest {
    private val nan = Double.NaN

    @Test fun theFlashObjectsAreReadOnlyWhileTheGameDrawsThem() {
        val flashObjects = ZrFlashes.MINI + ZrFlashes.WARNINGS
        val vars = ZrProbes.OBJECT_VARS.filter { it.objectName in flashObjects }
        val strings = ZrProbes.STRINGS.filter { it.objectName in flashObjects }
        assertEquals(2, vars.size); assertEquals(3, strings.size)
        assertTrue("an invisible instance draws nothing: its phase must not be read", vars.all { it.visibleOnly })
        assertTrue(strings.all { it.visibleOnly })
        // everything else keeps reading the first instance, visible or not
        assertTrue(ZrProbes.OBJECT_VARS.filter { it.objectName !in flashObjects }.none { it.visibleOnly })
        assertTrue(ZrProbes.STRINGS.filter { it.objectName !in flashObjects }.none { it.visibleOnly })
    }

    /** A snapshot of normal stage play: the HUD is up and the stage's warning object waits unseen, so its probes answer "no value". */
    private fun stage(warningPhase: Double = nan, miniPhase: Double = nan, after: Boolean = false, a: String? = null, b: String? = null, name: String? = null): RunnerSnapshot {
        val o = DoubleArray(ZrProbes.OBJECT_VARS.size) { nan }
        o[ZrProbes.OBJECT_VARS.indexOfFirst { it.objectName == ZrFlashes.MINI[0] }] = miniPhase
        o[ZrProbes.OBJECT_VARS.indexOfFirst { it.objectName == ZrFlashes.WARNINGS[0] }] = warningPhase
        val s = arrayOfNulls<String>(ZrProbes.STRINGS.size)
        s[ZrProbes.STRINGS.indexOfFirst { it.objectName == ZrFlashes.WARNINGS[0] }] = name
        val ai = ZrProbes.STRINGS.indexOfFirst { it.objectName == ZrFlashes.AFTER }; s[ai] = a; s[ai + 1] = b
        val p = IntArray(ZrProbes.PRESENCE.size); p[ZrProbes.PRESENCE.indexOf("controller_hud")] = 1
        if (after) p[ZrProbes.PRESENCE.indexOf(ZrFlashes.AFTER)] = 1
        return RunnerSnapshot(objectVars = o, presence = p, strings = s.toList())
    }

    @Test fun noFlashDuringNormalPlayWhileTheWarningObjectWaitsUnseen() {
        assertNull(ZrProbes.flash(stage()))
    }

    @Test fun banishedShowsAfterAMiniBossWhileTheStagesWarningStillWaits() {
        assertEquals(ZrFlash.Banner("ARC ADDER HAS BEEN BANISHED", ""), ZrProbes.flash(stage(after = true, a = "ARC ADDER HAS BEEN BANISHED", b = "")))
    }

    @Test fun warningShowsOnlyForThePhasesTheGameShowsIt() {
        assertEquals(ZrFlash.Columns, ZrProbes.flash(stage(warningPhase = 0.0)))  // made visible: the columns start
        assertEquals(ZrFlash.Columns, ZrProbes.flash(stage(warningPhase = 2.0)))
        assertEquals(ZrFlash.Warning("CATASTROPHE"), ZrProbes.flash(stage(warningPhase = 3.0, name = "CATASTROPHE")))
        assertEquals(ZrFlash.Warning("CATASTROPHE"), ZrProbes.flash(stage(warningPhase = 4.0, name = "CATASTROPHE")))
        // phase 5: the band slides off the screen (Step_0: text_slide += 10) and the boss arrives; some warning objects are never destroyed after it
        assertNull(ZrProbes.flash(stage(warningPhase = 5.0, name = "CATASTROPHE")))
        assertNull(ZrProbes.flash(stage(warningPhase = 6.0)))
    }

    @Test fun aWarningThatIsOverDoesNotBlockLaterFlashes() {
        assertEquals(ZrFlash.Banner("A", "B"), ZrProbes.flash(stage(warningPhase = 5.0, after = true, a = "A", b = "B")))
        assertEquals(ZrFlash.Alert("", ""), ZrProbes.flash(stage(warningPhase = 5.0, miniPhase = 3.0)))
    }

    // ---- the multiplier under a WARNING follows the game's own HUD, not the flash ----

    private class Rec : Pen(Canvas(), ArrayList()) {
        val blits = ArrayList<Bitmap>()
        override fun rect(x0: Int, y0: Int, x1: Int, y1: Int, color: Int) {}
        override fun bitmap(b: Bitmap, x: Int, y: Int, tint: Int?) { blits += b }
    }
    private fun bmp(): Bitmap {
        val u = Class.forName("sun.misc.Unsafe"); val f = u.getDeclaredField("theUnsafe"); f.isAccessible = true
        return u.getMethod("allocateInstance", Class::class.java).invoke(f.get(null), Bitmap::class.java) as Bitmap
    }
    private val face = SpriteFace(mapOf('A' to bmp()), 4, 8)
    private val four = List(4) { bmp() }
    private val art = ZrArt(
        face, face, List(10) { bmp() }, bmp(), bmp(), bmp(), List(6) { bmp() }, List(7) { bmp() }, four, four, bmp(), bmp(), bmp(), bmp(), bmp(), bmp(), bmp(), bmp(),
        alert = List(7) { bmp() }, warning = List(7) { bmp() }, warningV = List(7) { bmp() }, big = face, tall = face, note = bmp(), bossBar = bmp(), bossBar2 = bmp(),
    )
    private fun digitsDrawn(multiplier: String?, flash: ZrFlash?): Boolean {
        val r = Rec(); ZrScreens.companion(r, art, 320, 240, HudModel(hudUp = true, lives = 3, multiplier = multiplier, ship = 0, flash = flash), null, 0)
        return r.blits.any { it in art.digits }
    }

    @Test fun multiplierUnderAWarningIsShownExactlyWhenTheGamesHudShowsIt() {
        // the game takes its multiplier off itself when the warning starts (set_multiplier_mode(3)); until its HUD has, the companion keeps it too
        assertTrue(digitsDrawn("x3.5", ZrFlash.Columns)); assertTrue(digitsDrawn("x3.5", ZrFlash.Warning("A")))
        assertFalse(digitsDrawn(null, ZrFlash.Columns)); assertFalse(digitsDrawn(null, ZrFlash.Warning("A")))
        assertTrue(digitsDrawn("x3.5", null))
    }
}
