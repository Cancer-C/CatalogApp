package com.example.avcatalog.data

import android.content.Context

data class PlayerGestureConfig(
    val rewindSeconds: Int = 30,
    val forwardSeconds: Int = 30,
    val pauseOnDoubleTap: Boolean = false
)

object PlayerGesturePrefs {
    private const val PREFS_NAME = "player_gesture_prefs"
    private const val KEY_REWIND_SEC = "rewind_seconds"
    private const val KEY_FORWARD_SEC = "forward_seconds"
    private const val KEY_PAUSE_DOUBLE_TAP = "pause_on_double_tap"

    fun load(context: Context): PlayerGestureConfig {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return PlayerGestureConfig(
            rewindSeconds = prefs.getInt(KEY_REWIND_SEC, 30).coerceIn(1, 300),
            forwardSeconds = prefs.getInt(KEY_FORWARD_SEC, 30).coerceIn(1, 300),
            pauseOnDoubleTap = prefs.getBoolean(KEY_PAUSE_DOUBLE_TAP, false)
        )
    }

    fun save(context: Context, config: PlayerGestureConfig) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putInt(KEY_REWIND_SEC, config.rewindSeconds.coerceIn(1, 300))
            .putInt(KEY_FORWARD_SEC, config.forwardSeconds.coerceIn(1, 300))
            .putBoolean(KEY_PAUSE_DOUBLE_TAP, config.pauseOnDoubleTap)
            .apply()
    }
}
