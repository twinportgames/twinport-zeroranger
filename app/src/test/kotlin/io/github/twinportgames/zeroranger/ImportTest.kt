package io.github.twinportgames.zeroranger

import io.github.twinportgames.zeroranger.data.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FilterInputStream
import java.io.InputStream

/** In-memory source: path to bytes. [corruptOnCopy] simulates a link that silently drops the end of a file while copying. */
private class MapSource(private val data: Map<String, ByteArray>, private val declaredSizes: Map<String, Long> = emptyMap()) : ImportSource {
    override val label = "test"
    override fun list() = data.map { (p, b) -> SourceFile(p, declaredSizes[p] ?: b.size.toLong()) }
    override fun open(file: SourceFile): InputStream = ByteArrayInputStream(data.getValue(file.path))
}

class GameFilesTest {
    private fun listed(vararg names: String) = names.map { SourceFile(it, 10) }

    @Test fun completeInstallIsPlannedAndWindowsBinariesAreSkipped() {
        val plan = GameFiles.plan(listed("data.win", "bgm_menu.ogg", "bgm_boss.ogg", "options.ini", "ZeroRanger.exe", "steam_api.dll", "D3DX9_43.dll", "readme.txt"))
        assertTrue(plan.ok)
        val names = plan.files.map { it.name }
        assertFalse("ZeroRanger.exe" in names)
        assertFalse("steam_api.dll" in names)
        assertFalse("D3DX9_43.dll" in names)
        assertTrue("bgm_menu.ogg" in names) // the music streams from beside data.win
        assertTrue("readme.txt" in names) // other runtime-side files come along
    }

    @Test fun findsTheFolderHoldingDataWinInsideAZipAndIgnoresDeeperCopies() {
        val plan = GameFiles.plan(listed(
            "ZeroRanger/data.win", "ZeroRanger/bgm_menu.ogg", "ZeroRanger/bgm_boss.ogg", "ZeroRanger/options.ini",
            "ZeroRanger/steamapps/common/data.win", "ZeroRanger/steamapps/common/other.dat", "elsewhere/notes.txt",
        ))
        assertTrue(plan.ok)
        assertEquals(4, plan.files.size)
        assertTrue(plan.files.all { it.parent == "ZeroRanger" })
    }

    @Test fun reportsEveryMissingRequiredFile() {
        val plan = GameFiles.plan(listed("data.win"))
        assertFalse(plan.ok)
        assertEquals(listOf("options.ini"), plan.missing)
    }

    @Test fun noDataWinMeansEverythingIsMissing() {
        assertEquals(GameFiles.REQUIRED, GameFiles.plan(listed("notes.txt")).missing)
    }

    @Test fun requiredNamesMatchCaseInsensitivelyAndAreStoredCanonically() {
        val plan = GameFiles.plan(listed("DATA.WIN", "Options.ini"))
        assertTrue(plan.ok)
        assertEquals(GameFiles.REQUIRED.sorted(), plan.files.map { GameFiles.storedName(it) }.sorted())
    }
}

class ImporterTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun install(): Map<String, ByteArray> = mapOf(
        "data.win" to ByteArray(300_000) { (it * 7).toByte() },
        "bgm_menu.ogg" to ByteArray(700_000) { (it * 13).toByte() },
        "bgm_boss.ogg" to ByteArray(500_000) { (it * 31).toByte() },
                "options.ini" to "[x]\n".toByteArray(),
    )

    private val plenty: (File) -> Long = { Long.MAX_VALUE / 2 }

    @Test fun copiesEveryFileAndRecordsSizeAndMd5() {
        val data = install()
        val src = MapSource(data)
        val dest = tmp.newFolder("game")
        val manifest = Importer(dest, plenty).import(src, GameFiles.plan(src.list()), onSd = false)
        assertEquals(4, manifest.files.size)
        for ((name, bytes) in data) {
            assertArrayEquals(bytes, File(dest, name).readBytes())
            val m = manifest.files.single { it.name == name }
            assertEquals(bytes.size.toLong(), m.size)
            val md = java.security.MessageDigest.getInstance("MD5").digest(bytes).joinToString("") { "%02x".format(it) }
            assertEquals(md, m.md5)
        }
        assertTrue(dest.listFiles()!!.none { it.name.endsWith(".part") })
        assertTrue(InstallVerifier.quickCheck(manifest).isEmpty())
        assertTrue(InstallVerifier.fullCheck(manifest).isEmpty())
    }

    @Test fun aSourceThatEndsEarlyIsRejectedAndNothingIsKept() {
        // The V1 incident: the listing says 700000 bytes, the stream stops at 21348 and says nothing.
        val data = install()
        val src = object : ImportSource {
            override val label = "truncating"
            override fun list() = data.map { (p, b) -> SourceFile(p, b.size.toLong()) }
            override fun open(file: SourceFile): InputStream =
                if (file.name == "bgm_menu.ogg") ByteArrayInputStream(data.getValue(file.path), 0, 21_348) else ByteArrayInputStream(data.getValue(file.path))
        }
        val dest = tmp.newFolder("game2")
        val e = assertThrows(TruncatedSourceException::class.java) { Importer(dest, plenty).import(src, GameFiles.plan(src.list()), false) }
        assertTrue(e.message!!.contains("bgm_menu.ogg"))
        assertTrue(e.message!!.contains("21348"))
        assertTrue("no partial files left", dest.listFiles()!!.none { it.name == "bgm_menu.ogg" || it.name.endsWith(".part") })
    }

    @Test fun aCopyThatIsTruncatedOnDiskFailsVerification() {
        // A destination that loses data after the write is caught by reading the file back, not by trusting the write.
        val data = install()
        val src = MapSource(data)
        val dest = tmp.newFolder("game3")
        val flaky = object : ImportSource by src {
            override fun open(file: SourceFile): InputStream = object : FilterInputStream(src.open(file)) {
                override fun read(b: ByteArray, off: Int, len: Int): Int {
                    val n = super.read(b, off, len)
                    if (n < 0 && file.name == "data.win") {
                        // End of stream reached: now damage what was already written, as a failing card would.
                        File(dest, "data.win.part").takeIf { it.exists() }?.let { java.io.RandomAccessFile(it, "rw").use { r -> r.setLength(r.length() / 2) } }
                    }
                    return n
                }
            }
        }
        val e = assertThrows(VerificationException::class.java) { Importer(dest, plenty).import(flaky, GameFiles.plan(src.list()), false) }
        assertTrue(e.message!!.contains("COPY CORRUPT"))
        assertTrue(e.message!!.contains("data.win"))
        assertFalse(File(dest, "data.win").exists())
    }

    @Test fun missingFilesAreRefusedBeforeAnythingIsCopied() {
        val src = MapSource(mapOf("data.win" to ByteArray(10)))
        val dest = tmp.newFolder("game4")
        assertThrows(MissingFilesException::class.java) { Importer(dest, plenty).import(src, GameFiles.plan(src.list()), false) }
        assertEquals(0, dest.listFiles()!!.size)
    }

    @Test fun notEnoughFreeSpaceIsRefused() {
        val src = MapSource(install())
        val dest = tmp.newFolder("game5")
        val e = assertThrows(NotEnoughSpaceException::class.java) { Importer(dest) { 1_000_000L }.import(src, GameFiles.plan(src.list()), false) }
        assertTrue(e.message!!.contains("Not enough free space"))
    }

    @Test fun quickCheckCatchesATruncatedOrMissingFileAndFullCheckCatchesFlippedBytes() {
        val src = MapSource(install())
        val dest = tmp.newFolder("game6")
        val manifest = Importer(dest, plenty).import(src, GameFiles.plan(src.list()), false)
        // flip a byte, same size: only the md5 pass sees it
        val f = File(dest, "bgm_boss.ogg")
        val bytes = f.readBytes(); bytes[100] = (bytes[100] + 1).toByte(); f.writeBytes(bytes)
        assertTrue(InstallVerifier.quickCheck(manifest).isEmpty())
        assertTrue(InstallVerifier.fullCheck(manifest).single().contains("bgm_boss.ogg md5"))
        java.io.RandomAccessFile(f, "rw").use { it.setLength(1000) }
        assertTrue(InstallVerifier.quickCheck(manifest).single().contains("truncated"))
        File(dest, "options.ini").delete()
        assertEquals(2, InstallVerifier.quickCheck(manifest).size)
    }

    @Test fun manifestRoundTripsThroughJson() {
        val m = InstallManifest("/x/y", true, listOf(ManifestFile("data.win", 5, "ab"), ManifestFile("options.ini", 1, "cd")), 42L)
        assertEquals(m, InstallManifest.fromJson(m.toJson()))
        assertNull(InstallManifest.fromJson("not json"))
    }

    @Test fun folderSourceIgnoresSubfoldersLikeSteamapps() {
        val root = tmp.newFolder("install")
        install().forEach { (n, b) -> File(root, n).writeBytes(b) }
        File(root, "steamapps/common").mkdirs(); File(root, "steamapps/common/data.win").writeBytes(ByteArray(3))
        File(root, "SAVEDATA").mkdirs(); File(root, "SAVEDATA/SETUP2-2.zr").writeText("p1_up=\"undefined\"")
        File(root, "ZeroRanger.exe").writeBytes(ByteArray(3))
        val src = DirSource(root)
        val plan = GameFiles.plan(src.list())
        assertTrue(plan.ok)
        assertFalse(plan.files.any { it.name == "ZeroRanger.exe" })
        assertFalse("the user's Windows save and settings never come along", plan.files.any { it.path.contains("SAVEDATA") || it.name.endsWith(".zr") })
        val dest = tmp.newFolder("game7")
        val manifest = Importer(dest, plenty).import(src, plan, false)
        assertEquals(listOf("bgm_boss.ogg", "bgm_menu.ogg", "data.win", "options.ini"), manifest.files.map { it.name }.sorted())
    }
}

