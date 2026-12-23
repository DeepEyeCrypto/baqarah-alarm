package com.scs.baqarahalarm

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Button
import android.widget.CheckBox
import android.widget.TextView
import android.widget.TimePicker
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var timePicker: TimePicker
    private lateinit var cbDaily: CheckBox
    private lateinit var tvStatus: TextView
    private lateinit var tvFile: TextView

    private val notifPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    private val pickFile =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            uri?.let { copyAudio(it) }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        timePicker = findViewById(R.id.timePicker)
        cbDaily = findViewById(R.id.cbDaily)
        tvStatus = findViewById(R.id.tvStatus)
        tvFile = findViewById(R.id.tvFile)

        timePicker.setIs24HourView(false)
        cbDaily.isChecked = Prefs.daily

        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        findViewById<Button>(R.id.btnSet).setOnClickListener { setAlarm() }
        findViewById<Button>(R.id.btnCancel).setOnClickListener { cancelAlarm() }
        findViewById<Button>(R.id.btnTest).setOnClickListener { testPlay() }
        findViewById<Button>(R.id.btnChooseFile).setOnClickListener {
            pickFile.launch(arrayOf("audio/mpeg", "audio/*"))
        }

        refreshStatus()
    }

    override fun onResume() {
        super.onResume()
        // Stability: permission revoke hone ke baad wapas aane par reschedule
        if (Prefs.enabled && AlarmScheduler.canScheduleExact(this)) {
            AlarmScheduler.schedule(this)
        }
        refreshStatus()
    }

    private fun setAlarm() {
        if (!AlarmScheduler.canScheduleExact(this)) {
            Toast.makeText(this, R.string.need_exact_permission, Toast.LENGTH_LONG).show()
            AlarmScheduler.openExactAlarmSettings(this)
            return
        }
        Prefs.hour = timePicker.hour
        Prefs.minute = timePicker.minute
        Prefs.daily = cbDaily.isChecked
        Prefs.enabled = true
        AlarmScheduler.schedule(this)
        refreshStatus()
        Toast.makeText(this, R.string.alarm_set, Toast.LENGTH_SHORT).show()
    }

    private fun cancelAlarm() {
        AlarmScheduler.cancel(this)
        Prefs.enabled = false
        refreshStatus()
        Toast.makeText(this, R.string.alarm_cancelled, Toast.LENGTH_SHORT).show()
    }

    private fun testPlay() {
        if (!AlarmService.audioFile(this).exists()) {
            Toast.makeText(this, R.string.file_missing, Toast.LENGTH_LONG).show()
            return
        }
        startForegroundService(Intent(this, AlarmService::class.java))
    }

    private fun refreshStatus() {
        val exists = AlarmService.audioFile(this).exists()
        tvFile.text = if (exists) getString(R.string.file_ready)
                       else getString(R.string.file_missing)

        tvStatus.text = if (!Prefs.enabled) getString(R.string.status_off)
        else {
            val fmt = SimpleDateFormat("hh:mm a, EEE d MMM", Locale.getDefault())
            getString(R.string.status_on, fmt.format(Date(Prefs.nextTrigger())) +
                    if (Prefs.daily) " · daily" else "")
        }
    }

    private fun copyAudio(uri: Uri) {
        try {
            val out = AlarmService.audioFile(this)
            contentResolver.openInputStream(uri)!!.use { input ->
                out.outputStream().use { output -> input.copyTo(output) }
            }
            refreshStatus()
            Toast.makeText(this, R.string.file_copied, Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(this, R.string.file_copy_failed, Toast.LENGTH_LONG).show()
        }
    }
}
