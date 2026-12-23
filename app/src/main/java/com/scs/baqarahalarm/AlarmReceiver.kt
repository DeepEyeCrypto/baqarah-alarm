package com.scs.baqarahalarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import java.util.Date

class AlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        Log.d("BaqarahAlarm", "alarm fired at ${Date()}, enabled=${Prefs.enabled} daily=${Prefs.daily}")
        // Alarm fire hua -> playback service start karo
        val svc = Intent(context, AlarmService::class.java)
        try {
            context.startForegroundService(svc)
            Log.d("BaqarahAlarm", "AlarmService start requested")
        } catch (e: Exception) {
            Log.e("BaqarahAlarm", "startForegroundService failed: ${e.message}", e)
        }

        if (!Prefs.daily) {
            // One-shot: fire ke baad cancel karo warna dobara chal sakta hai
            AlarmScheduler.cancel(context)
            Log.d("BaqarahAlarm", "one-shot alarm cancelled after fire")
        } else if (Prefs.enabled) {
            // Daily repeat ON hai to agli kal ke liye dobara set karo
            AlarmScheduler.schedule(context)
        }
    }
}
