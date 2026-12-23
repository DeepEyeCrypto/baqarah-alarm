package com.scs.baqarahalarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED ||
            intent.action == Intent.ACTION_LOCKED_BOOT_COMPLETED ||
            intent.action == Intent.ACTION_TIME_CHANGED ||
            intent.action == Intent.ACTION_TIMEZONE_CHANGED ||
            intent.action == Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            // Reboot / time-change / update ke baad alarms clear ho jate hain -> dobara schedule
            if (Prefs.enabled) AlarmScheduler.schedule(context)
            if (PrayerScheduler.hasAnyEnabled(context)) PrayerScheduler.scheduleAll(context)
            AutoUpdate.ensureSchedule(context)
        }
    }
}
