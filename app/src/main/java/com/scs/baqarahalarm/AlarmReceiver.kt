package com.scs.baqarahalarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import java.util.Date

class AlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.getBooleanExtra(AlarmScheduler.EXTRA_WATCHDOG, false)) {
            // Watchdog: main alarm kuch drop ho gaya ho to re-arm karo (30 min me ek baar)
            DebugLog.d("watchdog tick: enabled=${Prefs.enabled} ringing=${Prefs.ringing}")
            if (Prefs.enabled) {
                if (Prefs.ringing) AlarmScheduler.setWatchdog(context)
                else AlarmScheduler.schedule(context)
            }
            return
        }
        // Prayer alarm (Namaz tab)
        val pIdx = intent.getIntExtra(PrayerScheduler.EXTRA_PRAYER, -1)
        if (pIdx >= 0) {
            val name = intent.getStringExtra(PrayerScheduler.EXTRA_PRAYER_NAME) ?: "Prayer"
            DebugLog.d("prayer fired: $name idx=$pIdx")
            Prefs.ringing = true
            val svc = Intent(context, AlarmService::class.java)
            try {
                context.startForegroundService(svc)
                DebugLog.d("AlarmService start requested (prayer)")
            } catch (e: Exception) {
                Log.e("BaqarahAlarm", "startForegroundService failed: ${e.message}", e)
                DebugLog.e("AlarmService start failed (prayer): ${e.message}")
                showFallbackNotification(context)
            }
            // Fire ke baad agle din ke liye dobara schedule (one-shot model)
            PrayerScheduler.scheduleAll(context)
            return
        }
        if (intent.getBooleanExtra(PrayerScheduler.EXTRA_PRAYER_WATCHDOG, false)) {
            DebugLog.d("prayer watchdog tick: loc=${Prefs.hasLocation} any=${PrayerScheduler.hasAnyEnabled(context)}")
            if (PrayerScheduler.hasAnyEnabled(context)) PrayerScheduler.scheduleAll(context)
            return
        }
        if (intent.getBooleanExtra(AlarmScheduler.EXTRA_ONE_SHOT, false)) {
            // Snooze/test fire: sirf bajao. Real alarm ko cancel/reschedule NA karna
            // (pehle snooze real slot ko overwrite kar deta tha).
            DebugLog.d("one-shot (snooze/test) fired")
            try {
                context.startForegroundService(Intent(context, AlarmService::class.java))
                DebugLog.d("AlarmService start requested (one-shot)")
            } catch (e: Exception) {
                Log.e("BaqarahAlarm", "startForegroundService failed (one-shot): ${e.message}", e)
                DebugLog.e("AlarmService start failed (one-shot): ${e.message}")
                showFallbackNotification(context)
            }
            return
        }
        DebugLog.d("alarm fired at ${Date()}, enabled=${Prefs.enabled} daily=${Prefs.daily}")
        // Alarm fire hua -> playback service start karo
        val svc = Intent(context, AlarmService::class.java)
        try {
            context.startForegroundService(svc)
            DebugLog.d("AlarmService start requested")
        } catch (e: Exception) {
            // Android 12+ background FGS restriction / OEM block
            Log.e("BaqarahAlarm", "startForegroundService failed: ${e.message}", e)
            DebugLog.e("AlarmService start failed: ${e.message}")
            showFallbackNotification(context)
        }

        if (!Prefs.daily) {
            // One-shot: fire ke baad cancel karo warna dobara chal sakta hai
            AlarmScheduler.cancel(context)
            DebugLog.d("one-shot alarm cancelled after fire")
        } else if (Prefs.enabled) {
            // Daily repeat ON hai to agli kal ke liye dobara set karo
            AlarmScheduler.schedule(context)
        }
    }

    /** FGS start allow nahi tha to notification + full-screen activity se alarm ka signal */
    private fun showFallbackNotification(ctx: Context) {
        try {
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= 26) {
                nm.createNotificationChannel(
                    NotificationChannel("alarm_fallback", "Alarm (fallback)",
                        NotificationManager.IMPORTANCE_HIGH)
                )
            }
            val open = PendingIntent.getActivity(
                ctx, 7, Intent(ctx, AlarmActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val noti = Notification.Builder(ctx, "alarm_fallback")
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle("Baqarah Alarm")
                .setContentText("Alarm chala — audio service start nahi ho paya")
                .setOngoing(true)
                .setCategory(Notification.CATEGORY_ALARM)
                .setContentIntent(open)
                .build()
            nm.notify(99, noti)
            DebugLog.e("fallback notification posted")
        } catch (e: Exception) {
            Log.e("BaqarahAlarm", "fallback notification failed: ${e.message}", e)
            DebugLog.e("fallback notification failed: ${e.message}")
        }
    }
}
