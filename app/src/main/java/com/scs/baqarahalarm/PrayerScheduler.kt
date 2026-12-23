package com.scs.baqarahalarm

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import java.time.LocalDate
import java.time.ZoneId

/**
 * 5 prayer alarms — exact (AlarmClock ya best-effort) + 30 min watchdog.
 * Fire ke baad agle din ke liye dobara schedule (one-shot model).
 */
object PrayerScheduler {

    const val EXTRA_PRAYER = "prayer_index"
    const val EXTRA_PRAYER_NAME = "prayer_name"
    private const val REQ_BASE = 3100
    private const val REQ_WATCHDOG = 3200

    fun hasAnyEnabled(ctx: Context): Boolean = (0..4).any { Prefs.prayerEnabled(it) }

    fun scheduleAll(ctx: Context) {
        if (!Prefs.hasLocation) {
            DebugLog.d("prayers: location nahi hai -> skip")
            return
        }
        val lat = Prefs.lat
        val lng = Prefs.lng
        val tz = ZoneId.systemDefault()
        val today = LocalDate.now(tz)
        val method = PrayerTimes.method(Prefs.methodIndex)
        val t1 = PrayerTimes.compute(today, lat, lng, tz.id, method, Prefs.asrHanafi)
        val t2 = PrayerTimes.compute(today.plusDays(1), lat, lng, tz.id, method, Prefs.asrHanafi)
        if (t1.isEmpty()) {
            DebugLog.e("prayers: compute failed (high latitude?)")
            return
        }
        val now = System.currentTimeMillis()
        val sb = StringBuilder()
        for (i in 0..4) {
            if (!Prefs.prayerEnabled(i)) {
                cancelOne(ctx, i)
                continue
            }
            val name = PrayerTimes.NAMES[i]
            val offMs = Prefs.prayerOffset(i) * 60_000L
            val todayT = (t1[name] ?: 0L) + offMs
            val tomorrowT = (t2[name] ?: 0L) + offMs
            val next = minOf(
                if (todayT > now + 60_000) todayT else Long.MAX_VALUE,
                if (tomorrowT > now + 60_000) tomorrowT else Long.MAX_VALUE
            )
            if (next == Long.MAX_VALUE) {
                cancelOne(ctx, i)
                continue
            }
            setAlarm(ctx, i, name, next)
            sb.append("$name=").append(java.text.SimpleDateFormat("HH:mm", java.util.Locale.US)
                .format(java.util.Date(next))).append(" ")
        }
        DebugLog.d("prayers scheduled: $sb")
        setWatchdog(ctx)
    }

    private fun pendingIntent(ctx: Context, index: Int, name: String): PendingIntent {
        val intent = Intent(ctx, AlarmReceiver::class.java)
            .putExtra(EXTRA_PRAYER, index)
            .putExtra(EXTRA_PRAYER_NAME, name)
        return PendingIntent.getBroadcast(
            ctx, REQ_BASE + index, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun setAlarm(ctx: Context, index: Int, name: String, trigger: Long) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = pendingIntent(ctx, index, name)
        val exact = AlarmScheduler.canScheduleExact(ctx)
        try {
            if (exact) {
                val show = PendingIntent.getActivity(
                    ctx, 0,
                    Intent(ctx, MainActivity::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                am.setAlarmClock(AlarmManager.AlarmClockInfo(trigger, show), pi)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pi)
            }
            DebugLog.d("prayer alarm set: $name ($index) at ${java.util.Date(trigger)} exact=$exact")
        } catch (e: SecurityException) {
            DebugLog.e("prayer alarm SecurityException -> inexact: ${e.message}")
            runCatching { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pi) }
        } catch (e: Exception) {
            DebugLog.e("prayer alarm failed: ${e.message}")
        }
    }

    private fun cancelOne(ctx: Context, index: Int) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.cancel(pendingIntent(ctx, index, PrayerTimes.NAMES[index]))
    }

    fun cancelAll(ctx: Context) {
        for (i in 0..4) cancelOne(ctx, i)
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.cancel(PendingIntent.getBroadcast(
            ctx, REQ_WATCHDOG,
            Intent(ctx, AlarmReceiver::class.java).putExtra(EXTRA_PRAYER_WATCHDOG, true),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        ))
        DebugLog.d("prayer alarms cancelled")
    }

    private fun setWatchdog(ctx: Context) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(ctx, AlarmReceiver::class.java).putExtra(EXTRA_PRAYER_WATCHDOG, true)
        val pi = PendingIntent.getBroadcast(
            ctx, REQ_WATCHDOG, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val trigger = System.currentTimeMillis() + 30 * 60 * 1000L
        runCatching { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pi) }
            .onFailure { DebugLog.e("prayer watchdog failed: ${it.message}") }
    }

    const val EXTRA_PRAYER_WATCHDOG = "prayer_watchdog"
}