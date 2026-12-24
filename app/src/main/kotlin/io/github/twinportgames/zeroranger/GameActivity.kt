package io.github.twinportgames.zeroranger

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.hardware.display.DisplayManager
import android.hardware.input.InputManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.Display
import android.view.Gravity
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.Toast
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import androidx.drawerlayout.widget.DrawerLayout
import io.github.twinportgames.companionfocus.CompanionHost as CompanionCover
import io.github.twinportgames.core.ControlRotation
import io.github.twinportgames.core.MenuModel
import io.github.twinportgames.zeroranger.data.InstallVerifier
import io.github.twinportgames.zeroranger.data.StaleSettings
import io.github.twinportgames.zeroranger.engine.GamepadRouter
import io.github.twinportgames.zeroranger.engine.Pad
import io.github.twinportgames.zeroranger.engine.RunnerHost
import java.io.File

/**
 * Runs ZeroRanger through the Butterscotch runner. The controller reaches the game as a real gamepad (gamepad_*, ADR 0014)
 * so the game shows its own controller prompts. The companion screen is a Presentation on a second display (ADR 0003) or a
 * drawer in single-screen mode. Back (the Android button, not a controller button) opens an in-app menu; only "Quit to launcher" leaves.
 */
class GameActivity : Activity(), RunnerHost.Listener {
    private lateinit var paths: AppPaths
    private lateinit var settings: Settings
    private lateinit var dm: DisplayManager
    private var runner: RunnerHost? = null
    private var router: GamepadRouter? = null
    private var companion: ZrCompanion? = null
    private var rotatingSink: RotatingGamepadSink? = null
    /** The companion window on the second display and the focus guard (twinport-companion-focus). */
    private var cover: CompanionCover? = null
    private var started = false
    private var drawer: DrawerLayout? = null
    private var drawerHost: FrameLayout? = null
    private var surfaceHolder: FrameLayout? = null
    private var gameSurface: SurfaceView? = null
    private val handler = Handler(Looper.getMainLooper())
    private var gameAngle = Double.NaN
    private var lastLoggedAngle = ""

    private val menuModel = MenuModel(4)
    private lateinit var menu: PauseView
    private var menuItems: List<String> = emptyList()
    private var menuOpen = false
    private var menuPage = Page.MAIN
    private var lastBackAt = 0L
    private var navHatY = 0
    private val backCallback = OnBackInvokedCallback { handleBack() }

    private enum class Page { MAIN, SETTINGS }

    private val pushPending = java.util.concurrent.atomic.AtomicBoolean(false)
    private val pusher = Runnable { pushPending.set(false); pushSnapshot() }

    /** Render thread, right after a step that changed a probed value: one UI post at a time, so the companion redraws within a frame. */
    override fun onSnapshotChanged() { if (pushPending.compareAndSet(false, true)) handler.post(pusher) }

    private val poller = object : Runnable {
        override fun run() { pushSnapshot(); handler.postDelayed(this, 400) }
    }

    private fun pushSnapshot() {
            runner?.let { r ->
                val snap = r.snapshot
                // The game's own screen orientation (global.tate_angle) drives the controller rotation and the companion's turn.
                val angle = ZrProbes.tateAngle(snap.globals)
                if (angle.toString() != lastLoggedAngle) { lastLoggedAngle = angle.toString(); Log.i("ZeroRanger", "game screen angle (global.tate_angle) = $angle") }
                gameAngle = angle
                applyRotation()
                companion?.onSnapshot(snap)
            }
    }

