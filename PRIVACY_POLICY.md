---
title: Privacy Policy — MedSure
---

# Privacy Policy for MedSure

**Effective Date:** November 30, 2026  
**Application Name:** MedSure  
**Package ID:** `com.abhiramtekulapalli.medsure`  
**Author:** Abhiram Tekulapalli ([GitHub](https://github.com/abhiram-tekulapalli))  
**Supported & Published by:** Kinetrexa ([kinetrexa.com](https://kinetrexa.com))  
**Source Repository:** [github.com/abhiram-tekulapalli/Medsure](https://github.com/abhiram-tekulapalli/Medsure)

---

## 1. Overview

MedSure is an **offline-first** Android medicine reminder and adherence tracking application. Your privacy is built into the architecture of the app: **MedSure does not collect, transmit, sell, or share any personal or health data.**

All medicines, dosage instructions, reminder schedules, dose history, and app preferences stay strictly on your device.

---

## 2. Information Stored Locally on Your Device

When you use MedSure, the following data is saved **only inside the app's private local storage** (Room SQLite database and Android DataStore) on your phone:

- Medicine names, dosage notes, medicine form (e.g. tablet, capsule, syrup), and optional instructions
- Reminder schedules (times, days of the week, intervals, start/end dates)
- Dose logs (taken, skipped, snoozed, missed timestamps)
- App preferences (language, theme, time format, snooze duration, notification sound/vibration/privacy settings)

MedSure **does not request the `INTERNET` permission** and has no backend servers, no user accounts, no cloud sync, no third-party analytics SDKs, and no advertising SDKs.

---

## 3. Android Permissions Used

MedSure only requests the minimum Android permissions needed to deliver local medicine reminders:

| Permission | Purpose |
| :--- | :--- |
| `POST_NOTIFICATIONS` | Display medicine reminder notifications and quick actions (Taken / Snooze / Skip). |
| `SCHEDULE_EXACT_ALARM` | Trigger scheduled medicine reminders on time instead of being delayed by battery optimization (with graceful inexact fallback if not granted). |
| `RECEIVE_BOOT_COMPLETED` | Automatically restore your local reminder alarms after your phone restarts. |
| `VIBRATE` | Provide optional vibration feedback when a medicine reminder fires. |

MedSure **never** requests access to your contacts, camera, microphone, location, SMS, phone state, or broad media/storage permissions.

---

## 4. Manual Backup & Restore (JSON Export)

MedSure includes an optional manual backup feature (**Settings → Export Backup / Restore Backup**) using Android's zero-permission Storage Access Framework:

- When you export a backup, MedSure creates an **unencrypted JSON file** at the exact location you choose on your device.
- You have complete control over where that file is stored, copied, or deleted.
- MedSure never uploads your backup file anywhere automatically. Please store exported backup files safely and avoid sharing them publicly, as they contain your personal medicine schedules and history.

---

## 5. Lock Screen Notification Privacy

You can choose in **Settings → Notifications → Lock Screen Privacy** whether reminder notifications display medicine names and dosage details on the lock screen or show a generic private reminder message instead.

---

## 6. Data Retention & Deletion

Because all data is stored locally on your device, you can delete your data at any time without contacting anyone:

1. **In-App Deletion:** Open **Settings → Data Management → Clear All Application Data** to permanently delete all medicines, schedules, and dose history and cancel all scheduled alarms.
2. **Uninstall:** Uninstalling MedSure from your Android device removes its private local database and preferences.

---

## 7. Medical Disclaimer

MedSure is a personal reminder and adherence tracking tool only. It does **not** provide medical advice, diagnosis, treatment recommendations, or dosage guidance. Always follow the instructions of a qualified healthcare professional.

---

## 8. Children's Privacy

MedSure does not knowingly collect personal information from anyone, including children under 13, because no personal data ever leaves the user's device.

---

## 9. Changes to This Privacy Policy

If a future version of MedSure introduces any change to how data is handled, this Privacy Policy will be updated at this URL with a revised Effective Date before release.

---

## 10. Contact

If you have questions about this Privacy Policy or MedSure:

- **Author:** Abhiram Tekulapalli — [https://github.com/abhiram-tekulapalli](https://github.com/abhiram-tekulapalli)
- **GitHub Issues:** [https://github.com/abhiram-tekulapalli/Medsure/issues](https://github.com/abhiram-tekulapalli/Medsure/issues)
- **Email:** abhiramtekulapalli@gmail.com
- **Publisher Support:** Kinetrexa — [https://kinetrexa.com](https://kinetrexa.com)
