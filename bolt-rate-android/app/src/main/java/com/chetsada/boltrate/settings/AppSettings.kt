package com.chetsada.boltrate.settings

import android.content.Context

enum class ButtonSize { SMALL, MEDIUM, LARGE }

interface SettingsStore {
    var buttonSize: ButtonSize
    var resultDurationSeconds: Int
    fun resetOverlayPosition()
}

class AppSettings(context: Context) : SettingsStore {
    private val preferences = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    override var buttonSize: ButtonSize
        get() = preferences.getString(KEY_BUTTON_SIZE, ButtonSize.MEDIUM.name)
            ?.let { runCatching { ButtonSize.valueOf(it) }.getOrNull() }
            ?: ButtonSize.MEDIUM
        set(value) {
            preferences.edit().putString(KEY_BUTTON_SIZE, value.name).apply()
        }

    override var resultDurationSeconds: Int
        get() = preferences.getInt(KEY_RESULT_DURATION, DEFAULT_DURATION_SECONDS)
        set(value) {
            preferences.edit().putInt(KEY_RESULT_DURATION, value.coerceIn(3, 6)).apply()
        }

    var overlayXFraction: Float
        get() = preferences.getFloat(KEY_OVERLAY_X, DEFAULT_OVERLAY_X)
        set(value) {
            preferences.edit().putFloat(KEY_OVERLAY_X, value.coerceIn(0f, 1f)).apply()
        }

    var overlayYFraction: Float
        get() = preferences.getFloat(KEY_OVERLAY_Y, DEFAULT_OVERLAY_Y)
        set(value) {
            preferences.edit().putFloat(KEY_OVERLAY_Y, value.coerceIn(0f, 1f)).apply()
        }

    override fun resetOverlayPosition() {
        preferences.edit()
            .remove(KEY_OVERLAY_X)
            .remove(KEY_OVERLAY_Y)
            .apply()
    }

    private companion object {
        const val PREFERENCES_NAME = "driver_rate_settings"
        const val KEY_BUTTON_SIZE = "button_size"
        const val KEY_RESULT_DURATION = "result_duration_seconds"
        const val KEY_OVERLAY_X = "overlay_x_fraction"
        const val KEY_OVERLAY_Y = "overlay_y_fraction"
        const val DEFAULT_DURATION_SECONDS = 4
        const val DEFAULT_OVERLAY_X = 0f
        const val DEFAULT_OVERLAY_Y = .45f
    }
}