    private val host = { wide: Boolean ->
        object : CompanionHost {
            override val wide = wide
            override fun fpsEnabled() = settings.fpsCounter
            override fun setFpsEnabled(enabled: Boolean) { settings.fpsCounter = enabled }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        paths = AppPaths(this)
        settings = Settings(SharedPrefsStore(this))
        val manifest = paths.readManifest()
        val problems = manifest?.let { InstallVerifier.quickCheck(it) } ?: listOf("no game data imported")
        if (manifest == null || problems.isNotEmpty()) {
            Toast.makeText(this, "Game data problem: ${problems.joinToString("; ")}. Import again from the launcher.", Toast.LENGTH_LONG).show()
            finish(); return
        }
        paths.activeSlotDir.mkdirs(); paths.logFile.parentFile?.mkdirs()
        // A controls file written by a runner without event_perform_object would keep the controls dead (see StaleSettings).
        StaleSettings.clean(paths.activeSlotDir)
        val r = RunnerHost(
            File(manifest.dir, "data.win").path, paths.activeSlotDir.path, paths.logFile.path,
            ZrProbes.GLOBALS, ZrProbes.ARRAYS, ZrProbes.OBJECT_VARS, ZrProbes.OBJECT_ARRAYS, ZrProbes.PRESENCE, ZrProbes.LISTS, this, ZrProbes.SLOW_GLOBALS, ZrProbes.STRINGS,
        )
        runner = r
        // The companion's art (weapon icons, fonts, emblem) is read from the user's own data.win, off the render thread; nothing is stored.
        ZrArtStore.ensure(File(manifest.dir, "data.win").path) { runOnUiThread { companion?.refreshArt() } }
        rotatingSink = RotatingGamepadSink(r)
        router = GamepadRouter(rotatingSink!!)
        dm = getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(0xFF000000.toInt())) // the DeviceDefault theme's window background is dark grey and shows around and behind the pause menu

        val surface = SurfaceView(this)
        gameSurface = surface
        surface.holder.addCallback(object : SurfaceHolder.Callback {
            override fun surfaceCreated(holder: SurfaceHolder) { r.startRenderLoop(holder.surface) }
            override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) { r.onSurfaceResized(width, height) }
            override fun surfaceDestroyed(holder: SurfaceHolder) { r.stopRenderLoop() }
        })
        val frame = FrameLayout(this)
        frame.setBackgroundColor(0xFF000000.toInt())
        frame.addView(surface, FrameLayout.LayoutParams(-1, -1))
        surfaceHolder = frame

        menu = PauseView().also { it.visibility = View.GONE; it.setBackgroundColor(0xFF000000.toInt()) }
        frame.addView(menu, FrameLayout.LayoutParams(-1, -1))

        val dl = DrawerLayout(this)
        dl.addView(frame, DrawerLayout.LayoutParams(-1, -1))
        val panel = FrameLayout(this).apply { setBackgroundColor(0xFF000000.toInt()) }
        dl.addView(panel, DrawerLayout.LayoutParams((380 * resources.displayMetrics.density).toInt(), -1, Gravity.END))
        drawer = dl; drawerHost = panel
        setContentView(dl)

        window.setDecorFitsSystemWindows(false)
        window.insetsController?.let {
            it.hide(WindowInsets.Type.systemBars())
            it.systemBarsBehavior = android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }

