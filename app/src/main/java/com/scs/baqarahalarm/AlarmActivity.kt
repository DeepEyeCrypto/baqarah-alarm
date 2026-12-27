package com.scs.baqarahalarm

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class AlarmActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Screen on rakhna jab tak user stop na kare
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_alarm)

        findViewById<TextView>(R.id.tvTimeNow).text =
            SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date())

        findViewById<android.widget.Button>(R.id.btnStop).setOnClickListener { stopAlarm() }
        findViewById<android.widget.Button>(R.id.btnSnooze).setOnClickListener { snooze() }
    }

    private fun stopAlarm() {
        // Background start restrictions se bachne ke liye safe call
        try {
            startService(Intent(this, AlarmService::class.java)
                .setAction(AlarmService.ACTION_STOP))
        } catch (_: Exception) {}
        finish()
    }

    private fun snooze() {
        try {
            startService(Intent(this, AlarmService::class.java)
                .setAction(AlarmService.ACTION_STOP))
        } catch (_: Exception) {}
        // One-shot snooze: real alarm (hour/minute/daily/enabled) UNTOUCHED.
        // Pehle Prefs.hour/minute overwrite hote the — user ka alarm khatam.
        AlarmScheduler.scheduleOneShot(this, AlarmPlanner.snoozeTrigger(System.currentTimeMillis()))
        finish()
    }
}
