# Beginner's Step-by-Step Guide: Publishing MedSure on Google Play

This guide is written for first-time app publishers in plain, simple steps — no complicated jargon.

Because **Kinetrexa** is publishing the app on their Google Play account for you, your job is split into **3 easy parts**:
1. Put your code on GitHub & turn on your Privacy Policy link.
2. Download the Play Store file (`.aab`) from AI Studio.
3. Send the file + details to Kinetrexa (or follow Part 4 if you are uploading it together in Google Play Console).

---

## Part 1: Put Your App on GitHub (2 Minutes)

1. In **Google AI Studio** (right here, at the top menu / settings icon), click **Push to GitHub** (or **Save to GitHub**).
2. Connect your GitHub account (`abhiram-tekulapalli`) if asked.
3. Choose or create the repository named **`Medsure`** (`abhiram-tekulapalli/Medsure`) and push the code.
4. Open `https://github.com/abhiram-tekulapalli/Medsure` in your browser to confirm your files (`README.md`, `PRIVACY_POLICY.md`, `app/`, etc.) are there.

*(Alternative if you don't see Push to GitHub: click **Download / Export as ZIP** in AI Studio, unzip it on your computer, and upload the files to your `abhiram-tekulapalli/Medsure` repo on GitHub.)*

---

## Part 2: Turn On Your Free Privacy Policy Website (1 Minute)

Google Play **requires** a working webpage link for your Privacy Policy (especially for health/medicine apps). I already wrote `PRIVACY_POLICY.md` for you — you just need to switch GitHub Pages ON:

1. Open your GitHub repo: `https://github.com/abhiram-tekulapalli/Medsure`.
2. Click the **Settings** tab at the top of the repo page.
3. In the left sidebar, click **Pages**.
4. Under **Build and deployment**:
   - **Source:** choose **Deploy from a branch**
   - **Branch:** choose **`main`** and **`/ (root)`**
   - Click **Save**.
5. Wait about 2 minutes, then open this link in a new browser tab to test it:
   ```text
   https://abhiram-tekulapalli.github.io/Medsure/PRIVACY_POLICY
   ```
   When you see your Privacy Policy page load nicely, you're done with Part 2!

---

## Part 3: Get the Play Store App File (`.aab`)

Android apps come in two file formats:
- **`.apk`** — Used to install directly on your own Android phone for testing.
- **`.aab`** (*Android App Bundle*) — The file Google Play Store asks you to upload.

### How to get it directly from AI Studio:
1. Open the **Settings / Export menu** in AI Studio.
2. Click **Generate AAB** (for Google Play) — and you can also click **Generate APK** to test on your own Android phone first.
3. Save the downloaded `.aab` file on your computer.

> **Important Note About Signing Keys:**  
> When Kinetrexa publishes the app on Google Play for the first time, ask them whether they want:
> - **Option A:** Your **GitHub repo link** (`https://github.com/abhiram-tekulapalli/Medsure`) so Kinetrexa can build and sign the `.aab` using their own official company signing key (most companies prefer this!), **OR**
> - **Option B:** The `.aab` file you exported from AI Studio.

---

## Part 4: What to Send to Kinetrexa (Copy-Paste Ready)

Send Kinetrexa these details along with your GitHub link / `.aab` file:

- **App Name:** `MedSure`
- **Package ID:** `com.abhiramtekulapalli.medsure`
- **Version:** `1.0.0` (versionCode `1`)
- **GitHub Repository:** `https://github.com/abhiram-tekulapalli/Medsure`
- **Privacy Policy Link:** `https://abhiram-tekulapalli.github.io/Medsure/PRIVACY_POLICY`
- **Short Description:** `Offline medicine reminder & dose tracker in English and Hindi.`
- **Full Description:**
  > MedSure is a simple, 100% offline medicine reminder and adherence tracking app available in both English and Hindi (हिन्दी). Add your medicines with flexible schedules (once daily, multiple times a day, specific weekdays, hourly intervals, one-time, or custom), get timely reminder notifications with Taken, Snooze, and Skip actions, view your dose history, and export or restore local JSON backups anytime. No account, no internet connection, no ads, and no tracking — your data stays privately on your device.
  >
  > Medical Disclaimer: MedSure is a reminder and tracking tool only. It does not provide medical advice, prescribe medicines, or recommend dosage changes. Always follow your healthcare professional's instructions.
- **Category:** Medical (or Health & Fitness)
- **Contact Email:** `abhiramtekulapalli@gmail.com`

---

## Part 5: Exact Answers for Google Play Console Questions

When Kinetrexa (or you) fills out the Google Play Console forms before clicking **Publish**, here are the exact answers to select so Google approves the app smoothly:

1. **Does your app have a Privacy Policy?**  
   → Paste: `https://abhiram-tekulapalli.github.io/Medsure/PRIVACY_POLICY`
2. **App Access (Does Google need a login/password to test your app?)**  
   → Choose: **All functionality is available without special access** (there is no login screen).
3. **Does your app contain ads?**  
   → Choose: **No**.
4. **Data Safety (Does your app collect or share user data?)**  
   → Choose: **No** — MedSure has no internet permission and never sends any data off the phone.
5. **Health Apps Declaration (Google asks about health features)**  
   → Choose: **Medication & pain management** (or medication reminder). Confirm it is **not** a medical device.
6. **Exact Alarm Permission (`SCHEDULE_EXACT_ALARM`)**  
   → Choose: **Calendar / Reminder / Medication scheduling**. Reason: *"Sends user-configured medicine dose reminders on time."*
7. **Target Age Group**  
   → Choose: **13+ or 18+** (avoid selecting "Under 13" unless required, as it adds extra child-policy checks).
8. **Store Images Needed**  
   → Take **2 to 4 screenshots** of the app on your phone/emulator (e.g., Today screen, Add Medicine screen, Medicines list, and Hindi view), plus a **512×512 app icon** and a **1024×500 banner image** (you can make the banner easily in Canva).
9. **Submit for Review**  
   → Upload the `.aab` file → click **Submit for Review**. Google usually reviews a first-time app in **1 to 7 days**, and once approved, MedSure will be live on the Play Store!
