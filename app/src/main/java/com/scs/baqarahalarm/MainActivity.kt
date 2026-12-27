package com.scs.baqarahalarm

import android.Manifest
import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.util.Log
import android.app.WallpaperManager
import android.widget.Button
import android.widget.CompoundButton
import android.widget.LinearLayout
import android.widget.NumberPicker
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var npHour: NumberPicker
    private lateinit var npMinute: NumberPicker
    private lateinit var btnAm: Button
    private lateinit var btnPm: Button
    private var pmSelected = false
    private lateinit var cbDaily: CompoundButton
    private lateinit var cbAutoUpdate: CompoundButton
    private lateinit var cbMonet: CompoundButton
    private lateinit var tvStatus: TextView
    private lateinit var tvFile: TextView
    private lateinit var tvUpdate: TextView
    private lateinit var btnUpdate: Button
    private lateinit var btnCheckUpdate: Button
    private lateinit var tabBar: MeniscusTabBar
    private lateinit var tvDebugLog: TextView
    private lateinit var tvVersion: TextView
    private var knownVersion: String = ""
    private lateinit var sectionAlarm: LinearLayout
    private lateinit var sectionAudio: LinearLayout
    private lateinit var sectionSettings: LinearLayout
    private lateinit var sectionPrayer: LinearLayout
    private lateinit var rowsContainer: LinearLayout
    private lateinit var tvPrayerStatus: TextView
    private lateinit var btnGps: Button
    private lateinit var btnMethod: Button
    private lateinit var btnAsr: Button
    private lateinit var etLat: android.widget.EditText
    private lateinit var etLng: android.widget.EditText
    private lateinit var btnManual: Button
    private var rowsLoading = false
    private var prayerRows = arrayOfNulls<PrayerRow>(5)
    private var pendingUpdate: UpdateChecker.Update? = null
    private var pendingInstall = false
    private var installAwaited = false
    private var installStartedAt = 0L
    private var installWarnAt = 0L

    private val notifPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    private val pickFile =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            uri?.let { copyAudio(it) }
        }

    /** Update APK download complete hone par install prompt khol do */
    private val downloadReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context, intent: Intent) {
            if (intent.action == DownloadManager.ACTION_DOWNLOAD_COMPLETE) {
                val id = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1)
                android.util.Log.d("BaqarahAlarm", "download complete id=$id lastId=${Prefs.lastDownloadId}")
                updateDebugLog()
                if (id == Prefs.lastDownloadId) {
                    if (Prefs.pendingVersion.isNotEmpty() && Prefs.pendingVersion != currentVersion()) {
                        DebugLog.d("download complete id=$id -> install prompt (pending=${Prefs.pendingVersion})")
                        val foreground = this@MainActivity.lifecycle.currentState
                            .isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)
                        if (foreground) promptInstall()
                        else AutoUpdate.notifyReady(ctx, Prefs.pendingVersion)
                    } else {
                        DebugLog.d("download complete id=$id but already installed v${currentVersion()}")
                    }
                } else {
                    Toast.makeText(ctx, "Download id mismatch ($id vs ${Prefs.lastDownloadId})", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        cbDaily = findViewById(R.id.cbDaily)
        cbAutoUpdate = findViewById(R.id.cbAutoUpdate)
        cbMonet = findViewById(R.id.cbMonet)
        tvStatus = findViewById(R.id.tvStatus)
        tvFile = findViewById(R.id.tvFile)
        tvUpdate = findViewById(R.id.tvUpdate)
        btnUpdate = findViewById(R.id.btnUpdate)
        btnCheckUpdate = findViewById(R.id.btnCheckUpdate)
        tabBar = findViewById(R.id.tabBar)
        tvDebugLog = findViewById(R.id.tvDebugLog)
        tvVersion = findViewById(R.id.tvVersion)
        tvVersion.text = "App v${currentVersion()} · pending=${Prefs.pendingVersion.ifEmpty { "—" }}"
        knownVersion = currentVersion()
        sectionAlarm = findViewById(R.id.sectionAlarm)
        sectionAudio = findViewById(R.id.sectionAudio)
        sectionSettings = findViewById(R.id.sectionSettings)
        sectionPrayer = findViewById(R.id.sectionPrayer)
        rowsContainer = findViewById(R.id.rowsContainer)
        tvPrayerStatus = findViewById(R.id.tvPrayerStatus)
        btnGps = findViewById(R.id.btnGps)
        btnMethod = findViewById(R.id.btnMethod)
        btnAsr = findViewById(R.id.btnAsr)
        etLat = findViewById(R.id.etLat)
        etLng = findViewById(R.id.etLng)
        btnManual = findViewById(R.id.btnManual)
        buildPrayerRows()
        setupPrayerUi()

        // Meniscus liquid tab bar — Alarm | Audio | Settings | Namaz
        tabBar.tabs = listOf(
            MeniscusTabBar.Tab("Alarm", 0xFFE8C766.toInt(),
                ContextCompat.getDrawable(this, R.drawable.ic_tab_alarm)),
            MeniscusTabBar.Tab("Audio", 0xFF2FBF8F.toInt(),
                ContextCompat.getDrawable(this, R.drawable.ic_tab_audio)),
            MeniscusTabBar.Tab("Settings", 0xFFE8935A.toInt(),
                ContextCompat.getDrawable(this, R.drawable.ic_tab_settings)),
            MeniscusTabBar.Tab("Namaz", 0xFF7FD1C0.toInt(),
                ContextCompat.getDrawable(this, R.drawable.ic_tab_prayer))
        )
        tabBar.listener = object : MeniscusTabBar.Listener {
            override fun onTabSelected(index: Int) = switchSection(index)
        }
        applyMonet()   // Monet dynamic color (agar ON hai to)

        npHour = findViewById(R.id.npHour)
        npMinute = findViewById(R.id.npMinute)
        npHour.minValue = 1
        npHour.maxValue = 12
        npHour.wrapSelectorWheel = true
        npMinute.minValue = 0
        npMinute.maxValue = 59
        npMinute.wrapSelectorWheel = true
        pmSelected = false
        btnAm = findViewById(R.id.btnAm)
        btnPm = findViewById(R.id.btnPm)
        npHour.setOnValueChangedListener { _, _, _ -> syncToPrefs() }
        npMinute.setOnValueChangedListener { _, _, _ -> syncToPrefs() }
        btnAm.setOnClickListener { setPm(false) }
        btnPm.setOnClickListener { setPm(true) }
        updateAmPmUi()
        syncPickersFromPrefs()
        DebugLog.d("time pickers ready (12h, am/pm toggle)")
        cbAutoUpdate.isChecked = Prefs.autoUpdate
        AutoUpdate.ensureSchedule(this)   // daily background check (agar autoUpdate ON)
        cbMonet.isChecked = Prefs.monetColor
        if (Build.VERSION.SDK_INT < 31) cbMonet.isEnabled = false // Monet wallpaper extraction API 31+

        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        btnCheckUpdate.setOnClickListener {
            Toast.makeText(this, R.string.checking_update, Toast.LENGTH_SHORT).show()
            checkForUpdate(forceToast = true)
        }
        findViewById<Button>(R.id.btnCancel).setOnClickListener { cancelAlarm() }
        // Set alarm button — iska listener pehle se hi tha nahi (dead button), ab wired
        findViewById<Button>(R.id.btnSet).setOnClickListener {
            try {
                setAlarm()
            } catch (e: Exception) {
                DebugLog.e("setAlarm failed: ${e.message}")
                Toast.makeText(this, "Set alarm mein error: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
        findViewById<Button>(R.id.btnTest).setOnClickListener { testPlay() }
        findViewById<Button>(R.id.btnChooseFile).setOnClickListener {
            pickFile.launch(arrayOf("audio/mpeg", "audio/*"))
        }
        btnUpdate.setOnClickListener { onUpdateButtonClicked() }
        findViewById<android.widget.Button>(R.id.btnTestMinute).setOnClickListener { testAlarmMinute() }
        findViewById<android.widget.Button>(R.id.btnExactPerm).setOnClickListener {
            DebugLog.d("open exact alarm settings")
            AlarmScheduler.openExactAlarmSettings(this)
        }
        cbAutoUpdate.setOnCheckedChangeListener { _, checked ->
            Prefs.autoUpdate = checked
            if (checked) {
                AutoUpdate.ensureSchedule(this)
                checkForUpdate(forceToast = false)
            }
        }
        cbMonet.setOnCheckedChangeListener { _, checked ->
            Prefs.monetColor = checked
            applyMonet()
        }

        // Download complete receiver
        // Android 14+ (targetSdk 34): RECEIVER_NOT_EXPORTED flag ke bina SecurityException crash
        androidx.core.content.ContextCompat.registerReceiver(
            this, downloadReceiver,
            IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE),
            androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED
        )

        // Screen wapas aaye to purana download ka status poll karo
        // (app background mein download ho gaya ho to prompt miss ho jaata tha)
        pollDownload()

        AutoUpdate.maybeNotifyDownloaded(this)

        refreshStatus()

        // Notification ka "Install" tap -> install prompt (activity se hi kholta hai)
        if (intent?.getBooleanExtra(AutoUpdate.EXTRA_NOW_INSTALL, false) == true) {
            intent.putExtra(AutoUpdate.EXTRA_NOW_INSTALL, false)
            DebugLog.d("notification install tap -> promptInstall")
            promptInstall()
        }
    }

    override fun onResume() {
        super.onResume()
        // App bahar se install/update ho gaya ho to stale pending clear karo
        if (knownVersion.isNotEmpty() && currentVersion() != knownVersion) {
            DebugLog.d("app version changed ${knownVersion} -> ${currentVersion()}: pending clear")
            Prefs.pendingVersion = ""
            Prefs.installAttemptId = -1
            updateFile().delete()
            knownVersion = currentVersion()
            refreshVersionUi()
        }
        // Stability: permission revoke/time-change ke baad wapas aane par reschedule + watchdog
        if (Prefs.enabled) AlarmScheduler.schedule(this)
        refreshStatus()
        if (Prefs.hasLocation && (0..4).any { Prefs.prayerEnabled(it) }) refreshPrayer()
        // Auto-update: 6 ghante mein ek check (agar autoUpdate ON) + background notification
        if (Prefs.autoUpdate &&
            System.currentTimeMillis() - Prefs.lastUpdateCheck > 6 * 60 * 60 * 1000L) {
            checkForUpdate(forceToast = false)
        }
        // Install settings wapas aaye to retry karo (agar permission ab allow hai)
        if (pendingInstall) {
            val dest = updateFile()
            if (dest.exists() && packageManager.canRequestPackageInstalls()) {
                pendingInstall = false
                promptInstall()
            } else {
                pendingInstall = false
                DebugLog.d("install permission still not granted -> user ko Update button dabana padega")
            }
        }
        // Aur agar purana download ho par install try nahi hua (process kill etc.) to prompt
        val id = Prefs.lastDownloadId
        val file = updateFile()
        if (id > 0 && isUpdatePending() &&
            Prefs.installAttemptId != id && file.exists()
        ) {
            DebugLog.d("onResume: retry install prompt (pending=${Prefs.pendingVersion})")
            Prefs.installAttemptId = id
            promptInstall()
        }
        // Install popup khula par kuch hua na ho (app wapas aaya) -> feedback
        if (installAwaited) {
            val pending = Prefs.pendingVersion
            if (pending.isNotEmpty() && currentVersion() == pending) {
                installAwaited = false
                DebugLog.d("install SUCCESS v${currentVersion()}")
                Prefs.pendingVersion = ""
                Prefs.installAttemptId = -1
                updateFile().delete()
                refreshVersionUi()
                updateDebugLog()
                Toast.makeText(this, "Update install ho gaya: v${currentVersion()}", Toast.LENGTH_LONG).show()
            } else if (System.currentTimeMillis() - installStartedAt > 10_000L &&
                pending.isNotEmpty() && pending != currentVersion() &&
                System.currentTimeMillis() - installWarnAt > 10 * 60 * 1000L
            ) {
                installAwaited = false
                installWarnAt = System.currentTimeMillis()
                DebugLog.d("install popup nahi aaya (still v${currentVersion()}, pending=$pending)")
                Toast.makeText(this,
                    "Install popup nahi aaya — Settings > Apps > Baqarah Alarm > Special access > Install unknown apps allow karo, phir Update button dabao",
                    Toast.LENGTH_LONG).show()
            }
        }
    }

    override fun onDestroy() {
        unregisterReceiver(downloadReceiver)
        super.onDestroy()
    }

    // ---------- Update system ----------

    private fun refreshVersionUi() {
        tvVersion.text = "App v${currentVersion()} · pending=${Prefs.pendingVersion.ifEmpty { "—" }}"
    }

    private fun logUpdate(msg: String) = DebugLog.d("update: $msg")

    private fun updateFile(): File =
        File(getExternalFilesDir(null) ?: filesDir, "baqarah-update.apk")

    /** Update button: file ho to install prompt, nahi to download, na ho to check */
    private fun isUpdatePending(): Boolean =
        Prefs.pendingVersion.isNotEmpty() && UpdateChecker.isNewerVersion(Prefs.pendingVersion, currentVersion())

    private fun onUpdateButtonClicked() {
        val file = updateFile()
        val pending = Prefs.pendingVersion
        if (file.exists() && file.length() > 0 && pending.isNotEmpty() && !isUpdatePending()) {
            // Purana/stale file (installed version se equal ya purana) -> hatao aur dobara check
            DebugLog.d("update btn: stale file v$pending vs installed ${currentVersion()} -> clear + check")
            file.delete()
            Prefs.pendingVersion = ""
            updateDebugLog()
            checkForUpdate(forceToast = true)
            return
        }
        if (file.exists() && file.length() > 0 && pending.isNotEmpty()) {
            DebugLog.d("update btn: file exists v$pending -> install prompt")
            updateDebugLog()
            promptInstall()
        } else if (pendingUpdate != null) {
            downloadUpdate(pendingUpdate!!)
        } else {
            DebugLog.d("update btn: nothing pending -> check for update")
            updateDebugLog()
            checkForUpdate(forceToast = true)
        }
    }

    private fun currentVersion(): String =
        try {
            packageManager.getPackageInfo(packageName, 0).versionName ?: "0"
        } catch (_: Exception) { "0" }

    private fun checkForUpdate(forceToast: Boolean) {
        Prefs.lastUpdateCheck = System.currentTimeMillis()
        UpdateChecker.fetch(currentVersion(),
            onResult = { update ->
                logUpdate("check result: ${update?.version ?: "null"} (current=${currentVersion()})")
                runOnUiThread {
                    if (update != null) {
                        pendingUpdate = update
                        Prefs.pendingVersion = update.version
                        refreshVersionUi()
                        tvUpdate.visibility = View.VISIBLE
                        btnUpdate.visibility = View.VISIBLE
                        val sizeMb = if (update.sizeBytes > 0)
                            " · %.1f MB".format(update.sizeBytes / 1024.0 / 1024.0) else ""
                        tvUpdate.text = getString(R.string.update_available,
                            update.version) + sizeMb
                        // Auto-update ON ho to user ka tap bina: download shuru + notification
                        if (Prefs.autoUpdate) {
                            DebugLog.d("check: autoUpdate on -> auto download")
                            AutoUpdate.enqueue(this, update)
                            AutoUpdate.notifyReady(this, update.version)
                        }
                    } else {
                        // Koi update nahi -> purana/banner saaf karo (stale "update available" na rahe)
                        pendingUpdate = null
                        tvUpdate.visibility = View.GONE
                        btnUpdate.visibility = View.GONE
                        if (forceToast) {
                            Toast.makeText(this, R.string.no_update, Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            },
            onError = { msg ->
                android.util.Log.w("UpdateChecker", "check error: $msg")
                runOnUiThread {
                    if (forceToast) {
                        Toast.makeText(this, "Update check fail: $msg", Toast.LENGTH_LONG).show()
                    }
                }
            })
    }

    private fun downloadUpdate(update: UpdateChecker.Update) {
        try {
            val dest = updateFile()
            dest.delete() // purana partial download hatado

            logUpdate("downloading ${update.apkUrl} (${update.version}, ${update.sizeBytes} bytes)")
            val req = DownloadManager.Request(Uri.parse(update.apkUrl))
                .setTitle("Baqarah Alarm v${update.version}")
                .setDescription(getString(R.string.update_downloading))
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
                .setDestinationInExternalFilesDir(this, null, "baqarah-update.apk")

            val dm = getSystemService(DOWNLOAD_SERVICE) as DownloadManager
            Prefs.lastDownloadId = dm.enqueue(req)
            Prefs.pendingVersion = update.version
            logUpdate("enqueued id=${Prefs.lastDownloadId} v${update.version}")
            updateDebugLog()
            Toast.makeText(this, R.string.update_download_started, Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            android.util.Log.e("BaqarahAlarm", "download enqueue failed: ${e.message}", e)
            // Fallback: browser me release page khol do
            try {
                startActivity(Intent(Intent.ACTION_VIEW,
                    Uri.parse("https://github.com/DeepEyeCrypto/baqarah-alarm/releases"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (_: Exception) {}
        }
    }

    /** onResume par download ka status poll — background mein complete ho gaya ho to prompt */
    private fun pollDownload() {
        val id = Prefs.lastDownloadId
        if (id <= 0) return
        val dm = getSystemService(DOWNLOAD_SERVICE) as DownloadManager
        val cursor = try {
            dm.query(DownloadManager.Query()) // sab download, phir filter karenge
        } catch (e: Exception) {
            android.util.Log.e("BaqarahAlarm", "download query failed: ${e.message}")
            return
        } ?: return

        cursor.use { c ->
            val idIdx = c.getColumnIndexOrThrow(DownloadManager.COLUMN_ID)
            val statusIdx = c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)
            val reasonIdx = c.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON)
            while (c.moveToNext()) {
                if (c.getLong(idIdx) != id) continue
                val status = c.getInt(statusIdx)
                if (status == DownloadManager.STATUS_SUCCESSFUL) {
                    val dest = updateFile()
                    logUpdate("download SUCCESS id=$id size=${dest.length()} pending=${Prefs.pendingVersion} installed=${currentVersion()}")
                    updateDebugLog()
                    // prompt onResume/receiver karta hai (yahan loop se bachne ke liye sirf log)
                } else if (status == DownloadManager.STATUS_FAILED) {
                    val reason = c.getInt(reasonIdx)
                    Log.e("BaqarahAlarm", "download FAILED reason=$reason id=$id")
                    logUpdate("download FAILED reason=$reason")
                    updateDebugLog()
                    Toast.makeText(this, "Download fail (reason $reason) — dobara try karo", Toast.LENGTH_LONG).show()
                } else {
                    logUpdate("download in progress status=$status")
                }
                return
            }
            Log.w("BaqarahAlarm", "download id=$id not found in queue")
            // Queue se hat chuka ho (user ne clear kiya) par file ho to install prompt
            val dest = updateFile()
            if (dest.exists() && Prefs.pendingVersion.isNotEmpty() && Prefs.pendingVersion != currentVersion()) {
                logUpdate("queue missing but file exists v${Prefs.pendingVersion} -> install prompt")
                updateDebugLog()
                Prefs.lastPromptedId = id
                promptInstall()
            }
        }
    }

    private fun promptInstall() {
        DebugLog.d("promptInstall CALL lastId=${Prefs.lastDownloadId} pending=${Prefs.pendingVersion} installed=${currentVersion()} canReq=${packageManager.canRequestPackageInstalls()}")
        if (Prefs.pendingVersion.isNotEmpty() && !UpdateChecker.isNewerVersion(Prefs.pendingVersion, currentVersion())) {
            // Purana/equal version install karne ki koshish -> refuse (installer block karta hai)
            val staleV = Prefs.pendingVersion
            val stale = updateFile()
            if (stale.exists()) stale.delete()
            Prefs.pendingVersion = ""
            DebugLog.d("promptInstall: pending v$staleV not newer than installed v${currentVersion()} -> stale file clear")
            updateDebugLog()
            Toast.makeText(this, "Update latest hai (installed v${currentVersion()})", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            val dest = updateFile()
            DebugLog.d("promptInstall file=${dest.absolutePath} exists=${dest.exists()} size=${if (dest.exists()) dest.length() else -1}")
            if (!dest.exists()) {
                Log.w("BaqarahAlarm", "promptInstall: file missing ${dest.absolutePath}")
                Toast.makeText(this, R.string.update_install_failed, Toast.LENGTH_LONG).show()
                return
            }
            // Android 8+: install ke liye app ko "install unknown apps" allow hona chahiye
            if (!packageManager.canRequestPackageInstalls()) {
                pendingInstall = true
                DebugLog.d("install permission not granted -> open settings")
                Toast.makeText(this, "Pehle Settings mein 'Install unknown apps' allow karo", Toast.LENGTH_LONG).show()
                startActivity(
                    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:$packageName"))
                )
                return
            }
            // Install intent shuru -> attempt mark karo (retry loop ke liye)
            Prefs.installAttemptId = Prefs.lastDownloadId
            val uri = FileProvider.getUriForFile(
                this, "$packageName.fileprovider", dest)
            DebugLog.d("promptInstall uri=$uri")
            val install = Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            installAwaited = true
            installStartedAt = System.currentTimeMillis()
            startActivity(install)
            DebugLog.d("promptInstall: install intent started")
        } catch (e: Exception) {
            android.util.Log.w("BaqarahAlarm", "promptInstall failed: ${e.message}", e)
            DebugLog.e("promptInstall failed: ${e.message}")
            Toast.makeText(this, R.string.update_install_failed, Toast.LENGTH_LONG).show()
        }
    }

    // ---------- Alarm ----------

    private fun setAlarm() {
        val exact = AlarmScheduler.canScheduleExact(this)
        syncToPrefs()
        DebugLog.d("setAlarm: ui=${npHour.value} ${if (pmSelected) "PM" else "AM"}:${npMinute.value} -> 24h=${Prefs.hour}:${Prefs.minute} exact=$exact")
        Prefs.daily = cbDaily.isChecked
        Prefs.enabled = true
        AlarmScheduler.schedule(this)
        refreshStatus()
        val next = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date(Prefs.nextTrigger()))
        if (exact) {
            DebugLog.d("setAlarm exact=true next=$next")
            Toast.makeText(this, "Alarm set: $next", Toast.LENGTH_SHORT).show()
        } else {
            DebugLog.d("setAlarm exact=false (inexact)")
            Toast.makeText(this,
                "Alarm set (inexact) — Settings > Apps > Special access > Alarms & reminders allow karo",
                Toast.LENGTH_LONG).show()
        }
    }

    /** 12h picker + AM/PM toggle -> 24h prefs */
    private fun syncToPrefs() {
        val h12 = npHour.value
        Prefs.hour = if (h12 == 12) (if (pmSelected) 12 else 0) else h12 + (if (pmSelected) 12 else 0)
        Prefs.minute = npMinute.value
    }

    /** prefs -> 12h picker + AM/PM */
    private fun syncPickersFromPrefs() {
        val h24 = Prefs.hour
        pmSelected = h24 >= 12
        val h12 = when (h24 % 12) { 0 -> 12; else -> h24 % 12 }
        npHour.value = h12
        npMinute.value = Prefs.minute
        updateAmPmUi()
    }

    private fun setPm(pm: Boolean) {
        pmSelected = pm
        updateAmPmUi()
        syncToPrefs()
    }

    /** AM/PM dono buttons — selected ka background gold, text black */
    private fun updateAmPmUi() {
        val gold = ContextCompat.getColor(this, R.color.gold)
        val textPrimary = ContextCompat.getColor(this, R.color.text_primary)
        btnAm.backgroundTintList = ColorStateList.valueOf(if (!pmSelected) gold else Color.TRANSPARENT)
        btnPm.backgroundTintList = ColorStateList.valueOf(if (pmSelected) gold else Color.TRANSPARENT)
        btnAm.setTextColor(if (!pmSelected) Color.BLACK else textPrimary)
        btnPm.setTextColor(if (pmSelected) Color.BLACK else textPrimary)
    }

    /** 1 minute ke baad ka test alarm — scheduling + fire + playback end-to-end */
    private fun testAlarmMinute() {
        val target = System.currentTimeMillis() + 60_000L
        val cal = java.util.Calendar.getInstance().apply { timeInMillis = target }
        Prefs.hour = cal.get(java.util.Calendar.HOUR_OF_DAY)
        Prefs.minute = cal.get(java.util.Calendar.MINUTE)
        Prefs.daily = false
        Prefs.enabled = true
        AlarmScheduler.scheduleAt(this, target)
        syncPickersFromPrefs()
        refreshStatus()
        val fmt = SimpleDateFormat("hh:mm:ss", Locale.getDefault()).format(Date(target))
        DebugLog.d("testAlarmMinute -> $target")
        Toast.makeText(this, "Test alarm set: $fmt — 1 minute dekho", Toast.LENGTH_LONG).show()
    }

    private fun cancelAlarm() {
        AlarmScheduler.cancel(this)
        Prefs.enabled = false
        refreshStatus()
        Toast.makeText(this, R.string.alarm_cancelled, Toast.LENGTH_SHORT).show()
    }

    /** Monet/Material You: wallpaper se primary color nikal ke tab bar ke bead/glow pe lagana */
    private fun applyMonet() {
        if (Build.VERSION.SDK_INT < 31 || !Prefs.monetColor) {
            tabBar.dynamicAccent = null
            return
        }
        try {
            val colors = WallpaperManager.getInstance(this).getWallpaperColors(
                WallpaperManager.FLAG_SYSTEM
            )
            val color = colors?.getPrimaryColor()
            tabBar.dynamicAccent = if (color != null) color.toArgb() else null
        } catch (_: Exception) {
            tabBar.dynamicAccent = null
        }
    }

    private fun testPlay() {
        startForegroundService(Intent(this, AlarmService::class.java))
    }

    /** Meniscus tab bar se section switch */
    private fun switchSection(index: Int) {
        sectionAlarm.visibility   = if (index == 0) View.VISIBLE else View.GONE
        sectionAudio.visibility   = if (index == 1) View.VISIBLE else View.GONE
        sectionSettings.visibility = if (index == 2) View.VISIBLE else View.GONE
        sectionPrayer.visibility  = if (index == 3) View.VISIBLE else View.GONE
        // Content cross-fade — UI ka smooth feel
        val newSection = when (index) {
            0 -> sectionAlarm
            1 -> sectionAudio
            2 -> sectionSettings
            else -> sectionPrayer
        }
        newSection.alpha = 0f
        newSection.animate().alpha(1f).setDuration(150).start()
    }

    private fun refreshStatus() {
        // Built-in audio app ke andar bundled hai; custom file sirf override hai
        val custom = AlarmService.audioFile(this).exists()
        tvFile.text = if (custom) getString(R.string.file_custom)
                       else getString(R.string.file_builtin)

        tvStatus.text = if (!Prefs.enabled) getString(R.string.status_off)
        else {
            val fmt = SimpleDateFormat("hh:mm a, EEE d MMM", Locale.getDefault())
            val base = fmt.format(Date(Prefs.nextTrigger())) + if (Prefs.daily) " · daily" else " · one-shot"
            val perm = if (AlarmScheduler.canScheduleExact(this)) " · exact"
                       else " · inexact (permission missing)"
            base + perm
        }
        updateDebugLog()
        refreshVersionUi()
    }

    private fun updateDebugLog() {
        // File read UI thread par nahi (Settings tab har refresh par padhta tha)
        Thread {
            val tail = DebugLog.tail(10)
            runOnUiThread { tvDebugLog.text = "Log (adb logcat -s BaqarahAlarm):\n$tail" }
        }.start()
    }

    private fun copyAudio(uri: Uri) {
        // Poora mp3 (10-50MB) UI thread par copy = jank/ANR. Background thread +
        // atomic tmp->rename: fail hone par partial file recitation ko overwrite
        // nahi karti (bundled baqarah.mp3 fallback safe rehta hai).
        val out = AlarmService.audioFile(this)
        Thread {
            var ok = false
            try {
                val tmp = File(cacheDir, out.name + ".tmp")
                tmp.delete()
                contentResolver.openInputStream(uri)?.use { input ->
                    tmp.outputStream().use { output -> input.copyTo(output) }
                    if (tmp.length() > 0L) {
                        if (out.exists()) out.delete()
                        ok = tmp.renameTo(out)
                    }
                }
                if (!ok) tmp.delete()
            } catch (_: Exception) {
            }
            runOnUiThread {
                if (ok) {
                    refreshStatus()
                    Toast.makeText(this, R.string.file_copied, Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this, R.string.file_copy_failed, Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    // ---------- Namaz / 5 prayers ----------
    private data class PrayerRow(
        val index: Int,
        val time: TextView,
        val toggle: SwitchCompat,
        val adj: Button
    )

    private fun buildPrayerRows() {
        for (i in 0..4) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                val pad = (4 * resources.displayMetrics.density).toInt()
                setPadding(pad, pad / 2, pad, pad / 2)
            }
            val name = TextView(this).apply {
                text = PrayerTimes.NAMES[i]
                textSize = 15f
                setTextColor(ContextCompat.getColor(this@MainActivity, R.color.text_primary))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            val time = TextView(this).apply {
                text = "—:—"
                textSize = 15f
                setTextColor(ContextCompat.getColor(this@MainActivity, R.color.gold))
            }
            val toggle = SwitchCompat(this).apply {
                isChecked = Prefs.prayerEnabled(i)
                setOnCheckedChangeListener { _, checked ->
                    if (rowsLoading) return@setOnCheckedChangeListener
                    Prefs.setPrayerEnabled(i, checked)
                    refreshPrayer()
                }
            }
            val adj = Button(this).apply {
                text = "±0"
                textSize = 12f
                minWidth = (84 * resources.displayMetrics.density).toInt()
                setOnClickListener {
                    val next = when (Prefs.prayerOffset(i)) { 0 -> -15; -15 -> 15; else -> 0 }
                    Prefs.setPrayerOffset(i, next)
                    refreshPrayer()
                }
            }
            row.addView(name)
            row.addView(time)
            row.addView(toggle)
            row.addView(adj)
            rowsContainer.addView(row)
            prayerRows[i] = PrayerRow(i, time, toggle, adj)
        }
    }

    /** Times update + alarms reschedule (location/method/Asr/toggle/offset ke baad) */
    private fun refreshPrayer() {
        if (!::rowsContainer.isInitialized) return
        if (!Prefs.hasLocation) {
            tvPrayerStatus.text = "Location nahi — GPS lo ya manual lat/lng daalo"
            for (r in prayerRows) r?.time?.text = "—:—"
            PrayerScheduler.cancelAll(this)
            return
        }
        val tz = java.time.ZoneId.systemDefault()
        val times = PrayerTimes.compute(
            java.time.LocalDate.now(tz), Prefs.lat, Prefs.lng, tz.id,
            PrayerTimes.method(Prefs.methodIndex), Prefs.asrHanafi
        )
        val fmt = java.text.SimpleDateFormat("HH:mm", java.util.Locale.US)
        rowsLoading = true
        prayerRows.forEachIndexed { i, row ->
            if (row == null) return@forEachIndexed
            row.time.text = fmt.format(java.util.Date(times[PrayerTimes.NAMES[i]] ?: 0L))
            row.toggle.isChecked = Prefs.prayerEnabled(i)
            row.adj.text = when (Prefs.prayerOffset(i)) { 0 -> "±0"; -15 -> "−15"; else -> "+15" }
        }
        rowsLoading = false
        val m = PrayerTimes.method(Prefs.methodIndex)
        btnMethod.text = "Method: ${m.name}"
        btnAsr.text = "Asr: ${if (Prefs.asrHanafi) "Hanafi" else "Standard"}"
        tvPrayerStatus.text = "${m.name} · location set · ${PrayerTimes.NAMES.joinToString(" / ")}"
        PrayerScheduler.scheduleAll(this)
    }

    private fun setupPrayerUi() {
        btnGps.setOnClickListener {
            if (!PrayerLocation.hasPermission(this)) {
                androidx.core.app.ActivityCompat.requestPermissions(
                    this,
                    arrayOf(
                        android.Manifest.permission.ACCESS_FINE_LOCATION,
                        android.Manifest.permission.ACCESS_COARSE_LOCATION
                    ),
                    1001
                )
                return@setOnClickListener
            }
            tvPrayerStatus.text = "GPS lo raha hua..."
            PrayerLocation.getFix(
                this,
                { lat, lng -> runOnUiThread {
                    Prefs.lat = lat
                    Prefs.lng = lng
                    Prefs.hasLocation = true
                    etLat.setText(String.format(java.util.Locale.US, "%.5f", lat))
                    etLng.setText(String.format(java.util.Locale.US, "%.5f", lng))
                    refreshPrayer()
                } },
                { msg -> runOnUiThread { tvPrayerStatus.text = msg } }
            )
        }
        btnMethod.setOnClickListener {
            Prefs.methodIndex = (Prefs.methodIndex + 1) % PrayerTimes.methods.size
            refreshPrayer()
        }
        btnAsr.setOnClickListener {
            Prefs.asrHanafi = !Prefs.asrHanafi
            refreshPrayer()
        }
        btnManual.setOnClickListener {
            val lat = etLat.text.toString().toDoubleOrNull()
            val lng = etLng.text.toString().toDoubleOrNull()
            if (lat == null || lng == null || lat !in -90.0..90.0 || lng !in -180.0..180.0) {
                tvPrayerStatus.text = "Lat/Lng galat — lat -90..90, lng -180..180"
                return@setOnClickListener
            }
            Prefs.lat = lat
            Prefs.lng = lng
            Prefs.hasLocation = true
            refreshPrayer()
        }
        refreshPrayer()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 1001) {
            val granted = grantResults.isNotEmpty() &&
                grantResults[0] == android.content.pm.PackageManager.PERMISSION_GRANTED
            if (granted) btnGps.performClick()
            else tvPrayerStatus.text = "Location permission deny — namaz times nahi nikal sakte"
        }
    }
}
