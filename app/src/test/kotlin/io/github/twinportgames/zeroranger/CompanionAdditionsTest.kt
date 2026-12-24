package io.github.twinportgames.zeroranger

import io.github.twinportgames.zeroranger.ZrColors.K
import io.github.twinportgames.zeroranger.ZrColors.ORANGE
import io.github.twinportgames.zeroranger.ZrColors.PEACH
import io.github.twinportgames.zeroranger.ZrColors.WHITE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val NaN = Double.NaN

/** The song title: latched from the game's own BGM popup (global.bgms_show once it is typed out) and kept until the game replaces or drops it. */
class SongTitleTest {
    private fun song() = ZrSong()
    private fun ZrSong.step(phase: Double, show: String?, music: Double = 205.0, bgmShow: Double = 1.0, volume: Double = 90.0) = update(bgmShow, volume, music, phase, show)

    @Test fun nothingBeforeThePopupHasTypedTheTitleOut() {
        val s = song()
        assertNull(s.step(0.0, ""))
        assertNull(s.step(1.0, ""))                 // the strip is opening
        assertNull(s.step(2.0, ": REA"))            // still typing
        assertNull(s.step(3.0, ": READY FOR BA"))   // still typing (a wide title scrolls between phases 2 and 3)
    }

    @Test fun latchesTheFinishedTitleWithoutThePopupsLeadingColon() {
        val s = song()
        assertEquals("READY FOR BATTLE", s.step(4.0, ": READY FOR BATTLE"))
        assertEquals("READY FOR BATTLE", s.step(60.0, ": READY FOR BATTLE"))
    }

    @Test fun staysAfterTheGamesPopupCloses() {
        val s = song()
        s.step(4.0, ": READY FOR BATTLE")
        assertEquals("READY FOR BATTLE", s.step(99.0, ": READY FOR BATTLE")) // the strip is closing
        assertEquals("READY FOR BATTLE", s.step(0.0, ""))                    // closed: the game cleared its text, the companion keeps it
    }

    @Test fun theNextPopupReplacesIt() {
        val s = song()
        s.step(4.0, ": READY FOR BATTLE")
        assertEquals("READY FOR BATTLE", s.step(2.0, ": BOS", music = 176.0)) // the old title stays while the new one is typed
        assertEquals("BOSSAY", s.step(4.0, ": BOSSAY", music = 176.0))
    }

    @Test fun aTrackTheGameHidesShowsItsQuestionMarks() {
        assertEquals("????", song().step(4.0, ": ????"))
    }

    @Test fun droppedWhenTheMusicStopsOrTheGameWouldNotShowIt() {
        val a = song(); a.step(4.0, ": BOSSAY"); assertNull(a.step(0.0, "", music = -1.0))        // no track playing
        val b = song(); b.step(4.0, ": BOSSAY"); assertNull(b.step(0.0, "", bgmShow = 0.0))       // the game's BGM display option is off
        val c = song(); c.step(4.0, ": BOSSAY"); assertNull(c.step(0.0, "", volume = 0.0))        // music muted: music_show leaves at once
        assertNull(song().step(4.0, ": BOSSAY", bgmShow = 0.0))
    }

    @Test fun unreadableValuesChangeNothing() {
        val s = song(); s.step(4.0, ": BOSSAY")
        assertEquals("BOSSAY", s.update(NaN, NaN, NaN, NaN, null))
        assertEquals("BOSSAY", s.step(4.0, null))
        assertEquals("BOSSAY", s.step(4.0, ": "))
    }

    @Test fun splitsWhereTheGamesPopupChangesColour() {
        assertEquals("SKY ECHO -" to "PART 2", ZrSong.parts("SKY ECHO - PART 2"))
        assertEquals("BOSSAY" to null, ZrSong.parts("BOSSAY"))
        assertEquals("A -" to "B - C", ZrSong.parts("A - B - C")) // string_pos: the first one
    }
}

class SongRowLayoutTest {
    private val measure = { s: String -> s.length * 7 - 1 }

    @Test fun oneLineWhenItFits() {
        val rows = ZrLayout.songRows("SKY ECHO - PART 2", 304, measure)
        assertEquals(listOf(listOf(ZrLayout.Run("SKY ECHO -", false), ZrLayout.Run("PART 2", true))), rows)
    }

    @Test fun aPlainTitleIsOneRun() {
        assertEquals(listOf(listOf(ZrLayout.Run("BOSSAY", false))), ZrLayout.songRows("BOSSAY", 304, measure))
    }

