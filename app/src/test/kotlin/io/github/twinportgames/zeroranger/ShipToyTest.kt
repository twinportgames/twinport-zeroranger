package io.github.twinportgames.zeroranger

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShipToyTest {
    private fun toy(ships: Int = 2, right: Int = 220) = ShipToy(ships).also { it.setField(20, 60, right, 260) }
    private fun run(t: ShipToy, ms: Int) { repeat(ms / 16) { t.update(16) } }

    @Test fun startsCentredAndUpright() {
        val t = toy()
        assertEquals(120f, t.x, 0.01f); assertEquals(160f, t.y, 0.01f)
        assertEquals(0, t.frame); assertFalse(t.moving)
    }

    @Test fun missingTheShipGrabsNothing() {
        val t = toy()
        assertFalse(t.down(30, 70, 0)); assertFalse(t.grabbed)
    }

    @Test fun dragFollowsTheFingerWithTheGrabOffset() {
        val t = toy()
        assertTrue(t.down(125, 160, 0))
        t.move(145, 190, 50)
        assertEquals(140f, t.x, 0.01f); assertEquals(190f, t.y, 0.01f)
    }

    @Test fun dragStaysInsideTheField() {
        val t = toy()
        t.down(120, 160, 0); t.move(900, -900, 50)
        assertEquals(220f, t.x, 0.01f); assertEquals(60f, t.y, 0.01f)
    }

    private fun flickRight(t: ShipToy) {
        val c = t.x.toInt()
        t.down(c, 160, 0); t.move(c + 20, 160, 20); t.move(c + 50, 160, 40); t.move(c + 80, 160, 60); t.up(65)
    }

    @Test fun flickGlidesThenStops() {
        val t = toy(right = 2000); flickRight(t)
        assertTrue(t.vx > 100f)
        val x0 = t.x
        run(t, 200); assertTrue(t.x > x0)
        run(t, 8000)
        assertFalse(t.moving); assertEquals(0f, t.vx, 0.001f)
    }

    @Test fun flickSpinsAndSettlesUpright() {
        val t = toy(right = 2000); flickRight(t)
        assertTrue(t.spinV > 1f)
        run(t, 200); assertTrue("spinning shows a narrowed frame at some point", (0..60).any { run(t, 16); t.frame > 0 })
        run(t, 10000)
        assertEquals(0, t.frame); assertEquals(0f, t.spinV, 0.001f)
        val rem = Math.abs(t.spin % ShipToy.TURN)
        assertTrue(rem < 0.03f || ShipToy.TURN - rem < 0.03f)
    }

    @Test fun bouncesOffTheEdgeAndLosesSpeed() {
        val t = toy(); flickRight(t)
        var hit = false
        repeat(200) { val before = t.vx; t.update(16); if (before > 0f && t.vx < 0f) { hit = true; assertTrue(-t.vx < before) } }
        assertTrue(hit); assertTrue(t.x <= 220f)
    }

    @Test fun bankFollowsSidewaysSpeedAndNarrowsTheFrame() {
        val t = toy(right = 2000); flickRight(t)
        t.update(16); run(t, 80)
        assertTrue(t.bank > 0.2f)
        val r = toy(right = 2000); val c = r.x.toInt(); r.down(c, 160, 0); r.move(c - 20, 160, 20); r.move(c - 60, 160, 40); r.up(45); run(r, 80)
        assertTrue(r.bank < -0.2f)
    }

    // ---- roll frames: the game's 20-frame turn cycle, frame 10 upright, 5 edge-on, 0 back; frame 20-n is the mirror of n ----

    @Test fun rollIsUprightAtRestAndCentred() {
        assertEquals(ShipToy.Roll(0, false), ShipToy.rollFor(0f))
        assertEquals(ShipToy.Roll(0, false), ShipToy.rollFor(0.04f)); assertEquals(ShipToy.Roll(0, false), ShipToy.rollFor(-0.04f))
    }

    @Test fun rollRightAndLeftAreMirrorImages() {
        for (a in listOf(0.3f, 0.6f, 1.0f, 1.4f)) {
            val r = ShipToy.rollFor(a); val l = ShipToy.rollFor(-a)
            assertEquals("same depth at $a", r.frame, l.frame)
            assertTrue("right shows the mirrored art at $a", r.mirror); assertFalse("left shows the unmirrored art at $a", l.mirror)
        }
    }

    @Test fun rollGoesAllTheWayRoundBothWays() {
        val half = ShipToy.TURN / 2
        assertEquals(ShipToy.Roll(ShipToy.LEAN_STEPS, false), ShipToy.rollFor(half)); assertEquals(ShipToy.Roll(ShipToy.LEAN_STEPS, false), ShipToy.rollFor(-half))
        assertEquals(ShipToy.Roll(0, false), ShipToy.rollFor(ShipToy.TURN)); assertEquals(ShipToy.Roll(0, false), ShipToy.rollFor(-ShipToy.TURN))
        val up = (1..19).map { ShipToy.rollFor(it * ShipToy.TURN / 20) }; val down = (1..19).map { ShipToy.rollFor(-it * ShipToy.TURN / 20) }
        assertEquals(up.map { it.frame }, down.map { it.frame })
        up.zip(down).forEach { (u, d) -> if (u.frame != ShipToy.LEAN_STEPS) assertTrue(u.mirror != d.mirror) }
        assertTrue("turning right passes edge-on then comes out unmirrored", up.last().frame == 1 && !up.last().mirror)
    }

    @Test fun movingLeftAndRightGiveOppositeRollFrames() {
        fun settled(dir: Int): ShipToy {
            val t = toy(right = 2000); val c = t.x.toInt()
            t.down(c, 160, 0); for (i in 1..4) t.move(c + dir * i * 20, 160, i * 20L)
            repeat(30) { t.update(16) }
            return t
        }
        val r = settled(1); val l = settled(-1)
        assertTrue("right drag mirrors", r.mirror); assertFalse("left drag does not", l.mirror)
        assertTrue(r.frame > 0); assertEquals(r.frame, l.frame)
    }

    @Test fun rollIsCentredAgainOnceStill() {
        val t = toy(right = 2000); flickRight(t); run(t, 12000)
        assertEquals(0, t.frame); assertFalse(t.mirror)
    }

    @Test fun flickSpinDirectionFollowsTheFlick() {
        fun firstFrames(dir: Int): List<ShipToy.Roll> {
            val t = toy(right = 4000); val c = t.x.toInt()
            t.down(c, 160, 0); for (i in 1..3) t.move(c + dir * i * 30, 160, i * 20L); t.up(65)
            return (0 until 12).map { t.update(16); ShipToy.Roll(t.frame, t.mirror) }
        }
        val r = firstFrames(1); val l = firstFrames(-1)
        assertTrue(r.first { it.frame > 0 }.mirror); assertFalse(l.first { it.frame > 0 }.mirror)
        assertEquals(r.map { it.frame }, l.map { it.frame })
    }

    @Test fun tapSwapsTheShip() {
        val t = toy()
        t.down(120, 160, 0); assertTrue(t.up(120))
        assertEquals(1, t.ship)
        t.down(120, 160, 1000); assertTrue(t.up(1100))
        assertEquals(0, t.ship)
    }

    @Test fun tapDoesNothingWithOneShip() {
        val t = toy(1)
        t.down(120, 160, 0); assertFalse(t.up(100)); assertEquals(0, t.ship)
    }

    @Test fun holdingStillBeforeReleaseGivesNoFlick() {
        val t = toy()
        t.down(120, 160, 0); t.move(160, 160, 20); t.move(200, 160, 40); t.up(400)
        assertEquals(0f, t.vx, 0.001f)
    }

    @Test fun speedIsCapped() {
        val t = toy()
        t.down(120, 160, 0); t.move(130, 160, 1); t.move(220, 160, 2); t.up(3)
        assertTrue(Math.hypot(t.vx.toDouble(), t.vy.toDouble()) <= ShipToy.MAX_V + 0.01)
    }

    @Test fun tiltLeansTowardTheDirectionOfTravelAndLevelsOut() {
        val right = toy(right = 2000); flickRight(right); run(right, 80)
        assertTrue("right flick leans clockwise", right.tilt > 0.1f)
        val left = toy(right = 2000); val c = left.x.toInt()
        left.down(c, 160, 0); left.move(c - 20, 160, 20); left.move(c - 50, 160, 40); left.move(c - 80, 160, 60); left.up(65); run(left, 80)
        assertTrue("left flick leans counter-clockwise", left.tilt < -0.1f)
        assertEquals(-right.tilt.toDouble(), left.tilt.toDouble(), 0.15)
        run(right, 12000); run(left, 12000)
        assertFalse(right.moving); assertFalse(left.moving)
        assertEquals(0f, right.tilt, 0.02f); assertEquals(0f, left.tilt, 0.02f)
    }

    @Test fun tiltFollowsTheFingerWhileDraggingAndSteadyWhenStill() {
        val t = toy(right = 2000)
        val c = t.x.toInt()
        t.down(c, 160, 0); t.move(c - 20, 160, 16); t.move(c - 50, 160, 32); t.update(16); t.update(16); t.update(16)
        assertTrue(t.tilt < 0f)
        t.move(c - 50, 160, 600); t.move(c - 50, 160, 616); t.move(c - 50, 160, 632); t.move(c - 50, 160, 648); repeat(60) { t.update(16) }
        assertEquals(0f, t.tilt, 0.2f)
    }

    @Test fun idleLogoHasEqualMarginsInItsBox() {
        val (top, none) = ZrScreens.idleLayout(22, false)
        assertEquals(null, none); assertEquals(64 - 22 - top, top)
        val (t2, line) = ZrScreens.idleLayout(22, true)
        assertEquals(64 - (line!! + 10), t2)
    }

    @Test fun companionRowsAreCentred() {
        for (w in listOf(240, 320)) {
            val cx = w / 2
            for (iw in listOf(13, 15, 16, 23)) { val x = ZrScreens.centredX(cx, iw); assertTrue(Math.abs(x - (w - (x + iw))) <= 1) }
            for (n in 0..6) {
                val xs = ZrScreens.weaponRowXs(cx, n)
                if (n > 0) assertTrue(Math.abs(xs[0] - (w - (xs[n - 1] + ZrScreens.WEAPON_W))) <= 1)
            }
            val first = ZrScreens.collectibleSlot(cx, 0, 3, 0)[0]; val last = ZrScreens.collectibleSlot(cx, 2, 3, 0)[0] + ZrScreens.SLOT
            assertTrue(Math.abs(first - (w - last)) <= 1)
        }
    }

    @Test fun probeDiffIgnoresNaNAndSeesChanges() {
        val a = doubleArrayOf(1.0, Double.NaN); val b = doubleArrayOf(1.0, Double.NaN)
        assertFalse(io.github.twinportgames.zeroranger.engine.ProbeDiff.differs(a, b))
        b[0] = 2.0; assertTrue(io.github.twinportgames.zeroranger.engine.ProbeDiff.differs(a, b))
        val slow = booleanArrayOf(true, false)
        assertFalse(io.github.twinportgames.zeroranger.engine.ProbeDiff.differs(a, b, slow, false))
        assertTrue(io.github.twinportgames.zeroranger.engine.ProbeDiff.differs(a, b, slow, true))
    }

    @Test fun clockHidesLikeTheGamesHud() {
        assertTrue(ZrHud.clockShown(1800.0, 1.0, 0.0))
        assertFalse("no goal", ZrHud.clockShown(0.0, 1.0, 0.0))
        assertFalse("boss fight: timer_wave_active is 0", ZrHud.clockShown(1800.0, 0.0, 0.0))
        assertFalse("multiplier_mode 2", ZrHud.clockShown(1800.0, 1.0, 2.0))
        assertFalse("multiplier_mode -2", ZrHud.clockShown(1800.0, 1.0, -2.0))
        assertTrue("mode probe unavailable", ZrHud.clockShown(1800.0, 1.0, Double.NaN))
        assertEquals(null, ZrHud.read(true, 1.0, 0.0, 0.0, 2.0, Double.NaN, 0.0, 1800.0, 42.0, 10.0, timerActive = 0.0)?.clock)
        assertEquals("0:42.17", ZrHud.read(true, 1.0, 0.0, 0.0, 2.0, Double.NaN, 0.0, 1800.0, 42.0, 10.0)?.clock)
    }
}
