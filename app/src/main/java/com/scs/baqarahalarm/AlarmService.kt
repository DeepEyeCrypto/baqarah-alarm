package com.scs.baqarahalarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator

class AlarmService : Service() {

    companion object {
        const val CHANNEL_ID = "alarm_playback"
        const val NOTI_ID = 1
        const val ACTION_STOP = "com.scs.baqarahalarm.STOP"

        fun audioFile(ctx: Context) = java.io.File(ctx.filesDir, "baqarah.mp3")
    }

    private var player: MediaPlayer? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var focusRequest: AudioFocusRequest? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopPlayback()
            stopSelf()
            return START_NOT_STICKY
        }
        startForegroundInternal()
        play()
        Prefs.ringing = true
        return START_NOT_STICKY
    }

    private fun startForegroundInternal() {
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Alarm Playback",
                NotificationManager.IMPORTANCE_HIGH)
        )

        val fullScreen = PendingIntent.getActivity(
            this, 0, Intent(this, AlarmActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val openApp = PendingIntent.getActivity(
            this, 2, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopPi = PendingIntent.getService(
            this, 1,
            Intent(this, AlarmService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val noti = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(getColor(R.color.emerald))
            .setContentTitle(getString(R.string.alarm_noti_title))
            .setContentText(getString(R.string.alarm_noti_text))
            .setOngoing(true)
            .setCategory(Notification.CATEGORY_ALARM)
            .setContentIntent(fullScreen)
            .setFullScreenIntent(fullScreen, true)
            .addAction(Notification.Action.Builder(
                null, getString(R.string.stop), stopPi).build())
            .build()

        if (Build.VERSION.SDK_INT >= 29)
            startForeground(NOTI_ID, noti, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        else
            startForeground(NOTI_ID, noti)
    }

    private fun play() {
        // Custom file ho to wo, warna app ke andar bundled recitation
        val customFile = audioFile(this)
        val useCustom = customFile.exists()
        val afd = if (useCustom) null
                  else resources.openRawResourceFd(R.raw.baqarah)

        // Audio focus (ringtone call aaye to interruption handle ho)
        val am = getSystemService(AUDIO_SERVICE) as AudioManager
        if (Build.VERSION.SDK_INT >= 26) {
            focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build())
                .build()
            am.requestAudioFocus(focusRequest!!)
        } else {
            @Suppress("DEPRECATION")
            am.requestAudioFocus(null, AudioManager.STREAM_ALARM, AudioManager.AUDIOFOCUS_GAIN)
        }

        // Haptic pulses (3 chhote, sirf start pe)
        vibratePulse()

        wakeLock = (getSystemService(POWER_SERVICE) as PowerManager)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "BaqarahAlarm:playback")
            .also { it.acquire(4 * 60 * 60 * 1000L) }

        try {
            player = MediaPlayer().apply {
                if (useCustom) {
                    setDataSource(customFile.absolutePath)
                } else {
                    setDataSource(
                        afd!!.fileDescriptor, afd.startOffset, afd.length
                    )
                    afd.close()
                }
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build())
                isLooping = false
                setOnErrorListener { _, _, _ ->
                    stopPlayback(); stopSelf(); true
                }
                setOnCompletionListener {
                    stopPlayback(); stopSelf()
                }
                prepare()
                start()
            }
        } catch (e: Exception) {
            afd?.let { try { it.close() } catch (_: Exception) {} }
            stopPlayback()
            stopSelf()
        }
    }

    private fun vibratePulse() {
        try {
            val vib = getSystemService(VIBRATOR_SERVICE) as Vibrator
            if (Build.VERSION.SDK_INT >= 26) {
                val timings = longArrayOf(0, 400, 200, 400, 200, 400)
                vib.vibrate(VibrationEffect.createWaveform(timings, -1))
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(longArrayOf(0, 400, 200, 400), -1)
            }
        } catch (_: Exception) {}
    }

    private fun stopPlayback() {
        Prefs.ringing = false
        player?.let {
            try { it.stop() } catch (_: Exception) {}
            it.release()
        }
        player = null
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
        focusRequest?.let {
            (getSystemService(AUDIO_SERVICE) as AudioManager).abandonAudioFocusRequest(it)
            focusRequest = null
        }
    }

    override fun onDestroy() {
        stopPlayback()
        super.onDestroy()
    }
}