class StorageChooserTest {
    private val internal = File("/data/internal")
    private val primary = File("/storage/emulated/0/Android/data/app/files")
    private val sd = File("/storage/ABCD-1234/Android/data/app/files")
    private val gb = 1024L * 1024 * 1024

    private fun choose(ext: List<File?>, needed: Long = gb, free: (File) -> Long = { 6 * gb }, removable: (File) -> Boolean = { it == sd }) =
        StorageChooser.choose(ext, internal, needed, free, removable)

    @Test fun usesTheSecondEntryWhenItIsARemovableCardWithRoom() {
        val c = choose(listOf(primary, sd))
        assertEquals(sd, c.dir); assertTrue(c.onSd)
    }

    @Test fun fallsBackToInternalWhenThereIsNoCard() {
        assertFalse(choose(listOf(primary)).onSd)
        assertFalse(choose(listOf(primary, null)).onSd)
        assertEquals(internal, choose(emptyList()).dir)
    }

    @Test fun neverPicksTheFirstEntryEvenIfItLooksRemovable() {
        assertFalse(choose(listOf(sd), removable = { true }).onSd)
    }

    @Test fun skipsACardThatIsNotRemovableOrTooFull() {
        assertFalse(choose(listOf(primary, sd), removable = { false }).onSd)
        assertFalse(choose(listOf(primary, sd), needed = 5 * gb, free = { 5 * gb }).onSd) // margin makes 5 GB of 5 GB not enough
        assertTrue(choose(listOf(primary, sd), needed = 5 * gb, free = { 6 * gb }).onSd)
    }

    @Test fun picksTheFirstSuitableCardAmongSeveral() {
        val sd2 = File("/storage/WXYZ/files")
        val c = choose(listOf(primary, null, sd2, sd), removable = { true }, free = { if (it == sd2) 0 else 6 * gb })
        assertEquals(sd, c.dir)
    }
}

class SaveArchiveTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun exportThenImportRestoresTheTree() {
        val saves = tmp.newFolder("saves")
        File(saves, "slot1").mkdirs()
        File(saves, "slot1/save.vs").writeText("[Save1]\nroom=\"-1\"\n")
        File(saves, "slot1/save_backup_1.vs").writeText("backup")
        val zip = java.io.ByteArrayOutputStream()
        assertEquals(2, SaveArchive.export(saves, zip))
        saves.deleteRecursively(); File(tmp.root, "saves").mkdirs(); File(tmp.root, "saves/stale.vs").writeText("old")
        assertEquals(2, SaveArchive.import(ByteArrayInputStream(zip.toByteArray()), File(tmp.root, "saves")))
        assertEquals("backup", File(tmp.root, "saves/slot1/save_backup_1.vs").readText())
        assertFalse(File(tmp.root, "saves/stale.vs").exists())
        assertEquals("old", File(tmp.root, "saves.previous/stale.vs").readText())
    }

    @Test fun rejectsFilesThatAreNotOurExportAndUnsafePaths() {
        val saves = File(tmp.root, "saves2").also { it.mkdirs(); File(it, "keep.vs").writeText("keep") }
        val plain = java.io.ByteArrayOutputStream().also { o -> java.util.zip.ZipOutputStream(o).use { z -> z.putNextEntry(java.util.zip.ZipEntry("a.vs")); z.write(1); z.closeEntry() } }
        assertThrows(SaveArchive.BadArchiveException::class.java) { SaveArchive.import(ByteArrayInputStream(plain.toByteArray()), saves) }
        val evil = java.io.ByteArrayOutputStream().also { o -> java.util.zip.ZipOutputStream(o).use { z ->
            z.putNextEntry(java.util.zip.ZipEntry(SaveArchive.MARKER)); z.closeEntry()
            z.putNextEntry(java.util.zip.ZipEntry("../escape.vs")); z.write(1); z.closeEntry() } }
        assertThrows(SaveArchive.BadArchiveException::class.java) { SaveArchive.import(ByteArrayInputStream(evil.toByteArray()), saves) }
        assertEquals("keep", File(saves, "keep.vs").readText()) // a rejected import leaves the saves alone
        assertFalse(File(tmp.root, "escape.vs").exists())
    }
}

class SettingsTest {
    private class MapStore : KeyValueStore {
        val m = HashMap<String, Any>()
        override fun getString(key: String) = m[key] as String?
        override fun putString(key: String, value: String) { m[key] = value }
        override fun getBoolean(key: String, default: Boolean) = m[key] as Boolean? ?: default
        override fun putBoolean(key: String, value: Boolean) { m[key] = value }
    }

    @Test fun defaultsAreAutoAndFpsOff() {
        val s = Settings(MapStore())
        assertEquals(io.github.twinportgames.core.TouchControlsMode.AUTO, s.touchControls)
        assertFalse(s.fpsCounter)
    }

    @Test fun valuesPersistInTheStoreAndJunkFallsBackToAuto() {
        val store = MapStore()
        Settings(store).apply { touchControls = io.github.twinportgames.core.TouchControlsMode.OFF; fpsCounter = true }
        val again = Settings(store)
        assertEquals(io.github.twinportgames.core.TouchControlsMode.OFF, again.touchControls)
        assertTrue(again.fpsCounter)
        store.putString("touch_controls", "junk")
        assertEquals(io.github.twinportgames.core.TouchControlsMode.AUTO, Settings(store).touchControls)
    }

    @Test fun rotationDefaultsToOffAndFollowDefaultsToOff() {
        val s = Settings(MapStore())
        assertEquals(io.github.twinportgames.core.ControlRotation.OFF, s.controlRotation)
        assertFalse(s.followGameRotation)
    }

