package io.github.twinportgames.zeroranger.engine

import android.util.Log
import android.view.Surface
import net.perfectdreams.butterscotch.android.ButterscotchNative
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.Future

/** One numeric element of a global 1D array. */
data class ArrayProbe(val variableName: String, val index: Int)

/** One numeric element of a ds_list held in a global (patch 0019). Index -1 reads the list's size. */
data class ListProbe(val variableName: String, val index: Int)

/** One numeric element of a 1D array in a self variable of an object's first live instance. */
data class ObjectArrayProbe(val objectName: String, val variableName: String, val index: Int)

/** A numeric self variable of an object's first live instance, read from the running game. */
data class ObjectVarProbe(val objectName: String, val variableName: String, val visibleOnly: Boolean = false)

/** A string the game holds (patch 0025): a global when [objectName] is null, else a self variable of that object's first live instance. */
data class StringProbe(val objectName: String?, val variableName: String, val visibleOnly: Boolean = false)

/**
 * What the render thread publishes for the UI. [globals] and [objectVars] line up with the probes the host was built with
 * (NaN when unavailable); [presence] holds the live instance counts of the presence objects, in order.
 */
data class RunnerSnapshot(
    val fps: Int = 0,
    val roomIndex: Int = -1,
    val globals: DoubleArray = DoubleArray(0),
    val arrays: DoubleArray = DoubleArray(0),
    val objectVars: DoubleArray = DoubleArray(0),
    val objectArrays: DoubleArray = DoubleArray(0),
    val presence: IntArray = IntArray(0),
    val lists: DoubleArray = DoubleArray(0),
    /** One entry per string probe, null when the game has no such string right now. */
    val strings: List<String?> = emptyList(),
)

/**
 * Owns the EGL context and the single render thread, runs the Butterscotch loop and applies the queued gamepad events.
 * Everything that touches libbutterscotch happens on that thread (the native runner is not thread-safe).
 *
 * Lifecycle: [startRenderLoop] on surfaceCreated, [stopRenderLoop] on surfaceDestroyed (runner and GL context survive),
 * [shutdown] when the activity is destroyed (tears the runner down so a later start works).
 */
