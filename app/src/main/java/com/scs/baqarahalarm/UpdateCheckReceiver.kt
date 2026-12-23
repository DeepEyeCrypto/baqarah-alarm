package com.scs.baqarahalarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Daily alarm se background check: agar naya version ho to auto-download + notification */
class UpdateCheckReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (!Prefs.autoUpdate) return
        DebugLog.d("auto-update: daily check")
        AutoUpdate.checkNow(context, notify = true)
        AutoUpdate.ensureSchedule(context)   // agli din ka check
    }
}