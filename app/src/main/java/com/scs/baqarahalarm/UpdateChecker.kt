package com.scs.baqarahalarm

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * GitHub Releases se latest version check karta hai.
 * https://github.com/DeepEyeCrypto/baqarah-alarm
 */
object UpdateChecker {

    data class Update(
        val version: String,     // "1.5"
        val apkUrl: String,      // direct download URL
        val notes: String,       // release notes
        val sizeBytes: Long
    )

    private const val API =
        "https://api.github.com/repos/DeepEyeCrypto/baqarah-alarm/releases/latest"

    /**
     * Background thread pe latest release fetch karo; callback UI thread pe
     * khud handle kare (yahan sirf result dena hai).
     * @param currentVersion installed versionName, e.g. "1.4"
     * @param onResult naya update mile to Update, warna null
     * @param onError network/API/parse ka error message (null nahi to kuch galat tha)
     */
    fun fetch(
        currentVersion: String,
        onResult: (Update?) -> Unit,
        onError: (String) -> Unit = {}
    ) {
        Thread {
            var result: Update? = null
            var error: String? = null
            try {
                val conn = URL(API).openConnection() as HttpURLConnection
                conn.connectTimeout = 10000
                conn.readTimeout = 15000
                conn.setRequestProperty("Accept", "application/vnd.github+json")
                // GitHub API User-Agent maangta hai — bina 403 deta hai
                conn.setRequestProperty("User-Agent", "BaqarahAlarm")
                conn.requestMethod = "GET"

                val code = conn.responseCode
                if (code == 200) {
                    val json = JSONObject(conn.inputStream.bufferedReader().readText())
                    val tag = json.optString("tag_name", "")   // "v1.5"
                    val remoteVersion = tag.removePrefix("v").trim()

                    val assets = json.optJSONArray("assets")
                    if (isNewer(remoteVersion, currentVersion) && assets != null) {
                        // Pehla .apk asset dhundo
                        for (i in 0 until assets.length()) {
                            val a = assets.getJSONObject(i)
                            val name = a.optString("name", "")
                            if (name.endsWith(".apk")) {
                                result = Update(
                                    version = remoteVersion,
                                    apkUrl = a.optString("browser_download_url"),
                                    notes = json.optString("body", ""),
                                    sizeBytes = a.optLong("size", 0L)
                                )
                                break
                            }
                        }
                        if (result == null) error = "Is release mein .apk asset nahi hai"
                    } else if (remoteVersion.isNotEmpty() && !isNewer(remoteVersion, currentVersion)) {
                        error = null // ho gaya: latest pe already hain
                    }
                } else {
                    error = "GitHub API error: HTTP $code (rate limit ya network)"
                }
            } catch (e: Exception) {
                error = e.message ?: "network error"
                android.util.Log.w("UpdateChecker", "fetch failed: $error")
            }
            if (error != null) onError(error!!)
            onResult(result)
        }.start()
    }

    /** "1.5" vs "1.4" -> true; "1.4" vs "1.4" -> false */
    fun isNewerVersion(remote: String, current: String): Boolean = isNewer(remote, current)
    private fun isNewer(remote: String, current: String): Boolean {
        if (remote.isEmpty()) return false
        val r = remote.split('.').map { it.toIntOrNull() ?: 0 }
        val c = current.split('.').map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(r.size, c.size)) {
            val rv = r.getOrElse(i) { 0 }
            val cv = c.getOrElse(i) { 0 }
            if (rv != cv) return rv > cv
        }
        return false
    }
}
