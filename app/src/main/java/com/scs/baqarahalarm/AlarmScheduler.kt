package com.scs.baqarahalarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.util.Log
import java.util.Date

object AlarmScheduler {
    private const val REQ_CODE = 1001
    private const val TAG = "BaqarahAlarm"

    private fun pendingIntent(ctx: Context): PendingIntent {
        val intent = Intent(ctx, AlarmReceiver::class.java)
        return PendingIntent.getBroadcast(
            ctx, REQ_CODE, intent,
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

    fun schedule(ctx: Context) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = pendingIntent(ctx)
        val trigger = Prefs.nextTrigger()
        val exact = canScheduleExact(ctx)
        Log.d(TAG, "schedule: trigger=${Date(trigger)} exact=$exact enabled=${Prefs.enabled} daily=${Prefs.daily}")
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
            Log.d(TAG, "alarm set OK ($trigger)")
        } catch (e: Exception) {
            Log.e(TAG, "schedule failed: ${e.message}", e)
        }
    }

    fun cancel(ctx: Context) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        Log.d(TAG, "cancel")
        am.cancel(pendingIntent(ctx))
    }
}