    @Test fun wrapsATitleTooWideForTheTurnedScreenAndKeepsTheColours() {
        val rows = ZrLayout.songRows("THERE WAS SOME ORANGE, TOO (EXTRA)", 150, measure)
        assertTrue(rows.size >= 2)
        rows.forEach { row -> assertTrue(measure(row.joinToString(" ") { it.text }) <= 150) }
        assertEquals("THERE WAS SOME ORANGE, TOO (EXTRA)", rows.joinToString(" ") { r -> r.joinToString(" ") { it.text } })
        val split = ZrLayout.songRows("SKY ECHO - PART 2", 60, measure)
        assertEquals(listOf(false, true), split.flatten().map { it.light }.distinct())
        assertEquals("SKY ECHO - PART 2", split.joinToString(" ") { r -> r.joinToString(" ") { it.text } })
    }

    @Test fun theFootKeptClearOfTheWarningColumns() {
        assertNull(ZrLayout.footTop(240, 0, false))
        assertEquals(217, ZrLayout.footTop(240, 0, true))   // the FPS counter starts at 220
        assertEquals(201, ZrLayout.footTop(240, 1, true))   // the song row starts at 204
        assertEquals(190, ZrLayout.footTop(240, 2, false))
    }

    @Test fun rowsStackUpwardsFromTheLineAboveTheFpsCounter() {
        assertEquals(listOf(204), ZrLayout.songRowYs(240, 1))
        assertEquals(listOf(193, 204), ZrLayout.songRowYs(240, 2))
        assertEquals(listOf(284), ZrLayout.songRowYs(320, 1))
    }
}

/** The game's flashes, read from the objects that draw them. */
class FlashTest {
    private fun read(
        mini: List<Double> = List(4) { NaN }, upper: List<String?> = List(4) { null }, lower: List<String?> = List(4) { null },
        warn: List<Double> = List(7) { NaN }, names: List<String?> = List(7) { null },
        after: Boolean = false, a: String? = null, b: String? = null,
    ) = ZrFlashes.read(mini, upper, lower, warn, names, after, a, b)

    @Test fun nothingWhileNoFlashObjectIsUp() { assertNull(read()) }

    @Test fun alertBandWhileTheMiniWarningDrawsIt() {
        val upper = listOf("STRIKE THE FIGHTER", null, null, null); val lower = listOf("WARPED BY EVIL POWER!", null, null, null)
        assertNull("phase 0 to 2: the band is not up yet", read(mini = listOf(2.0, NaN, NaN, NaN), upper = upper, lower = lower))
        assertEquals(ZrFlash.Alert("", ""), read(mini = listOf(3.0, NaN, NaN, NaN), upper = upper, lower = lower)) // the game draws the subtitles from phase 4
        assertEquals(ZrFlash.Alert("STRIKE THE FIGHTER", "WARPED BY EVIL POWER!"), read(mini = listOf(4.0, NaN, NaN, NaN), upper = upper, lower = lower))
        assertEquals(ZrFlash.Alert("STRIKE THE FIGHTER", "WARPED BY EVIL POWER!"), read(mini = listOf(5.0, NaN, NaN, NaN), upper = upper, lower = lower))
        assertNull("phase 6: the band closes", read(mini = listOf(6.0, NaN, NaN, NaN), upper = upper, lower = lower))
    }

    @Test fun alertWithOneSubtitleLine() {
        assertEquals(ZrFlash.Alert("", "DESTROY THE ENEMY FIGHTER!"), read(mini = listOf(NaN, 4.0, NaN, NaN), lower = listOf(null, "DESTROY THE ENEMY FIGHTER!", null, null)))
    }

    @Test fun warningColumnsThenTheBandWithTheBossTitle() {
        val names = listOf("CATASTROPHE", null, null, null, null, null, null)
        assertEquals(ZrFlash.Columns, read(warn = listOf(1.0, NaN, NaN, NaN, NaN, NaN, NaN), names = names))
        assertEquals(ZrFlash.Columns, read(warn = listOf(2.0, NaN, NaN, NaN, NaN, NaN, NaN), names = names))
        assertEquals(ZrFlash.Warning("CATASTROPHE"), read(warn = listOf(3.0, NaN, NaN, NaN, NaN, NaN, NaN), names = names))
        assertEquals(ZrFlash.Warning(""), read(warn = listOf(NaN, NaN, 4.0, NaN, NaN, NaN, NaN)))
    }

    @Test fun banishedBannerShowsWhatTheGameHasTypedSoFar() {
        assertEquals(ZrFlash.Banner("ARC ADDER HAS BE", ""), read(after = true, a = "ARC ADDER HAS BE", b = ""))
        assertEquals(ZrFlash.Banner("ARC ADDER HAS BEEN BANISHED", "PROCEEDING WITH"), read(after = true, a = "ARC ADDER HAS BEEN BANISHED", b = "PROCEEDING WITH"))
        assertNull("nothing typed yet", read(after = true, a = "", b = ""))
        assertNull("no banner object", read(after = false, a = "X", b = "Y"))
    }