        (getSystemService(Context.INPUT_SERVICE) as InputManager).registerInputDeviceListener(router!!.listener, handler)
        cover = CompanionCover(
            this,
            content = { p -> ZrCompanion(p.context, host(true)).also { companion = it; it.setAngle(gameAngle) }.view },
            onChanged = ::onCompanionChanged,
        )
        router!!.refresh()
        if (Build.VERSION.SDK_INT >= 33) onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, backCallback)
    }

    // ---- RunnerHost.Listener (render thread) ----
    override fun onGameExited() { runOnUiThread { finish() } }
    override fun onStartFailed() { runOnUiThread { Toast.makeText(this, "The game could not start. See logs/latest.log in the app folder.", Toast.LENGTH_LONG).show(); finish() } }

    /** The controller rotation and the companion's turn both follow the game's own orientation. */
    private fun applyRotation() {
        rotatingSink?.setRotation(ControlRotation.forGameAngle(gameAngle))
        companion?.setAngle(gameAngle)
    }

    // ---- companion screen ----

    /**
     * The companion window came up on the second display (dual-screen mode: the drawer is locked away) or is not up (single-screen
     * mode: the companion lives in the drawer). Called by the cover whenever that changes, also when the activity stops.
     */
    private fun onCompanionChanged(dual: Boolean) {
        drawerHost?.removeAllViews()
        surfaceHolder?.let { f -> f.findViewWithTag<View>("tab")?.let { f.removeView(it) } }
        if (dual) { drawer?.closeDrawers(); drawer?.setDrawerLockMode(DrawerLayout.LOCK_MODE_LOCKED_CLOSED); return }
        if (!started) return // stopped: nothing is shown anywhere until the next start
        drawer?.setDrawerLockMode(DrawerLayout.LOCK_MODE_UNLOCKED)
        val c = ZrCompanion(this, host(false)); companion = c
        drawerHost?.addView(c.view, ViewGroup.LayoutParams(-1, -1))
        addDrawerTab()
    }

    /** A small tab on the game view opens the drawer in single-screen mode. */
    private fun addDrawerTab() {
        val frame = surfaceHolder ?: return
        frame.findViewWithTag<View>("tab")?.let { frame.removeView(it) }
        val tab = io.github.twinportgames.core.PixelButton(this, { "CONTROLS" }) { drawer?.openDrawer(Gravity.END) }
        tab.tag = "tab"; tab.textScale = 1; tab.filled = true
        tab.applyStyle(ZrStyle.create(resources.displayMetrics.density))
        frame.addView(tab, FrameLayout.LayoutParams((120 * resources.displayMetrics.density).toInt(), (36 * resources.displayMetrics.density).toInt(), Gravity.TOP or Gravity.END))
        frame.removeView(menu); frame.addView(menu, FrameLayout.LayoutParams(-1, -1)) // keep the menu above the tab
    }

    /** Any focus change releases every held button so none stays stuck in the game (ADR 0015). */
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        cover?.onWindowFocusChanged(hasFocus)
        router?.releaseAll()
        if (hasFocus && !menuOpen) router?.refresh()
    }

    // ---- input ----

    private fun isPhysicalPad(e: KeyEvent) = e.deviceId >= 0 && e.source and (InputDevice.SOURCE_GAMEPAD or InputDevice.SOURCE_JOYSTICK) != 0

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        return super.dispatchTouchEvent(ev)
    }

    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        cover?.trackKey(e)
        if (e.keyCode == KeyEvent.KEYCODE_BACK) return super.dispatchKeyEvent(e)
        if (menuOpen) return menuKey(e)
        // ADR 0015: every controller button goes to the game, Select included. Only the Android Back button opens our menu.
        if (router?.handleKeyEvent(e) == true) return true
        return super.dispatchKeyEvent(e)
    }

    override fun dispatchGenericMotionEvent(ev: MotionEvent): Boolean {
        cover?.trackMotion(ev)
        if (ev.source and InputDevice.SOURCE_JOYSTICK != 0 && ev.actionMasked == MotionEvent.ACTION_MOVE) {
            if (menuOpen) {
                val y = ev.getAxisValue(MotionEvent.AXIS_HAT_Y).let { if (it == 0f) ev.getAxisValue(MotionEvent.AXIS_Y) else it }
                val dir = if (y > 0.6f) 1 else if (y < -0.6f) -1 else 0
                if (dir != navHatY) { navHatY = dir; if (dir != 0) moveMenu(dir) }
                return true
            }
            if (router?.handleMotionEvent(ev) == true) return true
        }
        return super.dispatchGenericMotionEvent(ev)
    }

    // ---- in-app menu ----

    private fun fpsLabel() = "FPS: ${if (settings.fpsCounter) "ON" else "OFF"}"

    /** The pause menu: the launcher's native-style picture (the game's logo, emblem and menu frame, one 240x320 canvas) over the paused game. */
    private inner class PauseView : NativeView(this@GameActivity, true) {
        override fun paint(p: Pen, w: Int, h: Int) {
            val art = ZrArtStore.art
            if (art != null) ZrScreens.launcher(p, art, ZrScreens.Menu(menuItems, menuModel.selected), null, null, "PAUSED")
            else ZrScreens.ownMenu(p, "ZERORANGER", "PAUSED", menuItems, menuModel.selected, emptyList(), 0, null)
        }

        override fun onHit(id: Int) { val i = (id - ZrLayout.ID_ITEM).coerceIn(0, (menuItems.size - 1).coerceAtLeast(0)); menuModel.select(i); chooseMenu(i) }
    }

    private fun showPage(page: Page) {
        menuPage = page
        menuItems = when (page) {
            Page.MAIN -> listOf("RESUME", "SETTINGS", "SAVE EXPORT", "TO LAUNCHER")
            Page.SETTINGS -> listOf(fpsLabel(), "BACK")
        }
        menuModel.count = menuItems.size
        menuModel.reset(); menu.invalidate()
    }

    private fun openMenu() {
        if (menuOpen) return
        menuOpen = true
        router?.releaseAll() // nothing stays held in the game while the menu is up
        runner?.paused = true
        companion?.setMenuOpen(true)
        drawer?.closeDrawers()
        showPage(Page.MAIN)
        menu.visibility = View.VISIBLE
    }

    private fun closeMenu() {
        if (!menuOpen) return
        menuOpen = false
        menu.visibility = View.GONE
        router?.refresh()
        runner?.paused = false
        companion?.setMenuOpen(false)
    }

    private fun moveMenu(delta: Int) { menuModel.move(delta); menu.invalidate() }

    private fun chooseMenu(index: Int) {
        when (menuPage) {
            Page.MAIN -> when (index) {
                0 -> closeMenu()
                1 -> showPage(Page.SETTINGS)
                2 -> startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/zip").putExtra(Intent.EXTRA_TITLE, SaveTransfer.suggestedName()), REQ_EXPORT)
                3 -> finish()
            }
            Page.SETTINGS -> when (index) {
                0 -> { settings.fpsCounter = !settings.fpsCounter; menuItems = listOf(fpsLabel(), "BACK"); menu.invalidate() }
                1 -> showPage(Page.MAIN)
            }
        }
    }

    /** A and Enter choose, B closes (or goes back a page), D-pad moves. */
    private fun menuKey(e: KeyEvent): Boolean {
        if (e.action != KeyEvent.ACTION_DOWN) return true
        when (e.keyCode) {
            KeyEvent.KEYCODE_DPAD_UP -> moveMenu(-1)
            KeyEvent.KEYCODE_DPAD_DOWN -> moveMenu(1)
            KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_DPAD_CENTER -> if (e.repeatCount == 0) chooseMenu(menuModel.selected)
            KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BUTTON_START, KeyEvent.KEYCODE_BUTTON_SELECT ->
                if (e.repeatCount == 0) { if (menuPage == Page.SETTINGS) showPage(Page.MAIN) else closeMenu() }
        }
        return true
    }

    /** Back opens the menu, and closes it again. */
    private fun handleBack() {
        val now = SystemClock.uptimeMillis()
        if (now - lastBackAt < 250) return // one press can arrive through both back paths
        lastBackAt = now
        if (menuOpen) { if (menuPage == Page.SETTINGS) showPage(Page.MAIN) else closeMenu() } else openMenu()
    }

    @Suppress("OVERRIDE_DEPRECATION", "DEPRECATION")
    override fun onBackPressed() = handleBack()

    @Suppress("OVERRIDE_DEPRECATION", "DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_EXPORT && resultCode == RESULT_OK && data?.data != null) {
            val msg = try { "Exported ${SaveTransfer.export(this, paths, data.data!!)} save files." } catch (e: Exception) { "Export failed: ${e.message}" }
            Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
        }
    }

    // ---- lifecycle ----

    override fun onTopResumedActivityChanged(isTop: Boolean) {
        super.onTopResumedActivityChanged(isTop)
        cover?.onTopResumedActivityChanged(isTop)
    }

    override fun onStart() { super.onStart(); started = true; cover?.onStart() }

    override fun onPause() {
        super.onPause()
        cover?.onPause()
        runner?.paused = true
        router?.releaseAll()
    }

    override fun onResume() {
        super.onResume()
        cover?.onResume()
        router?.refresh()
        runner?.paused = menuOpen
        handler.removeCallbacks(poller); handler.post(poller)
    }

    /** The game saves only when it ends; a stopped app can be killed, so run its own save script (save_fb, what its Game End handler ends with) now. */
    override fun onStop() {
        super.onStop(); started = false; cover?.onStop(); handler.removeCallbacks(poller) // the companion window leaves the second display: nothing of ours covers it after Home
        val ran = runner?.runScript("save_fb") ?: false
        android.util.Log.i("ZeroRanger", "save on stop: ${if (ran) "ran save_fb" else "not run"}")
    }

    override fun onDestroy() {
        handler.removeCallbacks(poller)
        router?.let { (getSystemService(Context.INPUT_SERVICE) as InputManager).unregisterInputDeviceListener(it.listener) }
        if (Build.VERSION.SDK_INT >= 33) onBackInvokedDispatcher.unregisterOnBackInvokedCallback(backCallback)
        cover?.onFinish()
        runner?.shutdownAsync() // stops the runner off the UI thread; a later Play waits for it
        super.onDestroy()
    }

    private companion object { const val REQ_EXPORT = 1 }
}
