package com.scs.baqarahalarm

import android.app.AlarmManager
import android.app.DownloadManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import java.io.File
import java.util.Calendar

/**
 * Auto-update: background check (daily alarm + app open) -> auto download ->
 * notification with Install action (install ke liye user ka tap chahiye —
 * Android silently sideload nahi karta).
 */
object AutoUpdate {
    const val CHANNEL = "updates"
    const val NOTI_ID = 100
    private const val REQ_CHECK = 4001
    const val EXTRA_NOW_INSTALL = "now_install"

    fun ensureSchedule(ctx: Context) {
        if (!Prefs.autoUpdate) return
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = PendingIntent.getBroadcast(
            ctx, REQ_CHECK,
            Intent(ctx, UpdateCheckReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 10)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1)
        }
        runCatching { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cal.timeInMillis, pi) }
            .onFailure { DebugLog.e("auto-update schedule failed: ${it.message}") }
        DebugLog.d("auto-update daily check scheduled for ${cal.time}")
    }

    fun checkNow(ctx: Context, notify: Boolean = true) {
        // Purana download complete ho gaya ho to notification bhejo (app background tha)
        maybeNotifyDownloaded(ctx)
        val current = currentVersion(ctx)
        UpdateChecker.fetch(current, { update ->
            if (update == null) {
                DebugLog.d("auto-update: latest (v$current)")
                return@fetch
            }
            DebugLog.d("auto-update: new v${update.version} (current $current)")
            if (!Prefs.autoUpdate) {
                DebugLog.d("auto-update: autoUpdate off -> sirf banner")
                return@fetch
            }
            enqueue(ctx, update)
            if (notify) notifyReady(ctx, update.version)
        }, { err -> android.util.Log.w("AutoUpdate", "auto-update: check error: $err") })
    }

    /** Download complete ho gaya par notification nahi aaya (app background tha) */
    fun maybeNotifyDownloaded(ctx: Context) {
        val pending = Prefs.pendingVersion
        if (pending.isEmpty()) return
        if (!UpdateChecker.isNewerVersion(pending, currentVersion(ctx))) return
        val dest = updateFile(ctx)
        if (!dest.exists()) return
        if (dest.length() <= 0) return
        DebugLog.d("auto-update: file ready v$pending (${dest.length()}) -> notification")
        notifyReady(ctx, pending)
    }

    /** DownloadManager se APK download (background mein bhi) */
    fun enqueue(ctx: Context, update: UpdateChecker.Update): Long {
        try {
            val dest = updateFile(ctx)
            dest.delete()
            val req = DownloadManager.Request(Uri.parse(update.apkUrl))
                .setTitle("Baqarah Alarm v${update.version}")
                .setDescription("Auto update download")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
                .setDestinationInExternalFilesDir(ctx, null, "baqarah-update.apk")
            val id = (ctx.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).enqueue(req)
            Prefs.lastDownloadId = id
            Prefs.pendingVersion = update.version
            DebugLog.d("auto-update: enqueued id=$id v${update.version}")
            return id
        } catch (e: Exception) {
            DebugLog.e("auto-update: enqueue failed: ${e.message}")
            return -1L
        }
    }

    fun notifyReady(ctx: Context, version: String) {
        try {
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= 26) {
                nm.createNotificationChannel(
                    NotificationChannel(CHANNEL, "Auto update", NotificationManager.IMPORTANCE_HIGH)
                )
            }
            val open = PendingIntent.getActivity(
                ctx, 0,
                Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val install = PendingIntent.getActivity(
                ctx, 1,
                Intent(ctx, MainActivity::class.java)
                    .putExtra(EXTRA_NOW_INSTALL, true)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val n = Notification.Builder(ctx, CHANNEL)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle("Baqarah Alarm v$version download ho gaya")
                .setContentText("Tap karke install karo")
                .setContentIntent(open)
                .addAction(0, "Install", install)
                .setAutoCancel(true)
                .build()
            nm.notify(NOTI_ID, n)
            DebugLog.d("auto-update: notification posted for v$version")
        } catch (e: Exception) {
            DebugLog.e("auto-update: notification failed: ${e.message}")
        }
    }

    fun updateFile(ctx: Context): File =
        File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, "baqarah-update.apk")

    private fun currentVersion(ctx: Context): String = try {
        ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "0"
    } catch (_: Exception) { "0" }
}