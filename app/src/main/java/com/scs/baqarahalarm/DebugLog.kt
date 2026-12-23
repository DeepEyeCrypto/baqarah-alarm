package com.scs.baqarahalarm

import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * In-app debug log: logcat + filesDir/debug_log.txt.
 * UI mein Settings > "Log" dikhai deta hai — adb ke bina bhi dekho.
 */
object DebugLog {
    private const val TAG = "BaqarahAlarm"
    private const val MAX_BYTES = 120_000
    private const val FILE_NAME = "debug_log.txt"

    private val fmt = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)

    fun d(msg: String) = write("D", msg)
    fun e(msg: String) = write("E", msg)

    private fun write(level: String, msg: String) {
        Log.d(TAG, msg)
        try {
            val f = File(App.appCtx.filesDir, FILE_NAME)
            if (f.exists() && f.length() > MAX_BYTES) f.writeText("")
            val line = "${fmt.format(Date())} [$level] $msg"
            f.appendText(line + "\n")
        } catch (_: Exception) {}
    }

    fun tail(lines: Int = 12): String {
        return try {
            val f = File(App.appCtx.filesDir, FILE_NAME)
            if (!f.exists()) return "(log file nahi hai — abhi koi log nahi)"
            f.readLines().takeLast(lines).joinToString("\n")
        } catch (e: Exception) {
            "log padha nahi ja sakta: ${e.message}"
        }
    }
}
