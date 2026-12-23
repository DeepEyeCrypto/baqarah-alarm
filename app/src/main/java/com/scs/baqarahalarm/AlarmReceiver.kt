package com.scs.baqarahalarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class AlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        // Alarm fire hua -> playback service start karo
        val svc = Intent(context, AlarmService::class.java)
        context.startForegroundService(svc)

        // Daily repeat ON hai to agli kal ke liye dobara set karo
        if (Prefs.enabled && Prefs.daily) {
            AlarmScheduler.schedule(context)
        }
    }
}
