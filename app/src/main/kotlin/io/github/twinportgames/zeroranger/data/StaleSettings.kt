package io.github.twinportgames.zeroranger.data

import java.io.File

/**
 * ZeroRanger writes its controls and options to SAVEDATA/SETUP2-2.zr. A runner without `event_perform_object` (Butterscotch before
 * the ZR1 patch) leaves the game's control lists empty and the game saves the word `undefined` for every key and button; the game
 * then reads those back as 0 and the controls are dead (spikes/zr1-zeroranger-input in the Twinport core repo). Such a file
 * would survive into a fresh install through a save import or a copy of a Windows `SAVEDATA` folder, so it is deleted before
 * every launch. A healthy file is never touched.
 */
object StaleSettings {
    const val RELATIVE_PATH = "SAVEDATA/SETUP2-2.zr"

    /** Deletes the file under [saveDir] when it holds an `undefined` entry. True when it was deleted. */
    fun clean(saveDir: File): Boolean {
        val f = File(saveDir, RELATIVE_PATH)
        if (!f.isFile) return false
        val stale = try { f.readText(Charsets.ISO_8859_1).contains("\"undefined\"") } catch (e: Exception) { false }
        return stale && f.delete()
    }
}