    @Test fun rotationAndFollowPersist() {
        val store = MapStore()
        Settings(store).apply { controlRotation = io.github.twinportgames.core.ControlRotation.RIGHT; followGameRotation = true }
        val again = Settings(store)
        assertEquals(io.github.twinportgames.core.ControlRotation.RIGHT, again.controlRotation)
        assertTrue(again.followGameRotation)
    }
}

class StaleSettingsTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun settings(dir: File, text: String) = File(dir, StaleSettings.RELATIVE_PATH).also { it.parentFile.mkdirs(); it.writeText(text) }

    @Test fun aFileWithUndefinedEntriesIsDeleted() {
        val f = settings(tmp.root, "[keyboard]\np1_up=\"undefined\"\np1_dn=\"undefined\"\n")
        assertTrue(StaleSettings.clean(tmp.root))
        assertFalse(f.exists())
    }

    @Test fun aHealthyFileIsLeftAlone() {
        val f = settings(tmp.root, "[keyboard]\np1_up=\"38\"\n[screen]\ntate_angle=\"90\"\n")
        assertFalse(StaleSettings.clean(tmp.root))
        assertTrue(f.exists())
    }

    @Test fun noFileIsFine() {
        assertFalse(StaleSettings.clean(tmp.root))
    }

    @Test fun progressSavesAreNeverTouched() {
        val progress = File(tmp.root, "SAVEDATA/SAVE2.zr").also { it.parentFile.mkdirs(); it.writeText("undefined") }
        settings(tmp.root, "p1_up=\"undefined\"")
        StaleSettings.clean(tmp.root)
        assertTrue(progress.exists())
    }
}

class ZrHudTest {
    private val nan = Double.NaN
    private fun read(
        present: Boolean = true, entry: Double = 1.0, dreaming: Double = 0.0, det: Double = 0.0, lives: Double = 3.0, bombs: Double = 2.0,
        multi: Double = 4.0, goal: Double = 60.0, secs: Double = 75.0, frames: Double = 30.0,
    ) = ZrHud.read(present, entry, dreaming, det, lives, bombs, multi, goal, secs, frames)

    @Test fun nothingShowsWithoutTheHudObject() { assertNull(read(present = false)) }

    @Test fun aStageShowsLivesMultiplierAndClock() {
        val v = read()!!
        assertEquals(3, v.lives); assertEquals("x1.4", v.multiplier); assertEquals("1:15.50", v.clock)
    }

    @Test fun bombsShowOnlyInDreamStages() {
        assertNull(read(dreaming = 0.0)!!.bombs)
        assertEquals(2, read(dreaming = 1.0)!!.bombs)
        assertNull(read(dreaming = 1.0, bombs = Double.NaN)!!.bombs)
        assertNull(read(dreaming = 1.0, entry = 0.0)!!.bombs)
    }

    @Test fun playerOneValuesNeedPlayerOneToBeIn() {
        val v = read(entry = 0.0)!!
        assertNull(v.lives); assertEquals("x1.4", v.multiplier)
    }

    @Test fun dreamStagesAlwaysDrawTwoLives() { assertEquals(2, read(dreaming = 1.0, lives = 0.0)!!.lives) }

    @Test fun aNegativeLifeCountDrawsNothingUnlessDeterminationIsOn() {
        assertNull(read(lives = -1.0)!!.lives)
        assertEquals(0, read(lives = -1.0, det = 1.0)!!.lives)
        assertEquals(0, read(lives = 0.0)!!.lives)
    }

    @Test fun theClockShowsOnlyWhileTheWaveGoalIsSet() {
        assertNull(read(goal = 0.0)!!.clock)
        assertNull(read(secs = nan)!!.clock)
    }

    @Test fun clockMatchesTheHudsOwnArithmetic() {
        assertEquals("0:00.00", ZrHud.clock(0.0, 0.0))
        assertEquals("0:09.00", ZrHud.clock(9.0, 0.0))
        assertEquals("1:00.00", ZrHud.clock(60.0, 0.0))
        assertEquals("0:59.98", ZrHud.clock(59.0, 59.0)) // floor(0.5 + 59 * 1.66667)
    }