    @Test fun alertAndWarningComeBeforeTheBanner() {
        assertEquals(ZrFlash.Columns, read(warn = listOf(0.0, NaN, NaN, NaN, NaN, NaN, NaN), after = true, a = "X", b = ""))
        assertEquals(ZrFlash.Alert("", "L"), read(mini = listOf(NaN, NaN, 4.0, NaN), lower = listOf(null, null, "L", null), warn = listOf(3.0, NaN, NaN, NaN, NaN, NaN, NaN)))
    }

    @Test fun scrollWrapsAtTheSpritesPeriod() {
        assertEquals(0, ZrFlashes.scroll(0, 80)); assertEquals(78, ZrFlashes.scroll(1, 80)); assertEquals(0, ZrFlashes.scroll(40, 80))
        assertEquals(listOf(-80, 0, 80, 160, 240), ZrFlashes.copies(0, 80, 320))
        assertTrue(ZrFlashes.copies(78, 80, 320).first() <= 0); assertTrue(ZrFlashes.copies(78, 80, 320).last() + 80 >= 320)
    }
}

/** The boss bar, as controller_boss_Draw_0 builds it from the centre outwards in three layers of 36. */
class BossBarTest {
    @Test fun noBarWithoutABossOrWithoutReadableValues() {
        assertNull(ZrBossBar.read(false, -1.0, 108.0, 108.0))
        assertNull(ZrBossBar.read(true, NaN, 108.0, 108.0))
        assertEquals(ZrBossBar.Bar(-1.0, 50.0, 60.0), ZrBossBar.read(true, -1.0, 50.0, 60.0))
    }

    @Test fun fullBarIsWhiteOverLightFire() {
        val s = ZrBossBar.segments(ZrBossBar.Bar(-1.0, 108.0, 108.0))
        assertEquals(listOf(ZrBossBar.Seg(18, 161, PEACH), ZrBossBar.Seg(18, 161, WHITE), ZrBossBar.Seg(161, 304, PEACH), ZrBossBar.Seg(161, 304, WHITE)), s)
    }

    @Test fun eachHalfDrainsTowardsTheCentreThroughThreeColours() {
        // left half at 90 of 108: the white layer is half gone
        assertEquals(listOf(ZrBossBar.Seg(18, 161, PEACH), ZrBossBar.Seg(450 - 90 * 4, 161, WHITE)), ZrBossBar.segments(ZrBossBar.Bar(-1.0, 90.0, 0.0)).take(2))
        // 54: light fire over fire
        assertEquals(listOf(ZrBossBar.Seg(18, 161, ORANGE), ZrBossBar.Seg(306 - 54 * 4, 161, PEACH)), ZrBossBar.segments(ZrBossBar.Bar(-1.0, 54.0, 0.0)).take(2))
        // 18: fire over black
        assertEquals(listOf(ZrBossBar.Seg(18, 161, K), ZrBossBar.Seg(161 - 18 * 4, 161, ORANGE)), ZrBossBar.segments(ZrBossBar.Bar(-1.0, 18.0, 0.0)).take(2))
        // right half mirrors it
        assertEquals(listOf(ZrBossBar.Seg(161, 304, PEACH), ZrBossBar.Seg(161, -128 + 90 * 4, WHITE)), ZrBossBar.segments(ZrBossBar.Bar(-1.0, 0.0, 90.0)).drop(1))
        assertEquals(listOf(ZrBossBar.Seg(161, 304, ORANGE), ZrBossBar.Seg(161, 16 + 54 * 4, PEACH)), ZrBossBar.segments(ZrBossBar.Bar(-1.0, 0.0, 54.0)).drop(1))
        assertEquals(listOf(ZrBossBar.Seg(161, 304, K), ZrBossBar.Seg(161, 161 + 18 * 4, ORANGE)), ZrBossBar.segments(ZrBossBar.Bar(-1.0, 0.0, 18.0)).drop(1))
    }

    @Test fun emptyHalfIsBlackOnly() {
        assertEquals(listOf(ZrBossBar.Seg(18, 161, K), ZrBossBar.Seg(161, 304, K)), ZrBossBar.segments(ZrBossBar.Bar(-1.0, 0.0, 0.0)))
    }

    @Test fun whileTheBarFillsInItGrowsFromTheCentre() {
        assertEquals(listOf(ZrBossBar.Seg(18, 304, K), ZrBossBar.Seg(161 - 40, 161 + 40, ORANGE)), ZrBossBar.segments(ZrBossBar.Bar(10.0, 108.0, 108.0)))
    }

