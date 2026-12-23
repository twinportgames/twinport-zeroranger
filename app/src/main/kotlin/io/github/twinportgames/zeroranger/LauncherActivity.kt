package io.github.twinportgames.zeroranger

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.hardware.display.DisplayManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.Display
import android.view.KeyEvent
import android.view.WindowManager
import io.github.twinportgames.companionfocus.CompanionHost as CompanionCover
import io.github.twinportgames.zeroranger.data.DirSource
import io.github.twinportgames.zeroranger.data.GameFiles
import io.github.twinportgames.zeroranger.data.ImportException
import io.github.twinportgames.zeroranger.data.ImportSource
import io.github.twinportgames.zeroranger.data.Importer
import io.github.twinportgames.zeroranger.data.InstallVerifier
import java.io.File
import kotlin.concurrent.thread

/**
 * The app's own start screen (not an Android home launcher: only MAIN/LAUNCHER), drawn in ZeroRanger's native style on the game's own
 * 240x320 picture at a whole-number scale (ADR 0012). First run asks for the user's own ZeroRanger install and copies it, verified by size and MD5;
 * that screen uses only Twinport's own pixels and font. After that: Play, import again, verify, save export/import, settings, licences, with the
 * game's art read at run time from the imported data.win. The second display, when there is one, shows the logo and the file status.
 * Controller: D-pad, hat and left stick up/down move, A or Enter chooses, B or Back goes up a page; touch taps the items.
 */
class LauncherActivity : Activity() {
    private lateinit var paths: AppPaths
    private lateinit var settings: Settings
    private val ui = Handler(Looper.getMainLooper())
    private lateinit var main: LauncherView
    private var companionView: LauncherCompanionView? = null
    private var toy = ShipToy(0)
    /** The launcher's own window on the second display and the focus guard (twinport-companion-focus): the bottom screen is ours while the launcher is in front. */
    private lateinit var cover: CompanionCover

    private enum class Mode { FIRST, DAMAGED, READY }
    private enum class Page { MAIN, IMPORT, SETTINGS }

