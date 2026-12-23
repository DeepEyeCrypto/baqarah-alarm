package com.scs.baqarahalarm

import android.content.Context
import java.util.Calendar

object Prefs {
    private const val FILE = "alarm_prefs"

    private fun sp(ctx: Context) = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    var enabled: Boolean
        get() = sp(App.appCtx).getBoolean("enabled", false)
        set(v) { sp(App.appCtx).edit().putBoolean("enabled", v).apply() }

    var hour: Int
        get() = sp(App.appCtx).getInt("hour", 5)
        set(v) { sp(App.appCtx).edit().putInt("hour", v).apply() }

    var minute: Int
        get() = sp(App.appCtx).getInt("minute", 0)
        set(v) { sp(App.appCtx).edit().putInt("minute", v).apply() }

    var daily: Boolean
        get() = sp(App.appCtx).getBoolean("daily", true)
        set(v) { sp(App.appCtx).edit().putBoolean("daily", v).apply() }

    var autoUpdate: Boolean
        get() = sp(App.appCtx).getBoolean("autoUpdate", true)
        set(v) { sp(App.appCtx).edit().putBoolean("autoUpdate", v).apply() }

    /** Monet/Material You dynamic color (wallpaper) */
    var monetColor: Boolean
        get() = sp(App.appCtx).getBoolean("monetColor", false)
        set(v) { sp(App.appCtx).edit().putBoolean("monetColor", v).apply() }

    var lastUpdateCheck: Long
        get() = sp(App.appCtx).getLong("lastUpdateCheck", 0L)
        set(v) { sp(App.appCtx).edit().putLong("lastUpdateCheck", v).apply() }

    var lastDownloadId: Long
        get() = sp(App.appCtx).getLong("lastDownloadId", -1L)
        set(v) { sp(App.appCtx).edit().putLong("lastDownloadId", v).apply() }

    /** Last download ka jahan install prompt dikhaya gaya (resume par repeat na ho) */
    var lastPromptedId: Long
        get() = sp(App.appCtx).getLong("lastPromptedId", -1L)
        set(v) { sp(App.appCtx).edit().putLong("lastPromptedId", v).apply() }

    /** Last download jis par install try kiya gaya (retry loop rokne ke liye) */
    var installAttemptId: Long
        get() = sp(App.appCtx).getLong("installAttemptId", -1L)
        set(v) { sp(App.appCtx).edit().putLong("installAttemptId", v).apply() }

    /** Latest download ka version (install ho gaya ya nahi pata karne ke liye) */
    var pendingVersion: String
        get() = sp(App.appCtx).getString("pendingVersion", "") ?: ""
        set(v) { sp(App.appCtx).edit().putString("pendingVersion", v).apply() }
    var ringing: Boolean
        get() = sp(App.appCtx).getBoolean("ringing", false)
        set(v) { sp(App.appCtx).edit().putBoolean("ringing", v).apply() }

    // ---- Prayer times (5 salat) ----
    var lat: Double
        get() = sp(App.appCtx).getFloat("prayerLat", 0f).toDouble()
        set(v) { sp(App.appCtx).edit().putFloat("prayerLat", v.toFloat()).apply() }

    var lng: Double
        get() = sp(App.appCtx).getFloat("prayerLng", 0f).toDouble()
        set(v) { sp(App.appCtx).edit().putFloat("prayerLng", v.toFloat()).apply() }

    var hasLocation: Boolean
        get() = sp(App.appCtx).getBoolean("prayerHasLoc", false)
        set(v) { sp(App.appCtx).edit().putBoolean("prayerHasLoc", v).apply() }

    /** 0=MWL, 1=ISNA, 2=Egypt, 3=Karachi, 4=Tehran, 5=France, 6=Singapore */
    var methodIndex: Int
        get() = sp(App.appCtx).getInt("prayerMethod", 3)
        set(v) { sp(App.appCtx).edit().putInt("prayerMethod", v).apply() }

    var asrHanafi: Boolean
        get() = sp(App.appCtx).getBoolean("prayerHanafi", false)
        set(v) { sp(App.appCtx).edit().putBoolean("prayerHanafi", v).apply() }

    fun prayerEnabled(i: Int): Boolean = sp(App.appCtx).getBoolean("prayerOn_$i", false)
    fun setPrayerEnabled(i: Int, v: Boolean) {
        sp(App.appCtx).edit().putBoolean("prayerOn_$i", v).apply()
    }

    /** -15 / 0 / +15 minutes */
    fun prayerOffset(i: Int): Int = sp(App.appCtx).getInt("prayerOff_$i", 0)
    fun setPrayerOffset(i: Int, v: Int) {
        sp(App.appCtx).edit().putInt("prayerOff_$i", v).apply()
    }
    fun nextTrigger(): Long {
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1)
        }
        return cal.timeInMillis
    }
}
