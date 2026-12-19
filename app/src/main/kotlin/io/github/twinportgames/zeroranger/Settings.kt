package io.github.twinportgames.zeroranger

import android.content.Context
import io.github.twinportgames.core.ControlRotation
import io.github.twinportgames.core.TouchControlsMode

/** Minimal key-value backend, so settings can be tested without Android. */
interface KeyValueStore {
    fun getString(key: String): String?
    fun putString(key: String, value: String)
    fun getBoolean(key: String, default: Boolean): Boolean
    fun putBoolean(key: String, value: Boolean)
}

class SharedPrefsStore(context: Context) : KeyValueStore {
    private val sp = context.getSharedPreferences("zeroranger", Context.MODE_PRIVATE)
    override fun getString(key: String) = sp.getString(key, null)
    override fun putString(key: String, value: String) { sp.edit().putString(key, value).apply() }
    override fun getBoolean(key: String, default: Boolean) = sp.getBoolean(key, default)
    override fun putBoolean(key: String, value: Boolean) { sp.edit().putBoolean(key, value).apply() }
}

/** App settings: touch controls (Auto/On/Off), the FPS counter and TATE control rotation. The first two and "follow" live in the launcher and the in-game menu. */
class Settings(private val store: KeyValueStore) {
    var touchControls: TouchControlsMode
        get() = TouchControlsMode.parse(store.getString(KEY_TOUCH))
        set(v) = store.putString(KEY_TOUCH, v.name)

    var fpsCounter: Boolean
        get() = store.getBoolean(KEY_FPS, false)
        set(v) = store.putBoolean(KEY_FPS, v)

    /** The TATE controls toggle (companion screen): used while [followGameRotation] is off. */
    var controlRotation: ControlRotation
        get() = ControlRotation.parse(store.getString(KEY_ROTATION))
        set(v) = store.putString(KEY_ROTATION, v.name)

    /** "Controls follow screen rotation": take the rotation from the game's own orientation setting. Off by default. */
    var followGameRotation: Boolean
        get() = store.getBoolean(KEY_FOLLOW, false)
        set(v) = store.putBoolean(KEY_FOLLOW, v)

    private companion object {
        const val KEY_ROTATION = "control_rotation"
        const val KEY_FOLLOW = "follow_game_rotation"
        const val KEY_TOUCH = "touch_controls"
        const val KEY_FPS = "fps_counter"
    }
}