    private var mode = Mode.FIRST
    private var page = Page.MAIN
    private var selected = 0
    private var problems: List<String> = emptyList()
    private var fileLine: String? = null
    private var message: List<String>? = null
    private var messageOk = true
    private var busy = false
    private var verified = false
    private var confirmRemove = false
    private var version = ""
    /** The LICENSES page: the wrapped text of assets/licenses.txt while it is open (null when closed), and the first visible line. */
    private var licenseLines: List<String>? = null
    private var licenseScroll = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        paths = AppPaths(this)
        settings = Settings(SharedPrefsStore(this))
        version = "TWINPORT V" + (packageManager.getPackageInfo(packageName, 0).versionName ?: "").uppercase() // the bitmap font has no lowercase ("-rc1" drew as "- 1")
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        main = LauncherView()
        setContentView(main)
        window.setDecorFitsSystemWindows(false)
        window.insetsController?.let {
            it.hide(android.view.WindowInsets.Type.systemBars())
            it.systemBarsBehavior = android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        cover = CompanionCover(
            this,
            content = { p -> LauncherCompanionView(p.context).also { companionView = it } },
            onChanged = { showing -> if (!showing) companionView = null },
        )
        refresh()
        // Only the first intent of this process: an activity recreated later must not replay the debug extras.
        if (!debugIntentHandled) { debugIntentHandled = true; handleDebugImport(intent) }
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); handleDebugImport(intent) }

    // The companion window is up from start to stop (gone after Home), and the game's takes over from it without a gap when Play starts.
    override fun onStart() { super.onStart(); cover.onStart() }
    override fun onResume() { super.onResume(); cover.onResume(); refresh() }
    override fun onPause() { super.onPause(); cover.onPause() }
    override fun onStop() { super.onStop(); cover.onStop() }
    override fun onDestroy() { cover.onFinish(); super.onDestroy() }
    override fun onWindowFocusChanged(hasFocus: Boolean) { super.onWindowFocusChanged(hasFocus); cover.onWindowFocusChanged(hasFocus) }
    override fun onTopResumedActivityChanged(isTop: Boolean) { super.onTopResumedActivityChanged(isTop); cover.onTopResumedActivityChanged(isTop) }
    override fun dispatchKeyEvent(e: KeyEvent): Boolean { cover.trackKey(e); return super.dispatchKeyEvent(e) }
    /** The hat and the left stick step through the lists (or scroll the licences) like the D-pad keys; the companion cover still sees every event. */
    override fun dispatchGenericMotionEvent(ev: MotionEvent): Boolean {
        cover.trackMotion(ev)
        if (ev.source and InputDevice.SOURCE_JOYSTICK != 0 && ev.actionMasked == MotionEvent.ACTION_MOVE) {
            stick.feed(ev.getAxisValue(MotionEvent.AXIS_HAT_Y), ev.getAxisValue(MotionEvent.AXIS_Y))?.let(::step)
            return true
        }
        return super.dispatchGenericMotionEvent(ev)
    }

    // ---- state ----

    /** Reads the install from disk and decides which screen to show; starts loading the game's art when the install is good. */
    private fun refresh() {
        val manifest = paths.readManifest()
        problems = manifest?.let { InstallVerifier.quickCheck(it) } ?: emptyList()
        mode = when { manifest == null -> Mode.FIRST; problems.isNotEmpty() -> Mode.DAMAGED; else -> Mode.READY }
        if (mode == Mode.READY && manifest != null) {
            val mb = manifest.files.sumOf { it.size } / (1024 * 1024)
            fileLine = "${manifest.files.size} FILES  $mb MB ON ${if (manifest.onSd) "SD CARD" else "INTERNAL STORAGE"}"
            ZrArtStore.ensure(File(manifest.dir, "data.win").path) { ui.post { redraw() } }
        } else { fileLine = null; ZrArtStore.reset() }
        if (selected >= items().size) selected = 0
        redraw()
    }

    private fun redraw() { main.invalidate(); companionView?.invalidate() }

    private fun items(): List<String> = when (mode) {
        Mode.FIRST -> listOf("IMPORT FOLDER", "IMPORT ZIP", "IMPORT SAVES")
        Mode.DAMAGED -> listOf("IMPORT FOLDER", "IMPORT ZIP", "REMOVE GAME DATA")
        Mode.READY -> when (page) {
            Page.MAIN -> listOf("PLAY", "IMPORT", "VERIFY FILES", "EXPORT SAVES", "IMPORT SAVES", "SETTINGS", "LICENSES")
            Page.IMPORT -> listOf("IMPORT FOLDER", "IMPORT ZIP", "BACK")
            Page.SETTINGS -> listOf("FPS: ${if (settings.fpsCounter) "ON" else "OFF"}", if (confirmRemove) "SURE? REMOVE" else "REMOVE DATA", "BACK")
        }
    }

    private fun choose(i: Int) {
        if (busy) return
        if (message != null) { message = null; redraw(); return }
        when (mode) {
            Mode.FIRST -> when (i) { 0 -> pickFolder(); 1 -> pickZip(); 2 -> pickSaveImport() }
            Mode.DAMAGED -> when (i) { 0 -> pickFolder(); 1 -> pickZip(); 2 -> removeData() }
            Mode.READY -> when (page) {
                Page.MAIN -> when (i) {
                    0 -> startActivity(Intent(this, GameActivity::class.java))
                    1 -> go(Page.IMPORT)
                    2 -> verify()
                    3 -> exportSaves()
                    4 -> pickSaveImport()
                    5 -> go(Page.SETTINGS)
                    6 -> openLicenses()
                }
                Page.IMPORT -> when (i) { 0 -> pickFolder(); 1 -> pickZip(); 2 -> go(Page.MAIN) }
                Page.SETTINGS -> when (i) {
                    0 -> { settings.fpsCounter = !settings.fpsCounter; redraw() }
                    1 -> if (confirmRemove) removeData() else { confirmRemove = true; redraw() }
                    2 -> go(Page.MAIN)
                }
            }
        }
    }

    private fun go(p: Page) { page = p; selected = 0; confirmRemove = false; redraw() }

    private fun openLicenses() {
        val text = try { assets.open("licenses.txt").bufferedReader().use { it.readText() } } catch (e: Exception) { "LICENSE TEXT MISSING FROM THE APP." }
        licenseLines = LicenseText.wrap(text, ZrScreens.LICENSE_WIDTH); licenseScroll = 0; redraw()
    }

    private fun scrollLicenses(delta: Int) {
        val lines = licenseLines ?: return
        val next = LicenseText.scrolled(licenseScroll, delta, lines.size)
        if (next != licenseScroll) { licenseScroll = next; redraw() }
    }

    private fun back() {
        when {
            licenseLines != null -> { licenseLines = null; redraw() }
            message != null && !busy -> { message = null; redraw() }
            mode == Mode.READY && page != Page.MAIN -> go(Page.MAIN)
        }
    }

    private fun showMessage(text: List<String>, ok: Boolean) { message = text; messageOk = ok; redraw() }
    private fun setStatus(text: String, ok: Boolean = !busy) = showMessage(text.split('\n'), ok)

    /** One step up or down (D-pad, hat and left stick all come here): scrolls the licences when open, else moves the focus; the list wraps. */
    private fun step(dir: Nav) {
        if (licenseLines != null) { scrollLicenses(if (dir == Nav.DOWN) LicenseText.STEP else -LicenseText.STEP); return }
        if (message != null) return
        val next = LauncherNav.neighbour(items().size, selected, dir)
        if (next != selected) { selected = next; redraw() }
    }

    private val stick = LauncherNav.Stepper()

    override fun onKeyDown(keyCode: Int, e: KeyEvent): Boolean {
        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_UP -> step(Nav.UP)
            KeyEvent.KEYCODE_DPAD_DOWN -> step(Nav.DOWN)
            KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_DPAD_CENTER -> if (e.repeatCount == 0) { if (licenseLines != null) back() else choose(selected) }
            KeyEvent.KEYCODE_BUTTON_B -> if (e.repeatCount == 0) back()
            KeyEvent.KEYCODE_BACK -> { if (licenseLines != null || message != null || (mode == Mode.READY && page != Page.MAIN)) { back(); return true } }
            else -> return super.onKeyDown(keyCode, e)
        }
        return true
    }

    // ---- the two pictures ----

    private inner class LauncherView : NativeView(this@LauncherActivity, true) {
        override fun paint(p: Pen, w: Int, h: Int) {
            licenseLines?.let { ZrScreens.ownLicenses(p, it, licenseScroll); return }
            val msg = message
            val ok = if (msg != null && messageOk) "OK" else null
            val art = ZrArtStore.art
            if (mode == Mode.READY && art != null) {
                ZrScreens.launcher(p, art, ZrScreens.Menu(items(), selected), msg, ok, version)
                return
            }
            if (mode == Mode.READY && !ZrArtStore.settled) return // the game's art is still loading: a black frame, not a flash of the fallback
            if (msg != null) { ZrScreens.ownMessage(p, "ZERORANGER", msg, ok); return }
            val sub = when (mode) { Mode.FIRST -> "$version - FIRST RUN"; Mode.DAMAGED -> "GAME DATA DAMAGED"; Mode.READY -> version }
            val body = when (mode) {
                Mode.FIRST -> listOf("COPY YOUR OWN ZERORANGER FOLDER", "TO THIS DEVICE, THEN PICK THE", "FOLDER THAT HOLDS DATA.WIN", "", "SAVEDATA AND WINDOWS PROGRAMS", "ARE LEFT BEHIND")
                Mode.DAMAGED -> problems.flatMap { ZrLayout.wrap(it.uppercase(), 220) { s -> ZrOwnFont.measure(s) } }.take(4) + listOf("", "IMPORT AGAIN FROM YOUR OWN INSTALL")
                Mode.READY -> emptyList()
            }
            ZrScreens.ownMenu(p, "ZERORANGER", sub, items(), selected, body, if (mode == Mode.FIRST) 3 else 5, if (mode == Mode.FIRST) "NO GAME DATA IS INCLUDED" else null)
        }

        private var dragY = -1
        private var dragged = false

        /** The licence page: a drag scrolls it, a tap on the bottom line closes it. */
        override fun onCanvasTouch(action: Int, x: Int, y: Int): Boolean {
            if (licenseLines == null) return false
            when (action) {
                MotionEvent.ACTION_DOWN -> { dragY = y; dragged = false }
                MotionEvent.ACTION_MOVE -> if (dragY >= 0 && Math.abs(y - dragY) >= 6) { dragged = true; scrollLicenses(if (y < dragY) LicenseText.STEP else -LicenseText.STEP); dragY = y }
                MotionEvent.ACTION_UP -> { if (dragY >= 0 && !dragged && y >= ZrScreens.LICENSE_BAR_Y) back(); dragY = -1 }
                MotionEvent.ACTION_CANCEL -> dragY = -1
            }
            return true
        }

        override fun onHit(id: Int) { selected = (id - ZrLayout.ID_ITEM).coerceIn(0, (items().size - 1).coerceAtLeast(0)); choose(selected) }
    }

    /** The second screen: the logo and the file status (or the steps before the first import). Idle: nothing here is touchable (ADR 0015). */
    private inner class LauncherCompanionView(context: Context) : NativeView(context, false) {
        private var lastFrameMs = 0L

        /** Steps the toy by the time since the last frame and asks for another frame while it is still moving. */
        fun advanceToy() {
            val now = SystemClock.uptimeMillis()
            toy.update(if (lastFrameMs == 0L) 16 else (now - lastFrameMs).toInt())
            lastFrameMs = if (toy.moving) now else 0L
            if (toy.moving) postInvalidateOnAnimation()
        }

        /** Touch only drives the toy (ADR 0015, 0017); nothing else on this screen is touchable. */
        override fun onTouchEvent(e: MotionEvent): Boolean {
            val art = ZrArtStore.art
            if (art == null || art.toyShips.isEmpty() || busy || mode != Mode.READY) return false
            val (x, y) = NativeFit.toCanvas(e.x, e.y, width, height, cw, ch)
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { if (!toy.down(x, y, e.eventTime)) return false; lastFrameMs = 0L }
                MotionEvent.ACTION_MOVE -> toy.move(x, y, e.eventTime)
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> toy.up(e.eventTime)
                else -> return true
            }
            invalidate(); return true
        }

        override fun paint(p: Pen, w: Int, h: Int) {
            val art = ZrArtStore.art
            val line = if (busy) message?.firstOrNull() else fileLine
            val footer = when {
                busy -> null
                mode == Mode.DAMAGED -> "GAME DATA DAMAGED"
                verified -> "FILES VERIFIED"
                mode == Mode.READY -> "FILES PRESENT"
                else -> null
            }
            when {
                mode != Mode.READY && !busy -> ZrScreens.ownCompanionSteps(p, w, h)
                art != null && art.toyShips.isNotEmpty() && !busy -> {
                    if (toy.shipCount != art.toyShips.size) toy = ShipToy(art.toyShips.size)
                    val f = ZrScreens.toyField(w, h)
                    toy.setField(f[0], f[1], f[2], f[3])
                    ZrScreens.toyCard(p, art, w, h, line, footer, toy)
                    advanceToy()
                }
                art != null -> ZrScreens.idleCard(p, art, w, h, line, footer)
                ZrArtStore.settled || mode != Mode.READY -> ZrScreens.ownCompanionStatus(p, w, h, line, footer)
            }
        }
    }

    // ---- import ----

    private fun pickFolder() = startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT_TREE), REQ_FOLDER)

    private fun pickZip() = startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*").putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")), REQ_ZIP)

    private fun pickSaveImport() = startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), REQ_SAVES_IN)

    private fun exportSaves() = startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/zip").putExtra(Intent.EXTRA_TITLE, SaveTransfer.suggestedName()), REQ_SAVES_OUT)

    @Suppress("OVERRIDE_DEPRECATION", "DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data
        if (resultCode != RESULT_OK || uri == null) return
        when (requestCode) {
            REQ_FOLDER -> runImport { SafTreeSource(this, uri) }
            REQ_ZIP -> runImport { SafZipSource(this, uri) }
            REQ_SAVES_OUT -> background("EXPORTING SAVES") { "EXPORTED ${SaveTransfer.export(this, paths, uri)} SAVE FILES" }
            REQ_SAVES_IN -> background("IMPORTING SAVES") { "IMPORTED ${SaveTransfer.import(this, paths, uri)} SAVE FILES. THE OLD SAVES WERE KEPT AS SAVES.PREVIOUS." }
        }
    }

    /** Debug builds only: `--es import_dir <folder>` imports a staged install without the picker, `--ez autoplay true` presses Play (used for device tests). */
    private fun handleDebugImport(i: Intent?) {
        if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE == 0) return
        if (i?.getBooleanExtra("autoplay", false) == true) { i.removeExtra("autoplay"); startActivity(Intent(this, GameActivity::class.java)); return }
        val dir = i?.getStringExtra("import_dir") ?: return
        i.removeExtra("import_dir")
        runImport { DirSource(File(dir)) }
    }

    private fun runImport(open: () -> ImportSource) {
        if (busy) return
        busy = true; confirmRemove = false
        setStatus("READING THE SOURCE...", false)
        thread(name = "import") {
            val msg = try {
                val source = open()
                try {
                    val plan = GameFiles.plan(source.list())
                    if (!plan.ok) throw io.github.twinportgames.zeroranger.data.MissingFilesException(plan.missing)
                    val target = paths.chooseStorage(plan.totalBytes)
                    val old = paths.readManifest()
                    paths.deleteManifest() // not playable until the new copy is proven good
                    var lastUi = 0L
                    val manifest = Importer(target.dir).import(source, plan, target.onSd, { p ->
                        val now = System.currentTimeMillis()
                        if (now - lastUi > 250) { lastUi = now; ui.post { setStatus("COPYING ${p.name.uppercase()}  (${p.fileIndex + 1}/${p.fileCount})\n${p.bytesDone / (1024 * 1024)} OF ${p.bytesTotal / (1024 * 1024)} MB") } }
                    })
                    paths.writeManifest(manifest)
                    if (old != null && old.dir != manifest.dir) File(old.dir).deleteRecursively()
                    "IMPORT DONE: ${manifest.files.size} FILES COPIED AND VERIFIED (SIZE + MD5) ON ${if (target.onSd) "THE SD CARD" else "INTERNAL STORAGE"}."
                } finally { (source as? AutoCloseable)?.close() }
            } catch (e: ImportException) {
                "IMPORT FAILED\n${e.message}".uppercase()
            } catch (e: Exception) {
                "IMPORT FAILED\n${e.javaClass.simpleName}: ${e.message}".uppercase()
            }
            ui.post { busy = false; if (msg.startsWith("IMPORT DONE")) { verified = true; ZrArtStore.reset() }; refresh(); setStatus(msg) }
        }
    }

    private fun verify() {
        val m = paths.readManifest() ?: return
        busy = true
        thread(name = "verify") {
            val problems = InstallVerifier.fullCheck(m) { name -> ui.post { setStatus("CHECKING ${name.uppercase()}...") } }
            ui.post { busy = false; verified = problems.isEmpty(); setStatus(if (problems.isEmpty()) "ALL ${m.files.size} FILES MATCH THEIR SIZE AND MD5." else "PROBLEMS\n" + problems.joinToString("\n").uppercase()) }
        }
    }

    private fun background(title: String, work: () -> String) {
        busy = true; setStatus("$title...")
        thread(name = "task") {
            val msg = try { work() } catch (e: Exception) { "FAILED: ${e.message}".uppercase() }
            ui.post { busy = false; setStatus(msg) }
        }
    }

    private fun removeData() {
        paths.readManifest()?.let { File(it.dir).deleteRecursively() }
        paths.deleteManifest(); confirmRemove = false; verified = false; page = Page.MAIN; selected = 0
        refresh(); setStatus("GAME DATA REMOVED. SAVES WERE KEPT.")
    }

    private companion object {
        var debugIntentHandled = false
        const val REQ_FOLDER = 1
        const val REQ_ZIP = 2
        const val REQ_SAVES_OUT = 3
        const val REQ_SAVES_IN = 4
    }
}
