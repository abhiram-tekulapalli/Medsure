# MedSure

<p align="center">
  <img src="assets/MedSure_%20Offline%20Medicine%20Reminders.png" alt="MedSure - Offline Medicine Reminders" width="100%" />
</p>

<p align="center">
  <strong>Medicine reminders, made simple.</strong>
</p>

<p align="center">
  An offline-first, open-source native Android medicine reminder and adherence tracking application built with Kotlin, Jetpack Compose, and Material 3 — with complete <strong>English</strong> and <strong>Hindi (हिन्दी)</strong> support.
</p>

<p align="center">
  <a href="https://developer.android.com"><img src="https://img.shields.io/badge/Platform-Android%208.0%2B%20(API%2026%2B)-0F5C58?style=for-the-badge" alt="Platform"></a>
  <a href="https://kotlinlang.org"><img src="https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?style=for-the-badge" alt="Kotlin"></a>
  <a href="./PRIVACY_POLICY.md"><img src="https://img.shields.io/badge/Privacy-100%25%20Offline%20%7C%20No%20Internet-2E7D32?style=for-the-badge" alt="Privacy"></a>
  <a href="./LICENSE"><img src="https://img.shields.io/badge/License-MIT-blue?style=for-the-badge" alt="License"></a>
  <a href="https://gradle.org"><img src="https://img.shields.io/badge/Build-Gradle%20Kotlin%20DSL-02303A?style=for-the-badge" alt="Build"></a>
</p>

---

## ✨ Highlights

| Feature | Description |
|---------|-------------|
| **100% Offline & Private** | No `INTERNET` permission, no accounts, no cloud servers, no ads, no analytics. All health data stays on your device. |
| **Full Bilingual Support** | English & Hindi (हिन्दी) — guided onboarding, instant runtime language switching across every screen, dialog, date/time format, and notification without app restart. |
| **Flexible Scheduling** | 6 schedule types: Once daily, Multiple times/day, Selected weekdays, Interval (every X hours), One-time, Custom (weekdays + times + daily window). |
| **Reliable Reminders** | `AlarmManager` exact/inexact alarms, interactive notifications (**Taken / Snooze / Skip**), repeat-until-acknowledged, lock-screen privacy, auto-restore after reboot/timezone changes via `BroadcastReceiver` + `WorkManager`. |
| **Today Dashboard & History** | Daily summary tiles, large accessible touch targets (48dp+), active/archived medicine management, filterable dose history by status/medicine/date range. |
| **JSON Backup & Restore** | Export/import medicines, schedules, history, preferences via Storage Access Framework (zero permissions). Supports **Merge** and **Replace** modes. |
| **Accessible Material 3 UI** | Light/Dark/System themes, custom typography (`Plus Jakarta Sans` & `Noto Sans Devanagari`), adaptive phone/tablet navigation (`NavigationBar` / `NavigationRail`), edge-to-edge layouts. |

---

## 📸 Screenshots

### App Overview

| Today Dashboard | Add Medicine | Hindi Support | History & Settings |
|----------------|--------------|---------------|-------------------|
| <img src="assets/MedSure%20Medicines%20in%20One%20Place.png" alt="Today Dashboard" width="100%"> | <img src="assets/MedSure%20Reminders%20That%20Work%20Your%20Way.png" alt="Add Medicine" width="100%"> | <img src="assets/MedSure%20English%20%26%20Hindi%20Support.png" alt="Hindi Support" width="100%"> | <img src="assets/MedSure%20Data%20Control%20Poster.png" alt="History & Settings" width="100%"> |

### Detailed Views

| Offline First | Stay on Track | App Icon |
|---------------|---------------|----------|
| <img src="assets/MedSure_%20Offline%20Medicine%20Reminders.png" alt="Offline First" width="100%"> | <img src="assets/MedSure_%20Stay%20on%20Track%20Every%20Day.png" alt="Stay on Track" width="100%"> | <img src="assets/MedSure%20Medical%20Reminder%20Icon.png" alt="App Icon" width="100%"> |

---

## 🏗️ Tech Stack & Architecture

MedSure follows a clean **MVVM** architecture with unidirectional state flow and manual dependency injection (`AppContainer`):

| Layer | Technologies |
|-------|--------------|
| **Language & UI** | Kotlin, Jetpack Compose, Material 3, Navigation Compose, Core SplashScreen |
| **Local Storage** | Room (SQLite) for medicines, schedule rules, dose occurrences; Jetpack DataStore Preferences for settings |
| **Scheduling & Background** | `AlarmManager`, `NotificationManager`, `WorkManager` (daily rolling 14-day schedule maintenance), system boot/time-change receivers |
| **Concurrency** | Kotlin Coroutines, `StateFlow` / `Flow` |
| **Testing** | JUnit 4, Coroutines Test, Robolectric + Compose UI Tests |

### Project Structure

