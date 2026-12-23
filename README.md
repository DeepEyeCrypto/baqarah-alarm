# Baqarah Alarm 🕌

**A beautiful Islamic alarm clock for Android** — set a time, and it plays the **full Surah Al-Baqarah recitation** (with Urdu tarjuma, recited by Imam Al-Sudais & Shuraim) at exactly that moment, every day.

<p>
  <img alt="Platform" src="https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android">
  <img alt="Language" src="https://img.shields.io/badge/Kotlin-1.9-7F52FF?logo=kotlin">
  <img alt="License" src="https://img.shields.io/badge/License-MIT-gold">
</p>

## ✨ Features

- ⏰ **Exact-time alarm** — `AlarmManager.setAlarmClock()` fires precisely, even in Doze mode
- 📻 **Full audio playback** — plays your chosen recitation start-to-finish (~3h) in a foreground service with a partial wake-lock, so it never stops with the screen off
- 🌙 **Islamic-futuristic UI** — dark emerald theme, gold Rub el Hizb (8-point star) logo, geometric watermark pattern, Arabic calligraphy header
- 🔄 **Daily repeat** — one toggle, reschedules itself after every fire
- 📱 **Reboot-proof** — alarms reschedule automatically after device restart
- 🔔 **Full-screen alarm** — wakes the screen, shows over the lock screen with Stop / Snooze (10 min)
- 📻 **Recitation built-in** — Surah Al-Baqarah (Al-Sudais & Shuraim, Urdu tarjuma, ~3h) is **bundled inside the APK** (`res/raw/baqarah.mp3`) — zero setup, no file choosing needed. A custom mp3 can still be picked as an override.
- 📳 **Haptic feedback** + audio-focus handling + error notifications with deep links

## 📸 Screens

| Home | Alarm ringing |
|---|---|
| Time picker card, gold hero button, daily-repeat toggle, live status | Full-screen UI with Arabic greeting, live time, Stop / Snooze |

## 🚀 Install

Download the latest APK from [Releases](../../releases), enable "Install unknown apps" for your browser, and install.

> **Android 12+ note:** on first use, allow the **"Alarms & reminders"** special permission when prompted — without it, the system won't deliver exact alarms.
>
> **Battery tip:** on MIUI/ColorOS/realme UI, set the app to **Unrestricted** battery so background playback isn't killed.

## 🛠️ Build from source

```bash
git clone https://github.com/DeepEyeCrypto/baqarah-alarm.git
cd baqarah-alarm
# Android Studio: just open and Run
# CLI: gradle assembleDebug  (requires JDK 17, Android SDK 34)
```

## 🏗️ How it works

```
MainActivity (time picker + file picker)
        │  AlarmScheduler.setAlarmClock()
        ▼
AlarmReceiver ──► AlarmService (foreground, mediaPlayback type)
        │              │  MediaPlayer + USAGE_ALARM + wake-lock
        ▼              ▼
(reschedules tomorrow)  AlarmActivity (full-screen intent)
                          ├── Stop   ─► stops playback
                          └── Snooze ─► reschedules +10 min
BootReceiver ─► reschedules after reboot
```

## 🤝 Contributing

Issues and PRs welcome. Kya badlav chahiye — batao!

## 📄 License

[MIT](LICENSE) — free to use, modify, and distribute.

> The bundled recitation (`app/src/main/res/raw/baqarah.mp3`) is from QuranUrdu.com (Imam Al-Sudais & Shuraim with Urdu translation), included for personal devotional use. If you redistribute it commercially, verify the source's licensing terms first.