    @Test fun clockCapsMinutesAtNineAndSecondsAt59() {
        assertEquals("9:59.00", ZrHud.clock(9.0 * 60 + 600, 0.0))
        assertEquals("0:00.99", ZrHud.clock(-5.0, 100.0))
    }

    @Test fun multiplierFormatting() {
        // Outside dream stages the game reads multiplier_one + 10 in tenths: 0 is "x1.0", as seen in stage 1 on the Duo.
        assertEquals("x1.0", ZrHud.multiplier(0.0)); assertEquals("x1.5", ZrHud.multiplier(5.0)); assertEquals("x3.0", ZrHud.multiplier(20.0))
        assertEquals("x4", ZrHud.multiplier(3.0, dreaming = true))
        assertNull(ZrHud.multiplier(nan)); assertNull(ZrHud.multiplier(-10.0))
    }

    @Test fun fireColorConvertsGameMakerBgrToArgb() {
        // GameMaker colours are 0xBBGGRR: pure red 255 is 0x0000FF.
        assertEquals(0xFFFF0000.toInt(), ZrProbes.fireColor(DoubleArray(9) { if (it == 8) 255.0 else 0.0 }))
        assertNull(ZrProbes.fireColor(DoubleArray(9) { Double.NaN }))
    }
}

class ZrWeaponsTest {
    private fun owned(b: Double = 0.0, c: Double = 0.0, d: Double = 0.0, present: Boolean = true, entry: Double = 1.0, dreaming: Double = 0.0) =
        ZrWeapons.owned(present, entry, dreaming, b, c, d)

    @Test fun nothingOwnedShowsNothing() { assertEquals(emptyList<Int>(), owned()) }

    @Test fun eachSlotMapsToItsTwoWeaponIdsLikeHasWeapon() {
        assertEquals(listOf(0), owned(b = 1.0)); assertEquals(listOf(1), owned(b = 2.0))
        assertEquals(listOf(2), owned(c = 1.0)); assertEquals(listOf(3), owned(c = 2.0))
        assertEquals(listOf(4), owned(d = 1.0)); assertEquals(listOf(5), owned(d = 2.0))
    }

    @Test fun onlyOwnedWeaponsAreListedInGameOrder() { assertEquals(listOf(1, 2, 5), owned(b = 2.0, c = 1.0, d = 2.0)) }

    @Test fun hiddenWhileDreamingOrOutsideAStageOrWithoutPlayerOne() {
        assertEquals(emptyList<Int>(), owned(b = 1.0, dreaming = 1.0))
        assertEquals(emptyList<Int>(), owned(b = 1.0, present = false))
        assertEquals(emptyList<Int>(), owned(b = 1.0, entry = 0.0))
    }

    @Test fun unknownValuesAreIgnored() { assertEquals(emptyList<Int>(), owned(b = 3.0, c = Double.NaN, d = -1.0)) }

    @Test fun iconFrameIsTwiceTheWeaponId() { assertEquals(0, ZrWeapons.iconFrame(0)); assertEquals(10, ZrWeapons.iconFrame(5)) }

    @Test fun decodesTheHostQueryBytesToArgb() {
        val bytes = byteArrayOf(2, 0, 0, 0, 1, 0, 0, 0, 0x11, 0x22, 0x33, 0x44, 0, 0, 0, 0)
        val (w, h, px) = ZrWeapons.decode(bytes)!!
        assertEquals(2, w); assertEquals(1, h)
        assertEquals(0x44112233, px[0]); assertEquals(0, px[1])
    }

    @Test fun malformedBytesAreRejected() {
        assertNull(ZrWeapons.decode(ByteArray(4)))
        assertNull(ZrWeapons.decode(byteArrayOf(2, 0, 0, 0, 1, 0, 0, 0, 1, 2, 3)))
        assertNull(ZrWeapons.decode(byteArrayOf(0, 0, 0, 0, 1, 0, 0, 0)))
    }
}