class RunnerHost(
    private val dataWinPath: String,
    private val savesPath: String,
    private val logPath: String,
    private val globalNames: List<String> = emptyList(),
    private val arrayProbes: List<ArrayProbe> = emptyList(),
    private val objectProbes: List<ObjectVarProbe> = emptyList(),
    private val objectArrayProbes: List<ObjectArrayProbe> = emptyList(),
    private val presenceObjects: List<String> = emptyList(),
    private val listProbes: List<ListProbe> = emptyList(),
    private val listener: Listener,
    /** Globals (by name) that change every frame and only need showing a few times a second, such as the stage clock. They never trigger a publish on their own between [SLOW_EVERY] frames. */
    private val slowGlobals: Set<String> = emptySet(),
    private val stringProbes: List<StringProbe> = emptyList(),
) : GamepadSink {
    interface Listener {
        /** The game asked to exit (game_end). Called on the render thread. */
        fun onGameExited()
        /** The runner could not start. Called on the render thread. */
        fun onStartFailed()
        /** A probed value changed (or the fps figure did): [RunnerHost.snapshot] holds the new values. Called on the render thread right after the step; post to the UI thread from here. */
        fun onSnapshotChanged() {}
    }

    private val exec: ExecutorService = Executors.newSingleThreadExecutor { Thread(it, "ButterscotchGL") }
    private val egl = EglHost()
    private val queue = ConcurrentLinkedQueue<Runnable>()
    @Volatile private var looping = false
    @Volatile var paused = false
    @Volatile var snapshot = RunnerSnapshot()
        private set
    private var loop: Future<*>? = null
    private var runnerStarted = false
    private var holdsGate = false
    @Volatile private var closed = false

    // ---- thread-safe input; applied between beginFrame and stepAndDraw ----
    override fun gamepadConnected(slot: Int, name: String?) { queue.add(Runnable { ButterscotchNative.gamepadConnected(slot, name) }) }
    override fun gamepadDisconnected(slot: Int) { queue.add(Runnable { ButterscotchNative.gamepadDisconnected(slot) }) }
    override fun gamepadButton(slot: Int, button: Int, isDown: Boolean) { queue.add(Runnable { ButterscotchNative.gamepadButton(slot, button, isDown) }) }
    override fun gamepadAxis(slot: Int, axis: Int, value: Float) { queue.add(Runnable { ButterscotchNative.gamepadAxis(slot, axis, value) }) }

    // ---- sprite frames, decoded from the user's own data.win on the render thread; nothing is stored on disk ----
    private val spriteCache = java.util.concurrent.ConcurrentHashMap<Long, ByteArray>()
    private val spriteRequested = java.util.concurrent.ConcurrentHashMap.newKeySet<Long>()

    /**
     * The RGBA pixels of one sprite frame as `8 header bytes (width, height, little-endian int32) + width*height*4`, or null
     * while not loaded yet (the first call queues the load on the render thread) or when the game has no such frame.
     */
    fun spriteFrameRgba(sprite: Int, frame: Int): ByteArray? {
        val key = sprite.toLong() shl 20 or frame.toLong()
        spriteCache[key]?.let { return it.takeIf { b -> b.isNotEmpty() } }
        if (!closed && spriteRequested.add(key)) queue.add(Runnable { spriteCache[key] = ButterscotchNative.copySpriteFrameRgba(sprite, frame) ?: ByteArray(0) })
        return null
    }

    /**
     * Runs a GML script of the game by name on the render thread, between frames, and waits up to [timeoutMs] for it. Used to run
     * the game's own save script when the app is stopped (the game otherwise saves only when it ends). False when it did not run.
     */
    fun runScript(name: String, timeoutMs: Long = 2000): Boolean {
        if (closed || !runnerStarted) return false
        val done = java.util.concurrent.CountDownLatch(1)
        var ran = false
        val job = Runnable { try { ran = ButterscotchNative.callScript(name) } finally { done.countDown() } }
        if (loop?.isDone == false) queue.add(job) else exec.submit(job)
        return done.await(timeoutMs, java.util.concurrent.TimeUnit.MILLISECONDS) && ran
    }

    fun onSurfaceResized(width: Int, height: Int) { if (!closed) exec.submit { egl.updateSize(width, height) } }

    fun startRenderLoop(surface: Surface) {
        if (closed) return
        check(loop == null) { "render loop already running" }
        looping = true
        loop = exec.submit { runLoop(surface) }
    }

    /** Blocks until the loop has left the surface (the surface must not be used after surfaceDestroyed returns). */
    fun stopRenderLoop() {
        looping = false
        loop?.get()
        loop = null
    }

    /**
     * Stops the loop and tears the runner and the GL context down. Safe to call from any thread and more than once; a game
     * save is synchronous inside a frame, so stopping between frames never leaves a save half written. A later [RunnerHost]
     * waits for this to finish before it starts its own runner (the native runner is a singleton).
     */
    fun shutdown() {
        if (closed) return
        closed = true
        Log.w(TAG, "shutdown begin")
        stopRenderLoop()
        exec.submit {
            if (runnerStarted) {
                ButterscotchNative.stopRunner()
                runnerStarted = false
            }
            egl.teardown()
            if (holdsGate) { ButterscotchNative.setActiveLogFile(null); releaseGate() }
        }.get()
        exec.shutdown()
        Log.w(TAG, "shutdown done")
    }

    private fun runLoop(surface: Surface) {
        try {
            if (!egl.bindWindow(surface)) { Log.e(TAG, "EGL bind failed"); return }
            if (!runnerStarted) {
                // The native runner and its log file are process-wide singletons: wait for a previous host (an activity that
                // is still finishing) to tear its runner down before starting ours.
                if (!gate.tryAcquire(15, java.util.concurrent.TimeUnit.SECONDS)) { Log.e(TAG, "previous runner never shut down"); listener.onStartFailed(); return }
                holdsGate = true
                ButterscotchNative.setActiveLogFile(logPath)
                // osType 0 = Windows: the value the stock app reports, and what V3/V4 ran with.
                if (!ButterscotchNative.startRunner(dataWinPath, savesPath, 0, 0)) {
                    Log.e(TAG, "startRunner failed for $dataWinPath")
                    ButterscotchNative.setActiveLogFile(null)
                    releaseGate()
                    listener.onStartFailed()
                    return
                }
                runnerStarted = true
            }
            var last = System.nanoTime()
            var audioOn = false
            var frames = 0
            var fpsFrames = 0
            var fpsSince = last
            var fps = 0
            while (looping && egl.hasSurface) {
                if (paused) {
                    ButterscotchNative.suspendAudio(); audioOn = false
                    drainInput() // keep connect/disconnect order while the game is parked
                    while (paused && looping) { drainInput(); Thread.sleep(30) } // queued host calls (saveNow) still run while parked
                    last = System.nanoTime() // no giant delta_time spike after resuming
                    if (!looping) break
                }
                if (!audioOn) { ButterscotchNative.resumeAudio(); audioOn = true }
                val start = System.nanoTime()
                val dt = ((start - last) / 1_000_000_000.0).toFloat()
                last = start
                ButterscotchNative.beginFrame()
                drainInput()
                val status = ButterscotchNative.stepAndDraw(egl.width, egl.height, dt)
                when (status) {
                    ButterscotchNative.CONTINUE, ButterscotchNative.CONTINUE_NO_SWAP -> {
                        if (status == ButterscotchNative.CONTINUE) { egl.swapBuffers(); fpsFrames++ }
                        frames++
                        if (status == ButterscotchNative.CONTINUE) {
                            val now = System.nanoTime()
                            if (now - fpsSince >= 500_000_000L) {
                                fps = (fpsFrames * 1_000_000_000L / (now - fpsSince)).toInt()
                                fpsFrames = 0; fpsSince = now
                            }
                        }
                        if (readProbes(frames, fps)) listener.onSnapshotChanged()
                        val hz = ButterscotchNative.getTargetFrameHz().toLong()
                        if (hz > 0) pace(start + 1_000_000_000L / hz)
                    }
                    else -> { listener.onGameExited(); break }
                }
            }
        } catch (t: Throwable) {
            Log.e(TAG, "render loop crashed", t)
        } finally {
            egl.unbindWindow()
            if (runnerStarted) ButterscotchNative.suspendAudio()
        }
    }

    // ---- probes: read once per game step into reused arrays; a new snapshot is built (and the UI told) only when something changed ----
    private val curG = DoubleArray(globalNames.size); private val prevG = DoubleArray(globalNames.size) { Double.NaN }
    private val curA = DoubleArray(arrayProbes.size); private val prevA = DoubleArray(arrayProbes.size) { Double.NaN }
    private val curV = DoubleArray(objectProbes.size); private val prevV = DoubleArray(objectProbes.size) { Double.NaN }
    private val curO = DoubleArray(objectArrayProbes.size); private val prevO = DoubleArray(objectArrayProbes.size) { Double.NaN }
    private val curP = IntArray(presenceObjects.size); private val prevP = IntArray(presenceObjects.size) { -1 }
    private val curL = DoubleArray(listProbes.size); private val prevL = DoubleArray(listProbes.size) { Double.NaN }
    private val curS = arrayOfNulls<String>(stringProbes.size); private val prevS = arrayOfNulls<String>(stringProbes.size)
    private val slowIdx = BooleanArray(globalNames.size) { globalNames[it] in slowGlobals }
    private var publishedFps = -1
    private var publishedRoom = Int.MIN_VALUE

    /** Reads every probe (a few native lookups, no allocation) and publishes a snapshot when a value changed. Render thread, right after the step. */
    private fun readProbes(frame: Int, fps: Int): Boolean {
        for (i in curG.indices) curG[i] = ButterscotchNative.peekGlobalReal(globalNames[i])
        for (i in curA.indices) curA[i] = arrayProbes[i].let { ButterscotchNative.peekGlobalArrayReal(it.variableName, it.index) }
        for (i in curV.indices) curV[i] = objectProbes[i].let { if (it.visibleOnly) ButterscotchNative.peekVisibleObjectReal(it.objectName, it.variableName) else ButterscotchNative.peekObjectReal(it.objectName, it.variableName) }
        for (i in curO.indices) curO[i] = objectArrayProbes[i].let { ButterscotchNative.peekObjectArrayReal(it.objectName, it.variableName, it.index) }
        for (i in curP.indices) curP[i] = ButterscotchNative.countObjectInstances(presenceObjects[i])
        for (i in curL.indices) curL[i] = listProbes[i].let { ButterscotchNative.peekGlobalListReal(it.variableName, it.index) }
        for (i in curS.indices) curS[i] = stringProbes[i].let { if (it.objectName == null) ButterscotchNative.peekGlobalString(it.variableName) else if (it.visibleOnly) ButterscotchNative.peekVisibleObjectString(it.objectName, it.variableName) else ButterscotchNative.peekObjectString(it.objectName, it.variableName) }
        val room = ButterscotchNative.getCurrentRoomIndex()
        val fast = ProbeDiff.differs(curA, prevA) || ProbeDiff.differs(curV, prevV) || ProbeDiff.differs(curO, prevO) ||
            ProbeDiff.differs(curP, prevP) || ProbeDiff.differs(curL, prevL) || ProbeDiff.differs(curS, prevS) || ProbeDiff.differs(curG, prevG, slowIdx, false) ||
            fps != publishedFps || room != publishedRoom
        val slow = frame % SLOW_EVERY == 0 && ProbeDiff.differs(curG, prevG, slowIdx, true)
        if (!fast && !slow) return false
        curG.copyInto(prevG); curA.copyInto(prevA); curV.copyInto(prevV); curO.copyInto(prevO); curP.copyInto(prevP); curL.copyInto(prevL); curS.copyInto(prevS)
        publishedFps = fps; publishedRoom = room
        snapshot = RunnerSnapshot(fps, room, curG.copyOf(), curA.copyOf(), curV.copyOf(), curO.copyOf(), curP.copyOf(), curL.copyOf(), curS.toList())
        return true
    }

    private fun drainInput() {
        while (true) (queue.poll() ?: break).run()
    }

    private fun pace(deadline: Long) {
        val remaining = deadline - System.nanoTime()
        if (remaining > 2_000_000L) Thread.sleep((remaining - 1_000_000L) / 1_000_000L)
        while (System.nanoTime() < deadline) { /* spin the last millisecond */ }
    }

    companion object {
        private const val TAG = "RunnerHost"
        /** The slow probes (the stage clock) are published at most this often, in frames. */
        const val SLOW_EVERY = 6
        /** One runner at a time per process. */
        private val gate = java.util.concurrent.Semaphore(1)
    }

    /** [shutdown] on a background thread, so closing the activity never blocks the UI thread. */
    fun shutdownAsync() { Thread({ shutdown() }, "RunnerShutdown").start() }

    private fun releaseGate() { if (holdsGate) { holdsGate = false; gate.release() } }
}

/** Change tests for the probe arrays: NaN equals NaN, nothing is allocated. */
object ProbeDiff {
    fun differs(a: DoubleArray, b: DoubleArray): Boolean {
        for (i in a.indices) if (a[i].toRawBits() != b[i].toRawBits() && !(a[i].isNaN() && b[i].isNaN())) return true
        return false
    }
    fun differs(a: IntArray, b: IntArray): Boolean {
        for (i in a.indices) if (a[i] != b[i]) return true
        return false
    }
    fun differs(a: Array<String?>, b: Array<String?>): Boolean {
        for (i in a.indices) if (a[i] != b[i]) return true
        return false
    }
    /** Only the entries whose [mask] equals [want] are compared. */
    fun differs(a: DoubleArray, b: DoubleArray, mask: BooleanArray, want: Boolean): Boolean {
        for (i in a.indices) if (mask[i] == want && a[i].toRawBits() != b[i].toRawBits() && !(a[i].isNaN() && b[i].isNaN())) return true
        return false
    }
}
