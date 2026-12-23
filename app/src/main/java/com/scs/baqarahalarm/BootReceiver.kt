package com.scs.baqarahalarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED ||
            intent.action == Intent.ACTION_LOCKED_BOOT_COMPLETED
        ) {
            // Reoot ke baad alarms clear ho jate hain -> dobara schedule
            if (Prefs.enabled) AlarmScheduler.schedule(context)
        }
    }
}
