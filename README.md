# MedSure

**Medicine reminders, made simple.**  
An offline-first, open-source native Android medicine reminder and adherence tracking application built with Kotlin, Jetpack Compose, and Material 3 — with complete **English** and **Hindi (हिन्दी)** support.

[![Platform](https://img.shields.io/badge/Platform-Android%208.0%2B%20(API%2026%2B)-0F5C58?style=flat-square)](https://developer.android.com)
[![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?style=flat-square)](https://kotlinlang.org)
[![Privacy](https://img.shields.io/badge/Privacy-100%25%20Offline%20%7C%20No%20Internet-2E7D32?style=flat-square)](./PRIVACY_POLICY.md)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue?style=flat-square)](./LICENSE)

---

## Highlights

- **100% Offline & Private** — No `INTERNET` permission, no accounts, no cloud servers, no ads, and no analytics trackers. All health records remain on your device.
- **Full Bilingual Support (English & हिन्दी)** — Guided bilingual onboarding and instant runtime language switching across every screen, dialog, date/time format, and notification without restarting the app.
- **Flexible Medicine Scheduling** — Supports 6 schedule types:
  - Once daily
  - Multiple times per day
  - Selected days of the week
  - Interval (every X hours within a daily window)
  - One-time reminder
  - Custom schedule (selected weekdays + custom times + optional daily window)
- **Reliable Local Reminders** — Uses Android `AlarmManager` (exact alarms with graceful inexact fallback), interactive notification actions (**Taken / Snooze / Skip**), optional repeat-until-acknowledged reminders, lock-screen privacy mode, and automatic restoration after reboot, timezone, or time changes via `BroadcastReceiver` + `WorkManager`.
- **Today Dashboard & Adherence History** — Clear daily summary tiles, large accessible touch targets (48dp+ for easy readability), active/archived medicine management, and filterable dose history by status, medicine, and date range.
- **Manual JSON Backup & Restore** — Export and restore medicines, schedules, history, and preferences via Android's zero-permission Storage Access Framework (supports both **Merge** and **Replace** restore modes).
- **Accessible Material 3 UI** — Light, Dark, and System themes, custom bundled typography (`Plus Jakarta Sans` & `Noto Sans Devanagari`), adaptive phone/tablet navigation (`NavigationBar` / `NavigationRail`), and smooth edge-to-edge layouts.

---

## Tech Stack & Architecture

MedSure follows a clean **MVVM** architecture with unidirectional state flow and manual dependency injection (`AppContainer`):

- **Language & UI:** Kotlin, Jetpack Compose, Material 3, Navigation Compose, Core SplashScreen
- **Local Storage:** Room (SQLite) for medicines, schedule rules, and dose occurrences; Jetpack DataStore Preferences for settings
- **Scheduling & Background Work:** `AlarmManager`, `NotificationManager`, `WorkManager` (daily rolling 14-day schedule maintenance), and system boot/time-change receivers
- **Concurrency:** Kotlin Coroutines & `StateFlow` / `Flow`
- **Testing:** JUnit 4, Coroutines Test, Robolectric + Compose UI Tests

### Project Structure

```text
app/src/main/java/com/example/
├── MainActivity.kt                  # Edge-to-edge Compose host & splash screen
├── MedSureApplication.kt            # AppContainer DI & background WorkManager init
├── data/
│   ├── backup/                      # JSON backup export/import & validation
│   ├── dao/                         # Room DAOs
│   ├── database/                    # MedSureDatabase & TypeConverters
│   ├── entities/                    # Medicine, ScheduleRule, DoseOccurrence entities
│   └── repository/                  # MedSureRepository
├── domain/
│   ├── model/                       # Enums, schedule drafts, user preferences
│   ├── recurrence/                  # RecurrenceGenerator & ScheduleValidator
│   └── scheduler/                   # ReminderSchedulerEngine (alarm & status coordinator)
├── localization/                    # Instant runtime English/Hindi resource switching
├── notifications/
│   ├── alarm/                       # AlarmManager exact/inexact scheduler
│   ├── channels/                    # Notification channels & interactive reminders
│   ├── receiver/                    # Alarm, notification action, and boot/time receivers
│   └── worker/                      # DailyScheduleMaintenanceWorker
├── preferences/                     # Jetpack DataStore repository
├── ui/
│   ├── components/                  # Reusable badges, empty states, dialogs
│   ├── dashboard/                   # Today screen & ViewModel
│   ├── history/                     # History screen & ViewModel
│   ├── medicines/                   # Medicines list, detail, add/edit form & ViewModel
│   ├── navigation/                  # Adaptive NavHost shell
│   ├── onboarding/                  # Bilingual first-launch language picker
│   ├── settings/                    # Settings, Privacy, About screens & ViewModel
│   └── theme/                       # Material 3 light/dark colors & bilingual typography
└── util/                            # Cached locale-aware DateTimeFormatting
```

---

## Permissions

MedSure strictly follows Google Play's least-privilege guidelines:

- `POST_NOTIFICATIONS` — Show medicine reminder notifications and quick actions.
- `SCHEDULE_EXACT_ALARM` — Deliver timely reminders (gracefully falls back if not granted).
- `RECEIVE_BOOT_COMPLETED` — Reschedule local alarms after device reboot.
- `VIBRATE` — Optional vibration on reminders.

No `INTERNET`, storage, location, camera, or contacts permissions are declared.

---

## Building & Running Locally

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

For full Google Play signing and release instructions (including Data Safety, Health Apps declaration, and GitHub Pages Privacy Policy hosting), see **[PLAY_STORE_PUBLISHING_GUIDE.md](./PLAY_STORE_PUBLISHING_GUIDE.md)**.

---

## Privacy Policy

MedSure's full Privacy Policy is available in **[PRIVACY_POLICY.md](./PRIVACY_POLICY.md)** and hosted for Google Play at:  
**https://abhiram-tekulapalli.github.io/Medsure/PRIVACY_POLICY**

---

## Medical Disclaimer

MedSure is a medicine reminder and tracking application. It does not provide medical advice, prescribe medicines, or recommend dosage changes. Users are responsible for entering and following their own healthcare instructions.

---

## Credits & License

- **Author:** [Abhiram Tekulapalli](https://github.com/abhiram-tekulapalli)
- **Supported & Published by:** [Kinetrexa](https://kinetrexa.com) — *Thanks to Kinetrexa for supporting and publishing MedSure.*
- **License:** Released under the [MIT License](./LICENSE).