    @Test fun barFitsBothCanvases() {
        // landscape: the game's own geometry (twice the art's pixels, 290 wide from x 16); turned: once the art's pixels, centred
        assertEquals(ZrLayout.BarPlan(2, 15, 27), ZrLayout.barPlan(320, 145))
        assertEquals(ZrLayout.BarPlan(1, 47, 27), ZrLayout.barPlan(240, 145))
        assertEquals(18 - 16 + 15, ZrLayout.barX(ZrLayout.barPlan(320, 145), 18))
        assertEquals(47 + 1, ZrLayout.barX(ZrLayout.barPlan(240, 145), 18))
    }
}

/** Where the ship, the weapons and the collectibles go: under the multiplier, or centred in the emblem while a boss bar is up and the game hides its multiplier. */
class MiddleBlockTest {
    @Test fun normalLayoutIsUnchanged() {
        assertEquals(ZrLayout.Middle(emblemCy = 122, ruleY = 24, multiplierY = 64, shipY = 128, weaponsY = 148, slotsY = 176), ZrLayout.middle(320, 240, boss = false, multiplierUp = true, hasShip = true))
        assertEquals(ZrLayout.Middle(emblemCy = 162, ruleY = 24, multiplierY = 88, shipY = 152, weaponsY = 172, slotsY = 200), ZrLayout.middle(240, 320, boss = false, multiplierUp = true, hasShip = true))
        assertEquals(126, ZrLayout.middle(320, 240, boss = false, multiplierUp = true, hasShip = false).weaponsY)
        // a hidden multiplier alone moves nothing
        assertEquals(128, ZrLayout.middle(320, 240, boss = false, multiplierUp = false, hasShip = true).shipY)
    }

    @Test fun bossBarWithTheMultiplierStillUpKeepsTheBlockBelowIt() {
        val m = ZrLayout.middle(320, 240, boss = true, multiplierUp = true, hasShip = true)
        assertEquals(47, m.ruleY); assertEquals(64, m.multiplierY); assertEquals(128, m.shipY)
    }

    @Test fun bossBarWithoutTheMultiplierCentresTheBlockInTheEmblem() {
        val m = ZrLayout.middle(320, 240, boss = true, multiplierUp = false, hasShip = true)
        assertEquals(ZrLayout.Middle(emblemCy = 126, ruleY = 47, multiplierY = null, shipY = 108, weaponsY = 126, slotsY = 150), m)
        val t = ZrLayout.middle(240, 320, boss = true, multiplierUp = false, hasShip = true)
        assertEquals(166, t.emblemCy); assertEquals(148, t.shipY)
    }
}

class PauseTest {
    @Test fun dimHalvesEachChannelAndKeepsAlpha() {
        assertEquals(0xFF7F4000.toInt(), ZrColors.dim(ORANGE))
        assertEquals(0xFF000000.toInt(), ZrColors.dim(K))
        assertEquals(0x80404040.toInt(), ZrColors.dim(0x80808080.toInt()))
    }

    @Test fun pausedByTheGamesOwnMenuOrByOurs() {
        assertFalse(ZrPause.paused(gamePauseObjects = 0, menuOpen = false))
        assertTrue(ZrPause.paused(gamePauseObjects = 1, menuOpen = false))
        assertTrue(ZrPause.paused(gamePauseObjects = 0, menuOpen = true))
    }

    @Test fun aFlashThatLeavesNoRoomForTheWordWaits() {
        assertTrue(ZrLayout.pauseFits(ruleY = 24, nextY = 60, wordH = 18))   // the ALERT band
        assertTrue(ZrLayout.pauseFits(ruleY = 24, nextY = 56, wordH = 18))   // the WARNING band
        assertFalse(ZrLayout.pauseFits(ruleY = 24, nextY = 26, wordH = 18))  // the WARNING columns
        assertFalse(ZrLayout.pauseFits(ruleY = 24, nextY = 30, wordH = 18))  // the banner
        assertFalse(ZrLayout.pauseFits(ruleY = 47, nextY = 60, wordH = 18))  // the ALERT band under a boss bar
    }

    @Test fun theWordSitsBetweenTheRuleAndTheMultiplier() {
        // 18 tall under the rule at 24 with clear space on both sides, in both canvases
        assertEquals(35, ZrLayout.pauseY(ruleY = 24, nextY = 64, wordH = 18))
        assertEquals(47, ZrLayout.pauseY(ruleY = 24, nextY = 88, wordH = 18))
        assertEquals(69, ZrLayout.pauseY(ruleY = 47, nextY = 108, wordH = 18))
    }
}
