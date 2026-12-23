# Baqarah Alarm — Pre-Launch Security Audit

**App:** Baqarah Alarm (`com.scs.baqarahalarm`) — Android 8.0+ (minSdk 26), targetSdk 34
**Repo:** github.com/DeepEyeCrypto/baqarah-alarm
**Audit date:** 2026-12-23
**Method:** source review (manifest, Gradle, code) + APK property verification (`aapt`, `apksigner`).
**Scope note:** ye audit source/artifacts pe review hai. Device runtime testing (exact alarm ke saath Doze, boot reschedule, install/update flow) is environment mein NAHI kiya gaya — wo alag se verify karna hai.

---

## 1. App ka data flow (kya collect hota hai)

| Cheez | Status |
|---|---|
| Network / INTERNET permission | **Nahi** — app kabhi server ko data nahi bhejta |
| Login / accounts / analytics / ads / crash reporting SDKs | **Nahi** — sirf AndroidX + Material dependencies |
| Kisi ka password/token/API key app mein | **Nahi** (signing creds ab repo ke bahar: v2.6) |
| User data | Sirf `SharedPreferences` (MODE_PRIVATE) + private `filesDir` (custom audio) |
| Bundled audio | `res/raw/baqarah.mp3` — app ke andar, network se nahi |

**Conclusion:** app "privacy-friendly by design" hai — koi backend nahi, koi telemetry nahi. Security ka asli risk app ke andar nahi, **distribution/license/policy** ki taraf hai (section 5).

---

## 2. Findings

| # | Severity | Finding | Evidence | Status |
|---|---|---|---|---|
| F-1 | Medium | `allowBackup` default `true` tha — app ke prefs APK backup mein aa sakte the | `AndroidManifest.xml` mein `allowBackup` nahi tha | ✅ **Fixed (v2.7)** — `allowBackup="false"` |
| F-2 | High (release hygiene) | Signing key passwords `build.gradle.kts` mein hardcoded, repo public | commit cad7b90 / 81730d9 tak | ✅ **Fixed (v2.6)** — credentials `local.properties` (git-ignored) se |
| F-3 | Medium | Signing key rotate kiya ja raha tha (purana password history mein tha) | purana keystore public repo mein nahi tha, par rotation safe | ✅ **v2.6** naya keystore, nayi password |
| F-4 | Low | `Log.d("MeniscusTabBar", ...)` debug log release mein bhi chalta rahega | `MeniscusTabBar.kt:300` — sirf index/slots, koi sensitive data nahi | ⚠️ Acceptable; future: `if (BuildConfig.DEBUG)` mein daalna |
| F-5 | Info | `isDebuggable` flag — clean release mein `0` | `aapt dump xmltree` verify (v2.2+) | ✅ Verified |
| F-6 | Info | APK signature valid (`apksigner verify` pass) | v2.6 release | ✅ Verified |
| F-7 | Info | Sirf launcher activity exported hai; baaki sab `exported="false"` | manifest lines 31–69 | ✅ Pass |
| F-8 | Info | `minifyEnabled = false` — R8/shrink on nahi | `app/build.gradle.kts:37` | ⚠️ Optional (size/obfuscation ke liye, security nahi) |

**Koi finding nahi (checks jo pass):** no INTERNET permission, no external-storage permissions, no exported receivers/services, no plaintext secrets in code, MODE_PRIVATE prefs, FileProvider `exported="false"` + grantUriPermissions limited, no WebView/JS bridge, no deep links.

---

## 3. Android 14 / Play policy relevant points

- **`USE_FULL_SCREEN_INTENT`** — Android 14 par Play Store sirf alarm/clock/berau apps ko deta hai. Ye app **alarm app** hai, isliye eligible — par Play mein submit karne par category/policy claim sahi rakhna.
- **Exact alarms (`SCHEDULE_EXACT_ALARM`)** — Android 12+ user se permission maangta hai; Doze/background restrictions ke baawajood alarm ke liye exact alarm + `AlarmManager` setMode exact sahi approach hai (code mein hai). Runtime verify device pe karna hai.
- **Foreground service `mediaPlayback`** — playback ke liye sahi type; notification channel + foreground start ka rule (Android 14) follow hona chahiye — runtime test pending.
- **Boot reschedule** — `BootReceiver` `BOOT_COMPLETED` + `LOCKED_BOOT_COMPLETED` par schedule dobara set karta hai. Runtime test pending.

---

## 4. Kya verify nahi kiya (device pe karna)

Ye maine kar nahi sakta (yahan emulator/phone nahi hai), isliye ye "open" hain:

1. Alarm par exact time pe **poora audio** chalta hai (3h11m ka file — long playback mein crash/nahi)
2. Reboot ke baad alarm khud dobara chalta hai
3. Battery optimization (Doze) ke baad alarm delay/strike nahi hota
4. v2.6/v2.7 install: purana uninstall → naya install; in-app update flow
5. Screen lock / lock screen par AlarmActivity dikhta hai (`showOnLockScreen`, `turnScreenOn` — manifest mein hai)
6. Monet switch ON karo to color actually lagta hai (API 31+ wallpaper path)

---

## 5. Residual risks (jo code se nahi aate, doosre jagah se aate hain)

1. **Audio licensing** — recitation QuranUrdu.com (Al-Sudais/Shuraim + Urdu tarjuma) se hai. Personal/personal-devotional use ke liye theek; **commercial redistribution/Play store listing** ke pehle license/document confirm karna. AI audit ye cover nahi karta — legal risk hai.
2. **Sideload distribution** — user ko Play Protect se "Install anyway" dena padta hai (custom signature app ke liye normal). Iska koi technical fix nahi; sirf transparent documentation.
3. **Signing key ka risk** — ab key `local.properties`/machine par hai. Key ka backup safe rakhna, aur key lose karo to future updates ke liye naya signature + uninstall zaruri (users ko batao). Key ko git/mein share na karo.
4. **targetSdk 34** — Android 15 (targetSdk 35 enforcement) ke saath app edge-to-edge/insets ke saath test karna; ye UI/behavior issue, security nahi.
5. **User device** — purana Android/side-loading ka general risk. App own security ke liye jaada kuch nahi karta.

---

## 6. Recommended roadmap (priority order)

1. **Device testing (section 4)** — sabse zaroori; jo bhi fail ho usi pe fix.
2. `minifyEnabled`/`shrinkResources` on (release) — size kam, obfuscated; test ke baad (alarm receiver/service ke references tootne ka risk).
3. Debug log ko `BuildConfig.DEBUG` ke andar (F-4).
4. Play store ke liye: privacy policy (data collection "none" ke saath), data safety form, audio license docs.
5. Optional: `android:excludeFromRecents`/notification behaviour polish, edge-to-edge insets test (v2.7 ke baad).

---

## 7. Re-run kaise karein

- Manifest/exported/backup: `aapt dump xmltree app-release.apk AndroidManifest.xml`
- Signature: `apksigner verify --print-certs app-release.apk`
- Debuggable flag count: `... | grep -c debuggable` (0 expected)
- Secrets: `git grep -iE "storePassword|keyPass|storeFile"` (kuch publish nahi hona chahiye)

**Status:** app ke core security hygiene ke liye findings kam hain; sabse bada risk **audio license + device runtime verification** hai, jo abhi open hain.
