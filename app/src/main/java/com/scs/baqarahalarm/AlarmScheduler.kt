package com.scs.baqarahalarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import java.util.Date

object AlarmScheduler {
    private const val REQ_CODE = 1001
    private const val REQ_ONE_SHOT = 1003
    const val EXTRA_WATCHDOG = "watchdog"
    const val EXTRA_ONE_SHOT = "oneShot"

    private fun pendingIntent(ctx: Context): PendingIntent {
        val intent = Intent(ctx, AlarmReceiver::class.java)
        return PendingIntent.getBroadcast(
            ctx, REQ_CODE, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /** Snooze/test ka alag PendingIntent — real alarm wale se bilkul alag slot */
    private fun oneShotPendingIntent(ctx: Context): PendingIntent {
        val intent = Intent(ctx, AlarmReceiver::class.java).putExtra(EXTRA_ONE_SHOT, true)
        return PendingIntent.getBroadcast(
            ctx, REQ_ONE_SHOT, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun canScheduleExact(ctx: Context): Boolean {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        return Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
    }

    /** Exact-alarm permission settings screen kholne ke liye (Android 12+) */
    fun openExactAlarmSettings(ctx: Context) {
        if (Build.VERSION.SDK_INT >= 31) {
            ctx.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    /** Explicit trigger ke saath schedule (test ke liye bhi) */
    fun scheduleAt(ctx: Context, trigger: Long) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = pendingIntent(ctx)
        val exact = canScheduleExact(ctx)
        DebugLog.d("scheduleAt: trigger=$trigger (${Date(trigger)}) exact=$exact daily=${Prefs.daily} enabled=${Prefs.enabled}")
        try {
            if (exact) {
                // AlarmClock type: status bar me icon bhi dikhata hai, sabse reliable
                val show = PendingIntent.getActivity(
                    ctx, 0,
                    Intent(ctx, MainActivity::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                am.setAlarmClock(AlarmManager.AlarmClockInfo(trigger, show), pi)
            } else {
                // Permission nahi hai to best-effort inexact alarm
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pi)
            }
            DebugLog.d("alarm set OK: $trigger")
        } catch (e: SecurityException) {
            // Exact alarm ka time nahi bana (permission revoke) -> inexact fallback
            DebugLog.e("setAlarmClock SecurityException -> inexact fallback: ${e.message}")
            try {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pi)
                DebugLog.d("inexact fallback set: $trigger")
            } catch (e2: Exception) {
                DebugLog.e("inexact fallback also failed: ${e2.message}")
            }
        } catch (e: Exception) {
            DebugLog.e("schedule failed: ${e.message}")
        }
    }

    /** Watchdog: har 30 min alarm re-arm karta hai (OS/OEM ne drop kiya ho to recover) */
    fun setWatchdog(ctx: Context) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(ctx, AlarmReceiver::class.java).putExtra(EXTRA_WATCHDOG, true)
        val pi = PendingIntent.getBroadcast(
            ctx, 1002, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val trigger = System.currentTimeMillis() + 30 * 60 * 1000L
        try {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pi)
            DebugLog.d("watchdog set for ${Date(trigger)}")
        } catch (e: Exception) {
            DebugLog.e("watchdog failed: ${e.message}")
        }
    }

    fun schedule(ctx: Context) {
        scheduleAt(ctx, Prefs.nextTrigger())
        setWatchdog(ctx)
    }

    /**
     * Snooze/test one-shot: alag pending-intent slot, Prefs.hour/minute/daily
     * ko touch kiye bina. Trigger hamesha AlarmPlanner se aata hai
     * (snoozeTrigger/testTrigger) — relative hi, real alarm state se door.
     */
    fun scheduleOneShot(ctx: Context, trigger: Long) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = oneShotPendingIntent(ctx)
        val exact = canScheduleExact(ctx)
        DebugLog.d("scheduleOneShot: trigger=$trigger (${Date(trigger)}) exact=$exact")
        try {
            if (exact) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pi)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pi)
            }
            DebugLog.d("one-shot set OK: $trigger")
        } catch (e: SecurityException) {
            DebugLog.e("one-shot SecurityException: ${e.message}")
            try { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pi) }
            catch (e2: Exception) { DebugLog.e("one-shot fallback failed: ${e2.message}") }
        } catch (e: Exception) {
            DebugLog.e("one-shot failed: ${e.message}")
        }
    }

    fun cancelOneShot(ctx: Context) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.cancel(oneShotPendingIntent(ctx))
    }

    fun cancel(ctx: Context) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        DebugLog.d("cancel")
        am.cancel(pendingIntent(ctx))
    }
}
