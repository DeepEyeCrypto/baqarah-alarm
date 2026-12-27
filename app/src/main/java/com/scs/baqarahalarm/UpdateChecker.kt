package com.scs.baqarahalarm

import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

/**
 * GitHub Releases se latest version check karta hai.
 * https://github.com/DeepEyeCrypto/baqarah-alarm
 */
object UpdateChecker {

    data class Update(
        val version: String,     // "2.24"
        val apkUrl: String,      // direct download URL
        val notes: String,       // release notes
        val sizeBytes: Long,
        val sha256: String       // release asset digest (hex)
    )

    private const val API =
        "https://api.github.com/repos/DeepEyeCrypto/baqarah-alarm/releases/latest"
    private const val REPO = "DeepEyeCrypto/baqarah-alarm"
    private val numericVersion = Regex("[0-9]+(?:[.][0-9]+)*")
    private val digestHex = Regex("sha256:([a-fA-F0-9]{64})")

    /**
     * Background thread pe latest release fetch karo; exactly one callback fire
     * hota hai — success par onResult (null = already latest), failure par onError.
     * Kabhi dono nahi: error ke baad "up-to-date" ka false signal nahi jayega.
     */
    fun fetch(
        currentVersion: String,
        onResult: (Update?) -> Unit,
        onError: (String) -> Unit = {}
    ) {
        Thread({
            runCatching { latest(currentVersion) }
                .fold(onResult, { onError(it.message ?: "Update check failed") })
        }, "release-check").start()
    }

    /** Blocking: worker thread se call karo. Null = check successful, koi upgrade nahi. */
    fun latest(currentVersion: String): Update? {
        val conn = URL(API).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 10_000
            conn.readTimeout = 15_000
            conn.setRequestProperty("Accept", "application/vnd.github+json")
            // GitHub API User-Agent maangta hai — bina 403 deta hai
            conn.setRequestProperty("User-Agent", "BaqarahAlarm")

            val code = conn.responseCode
            if (code != 200) throw IOException("GitHub API error: HTTP $code (rate limit ya network)")
            val json = conn.inputStream.bufferedReader().use { it.readText() }.let(::JSONObject)

            val tag = json.optString("tag_name", "")            // "v2.24"
            val remoteVersion = tag.removePrefix("v").trim()
            require(numericVersion.matches(remoteVersion)) { "Invalid release version: $tag" }
            if (!isNewerVersion(remoteVersion, currentVersion)) return null

            val expectedName = "BaqarahAlarm-v$remoteVersion.apk"
            val assets = json.optJSONArray("assets") ?: throw IOException("Release has no assets")
            val asset = (0 until assets.length())
                .map { assets.getJSONObject(it) }
                .singleOrNull { it.optString("name", "") == expectedName }
                ?: throw IOException("Is release mein $expectedName asset nahi hai")

            val apkUrl = asset.getString("browser_download_url")
            require(URI(apkUrl) == URI("https://github.com/$REPO/releases/download/$tag/$expectedName")) {
                "Unexpected APK download location"
            }
            val size = asset.optLong("size", 0L)
            require(size > 0) { "Release APK asset is empty" }
            val sha256 = digestHex.matchEntire(asset.optString("digest", ""))?.groupValues?.get(1)
                ?: throw IOException("Release APK has no SHA-256 digest")

            return Update(
                version = remoteVersion,
                apkUrl = apkUrl,
                notes = json.optString("body", ""),
                sizeBytes = size,
                sha256 = sha256.lowercase()
            )
        } finally {
            conn.disconnect()
        }
    }

    /** "2.24" vs "2.23" -> true; "2.23" vs "2.23" -> false; "2.10" > "2.9" */
    fun isNewerVersion(remote: String, current: String): Boolean {
        if (!numericVersion.matches(remote) || !numericVersion.matches(current)) return false
        val r = remote.split('.').map { it.toInt() }
        val c = current.split('.').map { it.toInt() }
        for (i in 0 until maxOf(r.size, c.size)) {
            val rv = r.getOrElse(i) { 0 }
            val cv = c.getOrElse(i) { 0 }
            if (rv != cv) return rv > cv
        }
        return false
    }
}