# MedicalClock

**Your treatment hub.** A 100% local medical alarm clock for Android: diagnoses, medications with reference information, indications and tips; **advanced alarm schedules**; honest dose logging; inventory, prescription and pharmacy refill requests; injection-site rotation; statistics with a heatmap calendar; **native PDF report**; ZIP backup with photos; widget, quick tile and much more.

Free, no subscriptions, no accounts, no ads and no trackers. Everything lives only on your phone.

[Español](README.md) · [Portfolio](https://pyramidbuilder-portfolio.pyramidbuilder1.workers.dev/?lang=en) · [Latest APK](https://github.com/quick-sigma/MedicalClock/releases/latest)

## What it does

- **Treatments and Home:** diagnoses, treatments, medications and daily overview with grouped doses (“Take all”).
- **Alarms:** fixed times with per-slot doses, every N hours with a daily window, step plans, weekdays, active/pause cycles, start/end dates and floating intervals; AlarmManager.setAlarmClock with rescheduling after reboot and time changes; persistent reminders; 5 s undo and audited time corrections.
- **Honest skip reasons (v1.2.0–1.2.1):** “I didn't take it” and “I'm not going to take it” on the alarm screen and notification, with reason and optional note; they count in adherence stats and are broken down by reason (Total / 30 / 7 days, justified vs unjustified) in Stats and the doctor summary.
- **Inventory (v1.2.2):** stock with automatic deduction, refill, low-stock and expiry alerts including post-opening use, prescriptions, pharmacy/doctor shortcuts, box photo and a **Load pillbox** button for 7 / 14 / 28 / 30 days (daily doses × units per dose, rounded up).
- **Reports and backup:** native PDF report with date range (All / 7 / 30 / 90 days), ZIP/CSV backup with photos and import (replace or merge), rotating local backups.
- **Extras:** home widget, quick-settings tile, optional persistent notification, travel mode and a reliability check with a test alarm.

## Privacy

100% local-first: SQLite on the phone, no accounts, cloud, ads or trackers. It is a personal log and reminder: it does not diagnose, prescribe or replace a professional, and it is not a medical device.

## Install

1. **Obtainium:** add `https://github.com/quick-sigma/MedicalClock` or use the Obtainium deep link from the Spanish README.
2. **Direct APK:** download `MedicalClock-v1.2.2.apk` from [Releases](https://github.com/quick-sigma/MedicalClock/releases/latest).
3. **ADB:** `adb install -r MedicalClock-v1.2.2.apk`.

Requires Android 8+ (minSdk 23, targetSdk 35).

## Build and test

```bash
./gradlew test                 # 34 JVM unit tests
./gradlew assembleDebug        # debug APK
./gradlew connectedDebugAndroidTest  # 7 instrumented tests (device required)
```

- **34 JVM unit tests + 7 instrumented tests** (41/41), plus 75 E2E checks with UI Automator on the debug build.
- Release APKs are signed and published by GitHub Actions on version tags; same release signature across versions.
- APK size: ~2.96 MB. Cold start measured at 861 ms on a Redmi A1+ (Android 12).

## Tech stack

Kotlin · Android Views/XML · SQLite · AlarmManager · Gradle · GitHub Actions · Obtainium.

## Links

- **Portfolio:** https://pyramidbuilder-portfolio.pyramidbuilder1.workers.dev/?lang=en
- **Spanish documentation:** [README.md](README.md) · `docs/FEATURES.md` · `docs/ARQUITECTURA.md` · `docs/TESTING.md`
- **License:** MIT.

> Note: the Android UI is currently in Spanish. English UI resources are pending; this English README covers the public project overview.
