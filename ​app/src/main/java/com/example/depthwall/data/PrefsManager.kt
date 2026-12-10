package com.example.depthwall.data

import android.content.Context
import android.content.SharedPreferences
import java.io.File

class PrefsManager(context: Context) {
    private val appContext = context.applicationContext
    val prefs: SharedPreferences =
        appContext.getSharedPreferences("depthwall_prefs", Context.MODE_PRIVATE)

    val albedoFile: File get() = File(appContext.filesDir, "albedo.png")
    val depthFile: File get() = File(appContext.filesDir, "depth.png")
    val normalFile: File get() = File(appContext.filesDir, "normal.png")

    var parallaxStrength: Float
        get() = prefs.getFloat(KEY_PARALLAX, 0.032f)
        set(value) = prefs.edit().putFloat(KEY_PARALLAX, value).apply()

    var relightStrength: Float
        get() = prefs.getFloat(KEY_RELIGHT, 0.80f)
        set(value) = prefs.edit().putFloat(KEY_RELIGHT, value).apply()

    var invertDepth: Boolean
        get() = prefs.getBoolean(KEY_INVERT_DEPTH, false)
        set(value) = prefs.edit().putBoolean(KEY_INVERT_DEPTH, value).apply()

    var useManualHour: Boolean
        get() = prefs.getBoolean(KEY_USE_MANUAL_HOUR, false)
        set(value) = prefs.edit().putBoolean(KEY_USE_MANUAL_HOUR, value).apply()

    var manualHour: Float
        get() = prefs.getFloat(KEY_MANUAL_HOUR, 10.5f)
        set(value) = prefs.edit().putFloat(KEY_MANUAL_HOUR, value).apply()

    fun notifyAssetsUpdated() {
        prefs.edit().putLong(KEY_ASSET_VERSION, System.currentTimeMillis()).apply()
    }

    companion object {
        const val KEY_PARALLAX = "parallax_strength"
        const val KEY_RELIGHT = "relight_strength"
        const val KEY_INVERT_DEPTH = "invert_depth"
        const val KEY_USE_MANUAL_HOUR = "use_manual_hour"
        const val KEY_MANUAL_HOUR = "manual_hour"
        const val KEY_ASSET_VERSION = "asset_version"
    }
}