```text
app/src/main/java/com/example/
├── MainActivity.kt                   # Edge-to-edge Compose host & splash screen
├── MedSureApplication.kt             # AppContainer DI & background WorkManager init
├── data/
│   ├── backup/                       # JSON backup export/import & validation
│   ├── dao/                          # Room DAOs
│   ├── database/                     # MedSureDatabase & TypeConverters
│   ├── entities/                     # Medicine, ScheduleRule, DoseOccurrence entities
│   └── repository/                   # MedSureRepository
├── domain/
│   ├── model/                        # Enums, schedule drafts, user preferences
│   ├── recurrence/                   # RecurrenceGenerator & ScheduleValidator
│   └── scheduler/                    # ReminderSchedulerEngine (alarm & status coordinator)
├── localization/                     # Instant runtime English/Hindi resource switching
├── notifications/
│   ├── alarm/                        # AlarmManager exact/inexact scheduler
│   ├── channels/                     # Notification channels & interactive reminders
│   ├── receiver/                     # Alarm, notification action, and boot/time receivers
│   └── worker/                       # DailyScheduleMaintenanceWorker
├── preferences/                      # Jetpack DataStore repository
├── ui/
│   ├── components/                   # Reusable badges, empty states, dialogs
│   ├── dashboard/                    # Today screen & ViewModel
│   ├── history/                      # History screen & ViewModel
│   ├── medicines/                    # Medicines list, detail, add/edit form & ViewModel
│   ├── navigation/                   # Adaptive NavHost shell
│   ├── onboarding/                   # Bilingual first-launch language picker
│   ├── settings/                     # Settings, Privacy, About screens & ViewModel
│   └── theme/                        # Material 3 light/dark colors & bilingual typography
└── util/                             # Cached locale-aware DateTimeFormatting
```

---

## 🔐 Permissions

MedSure strictly follows Google Play's least-privilege guidelines:

| Permission | Purpose |
|------------|---------|
| `POST_NOTIFICATIONS` | Show medicine reminder notifications and quick actions. |
| `SCHEDULE_EXACT_ALARM` | Deliver timely reminders (gracefully falls back if not granted). |
| `RECEIVE_BOOT_COMPLETED` | Reschedule local alarms after device reboot. |
| `VIBRATE` | Optional vibration on reminders. |
| `WAKE_LOCK` | Keep CPU awake during alarm ringing. |
| `FOREGROUND_SERVICE` | Run alarm ringing service with audio/vibration. |
| `USE_FULL_SCREEN_INTENT` | Show full-screen alarm screen when locked. |

**No** `INTERNET`, storage, location, camera, or contacts permissions are declared.

---

## ⚙️ Building & Running Locally

### Prerequisites
- Android Studio Ladybug / Meerkat or newer
- JDK 17+ (compile options target Java 11)
- Android SDK 36 (`minSdk = 26`, `targetSdk = 36`)

### Build Commands

```bash
# Clone the repository
git clone https://github.com/abhiram-tekulapalli/Medsure.git
cd Medsure

# Assemble debug APK
./gradlew assembleDebug

# Run unit tests
./gradlew testDebugUnitTest

# Build signed release Android App Bundle (AAB) for Google Play
./gradlew bundleRelease
```

**Output**: `app/build/outputs/bundle/release/app-release.aab` (signed, ready for Play Console)

---

## 📋 Privacy Policy

MedSure's full Privacy Policy is available in **[PRIVACY_POLICY.md](./PRIVACY_POLICY.md)** and hosted for Google Play at:  
**https://abhiram-tekulapalli.github.io/Medsure/PRIVACY_POLICY**

---

## ⚕️ Medical Disclaimer

MedSure is a medicine reminder and tracking application. It does not provide medical advice, prescribe medicines, or recommend dosage changes. Users are responsible for entering and following their own healthcare instructions.

---

## 🤝 Contributing

Contributions are welcome! Please read our contributing guidelines before submitting PRs.

1. Fork the repository
2. Create a feature branch (`git checkout -b feature/amazing-feature`)
3. Commit your changes (`git commit -m 'Add amazing feature'`)
4. Push to the branch (`git push origin feature/amazing-feature`)
5. Open a Pull Request

---

## 📄 Credits & License

| | |
|---|---|
| **Author** | [Abhiram Tekulapalli](https://github.com/abhiram-tekulapalli) |
| **Supported & Published by** | [Kinetrexa](https://kinetrexa.com) — *Thanks to Kinetrexa for supporting and publishing MedSure.* |
| **License** | Released under the [MIT License](./LICENSE) |
| **Fonts** | [Plus Jakarta Sans](https://fonts.google.com/specimen/Plus+Jakarta+Sans) (SIL OFL), [Noto Sans Devanagari](https://fonts.google.com/noto/specimen/Noto+Sans+Devanagari) (SIL OFL) |
| **Icons** | [Material Design Icons](https://github.com/google/material-design-icons) (Apache 2.0) |

---

<p align="center">
  <img src="assets/MedSure%20Medical%20Reminder%20Icon.png" alt="MedSure Icon" width="120" />
</p>

<p align="center">
  <strong>Made with ❤️ by Abhiram Tekulapalli</strong><br>
  <sub>Where Curiosity Meets Code</sub>
</p>

<p align="center">
  <a href="https://github.com/abhiram-tekulapalli"><img src="https://img.shields.io/badge/GitHub-abhiram--tekulapalli-181717?style=flat-square&logo=github" alt="GitHub"></a>
  <a href="https://kinetrexa.com"><img src="https://img.shields.io/badge/Kinetrexa-Publisher-0F5C58?style=flat-square" alt="Kinetrexa"></a>
  <a href="mailto:abhiramtekulapalli@gmail.com"><img src="https://img.shields.io/badge/Email-abhiramtekulapalli%40gmail.com-EA4335?style=flat-square&logo=gmail" alt="Email"></a>
</p>