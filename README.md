# Gas LockIn!: A Diagnostic Study Planner with a Session Lock

**STACK2026 Hackathon** — *Case 1: Smarter Campus and Learning*  
**Team:** `Janjipalsu_kamimaju` (Malika Nursofia Ridwan, Putri Aulia, Alfatar Genetrio Abudabi, Christian Allen Susanto)

Gas LockIn! is an Android app (Kotlin + Jetpack Compose) for university students in slide-heavy courses. Instead of blindly rereading lecture slides, it maps uploaded slides and past papers into syllabus units, tests what you know before teaching, measures your score prediction **calibration gap**, plans study days **backward from your exam date**, teaches one weak unit at a time with a worked example and adaptive task, lets you commit to an opt-in **Force Mode** focus session, and verifies retention with a **new-seed retake**.

---

## Core 10-Step User Flow

1. **Course Setup** — Enter one course title, pick the exam date (with days remaining), and upload real slides / past papers stored locally on device (`filesDir/materials/`).
2. **Unit Confirmation** — Live Gemini extraction reads uploaded files sequentially into syllabus units with slide citations and past-paper point weights; review, edit, add, delete, and confirm units.
3. **Timed Diagnostic Test** — Generates questions balanced across files and weighted toward past-paper points (`Multiple Choice`, `Fill in the Blank`, `Short Answer`), validates every question against its matched file with automatic refinement retry, enforces a live countdown timer, requires pre-answer confidence (`1–5`), and hides results until prediction.
4. **Score Prediction** — Shows non-spoiler test stats and locks in your `0–100` predicted score before revealing your actual grade.
5. **Scorecard & Calibration Gap** — Reveals predicted vs. actual score, calibration gap (`Overconfident` / `Underconfident` / `Well-Calibrated`), accuracy by question format, per-unit mastery (`Solid` / `Shaky` / `Needs Work` / `Untested` preserved), and expandable question review.
6. **Backward Study Plan** — Runs a binding **80% Fit Check** (`Normal`, `Compressed`, `Shallow Pass`, plus explicit `Learner Override`), ranks units by weakness and past-paper weight with a plain `"Why"` and `"Task"`, and schedules study blocks **backward from the exam date** (`D-N` down to `D-1`).
7. **Teaching Session** — Studies one ranked unit at a time using live Gemini over its matched file: a brief source-grounded worked example followed by one source-checked adaptive practice task, pre-answer confidence (`1–5`), grading, fresh-analogy retry on misses, and automatic Knowledge Map & Step 6 `Done` updates.
8. **Force Mode Contract** — Opt-in focus contract choosing the target unit/task, session length (`10–30 min`), and transparent exam-point cost for exiting early (derived from past-paper weight or syllabus share), saved locally and synced to Firestore.
9. **In-App Session Screen** — Distraction-free full-screen study view with `Back` disabled while active, live countdown timer, embedded guided worked example & practice check (or manual completion), and one deliberate **Exit Session** control that displays the exam-point cost and logs an exit reason.
10. **Retake Result** — Timed new-seed retake testing the same syllabus concepts at fixed exam difficulty with fresh numbers/scenarios, source-validated against uploaded files, displaying the **before-vs-after score change** overall and per unit.

---

## Architecture & Tech Stack

- **UI:** Android (Kotlin, Jetpack Compose, Material 3), single-course v1 scope (`com.jpkm.gaslockin`).
- **Local Storage:** Room Database (`gas_lockin.db`, **version 7** with incremental migrations `MIGRATION_1_2` through `MIGRATION_6_7`).
- **Cloud Auth & Sync:** Firebase Anonymous Authentication + Cloud Firestore (`asia-southeast2`) with strict owner-only schema-validated rules under `users/{uid}/courses/{courseId}` (`courses`, `units`, `attempts`, `calibrations`, `knowledgeMap`, `plans/days`, `sessions`).
- **AI Backend & Routing:** Live Gemini calls via **Firebase AI Logic** (`Firebase.ai(backend = GenerativeBackend.googleAI())`) with zero Gemini API keys embedded in the app or repository. `FirebaseAiModelRouter` routes across free-tier models (`gemini-3.8-flash`, `gemini-3.6-flash`, `gemini-3.5-flash-lite`, `gemini-3.1-flash-lite`) with sticky failover and rate-limit cooldown handling.

---

## Plain & Honest Disclosures

- **Session Lock Is In-App Only:** Step 9 locks navigation **only inside this app** (full-screen session, `Back` button disabled while active, and a deliberate Exit dialog that displays the exam-point price and requires logging an exit reason). **Home, Recents, switching to other apps, force-stop, and uninstall remain available.** The app uses only `android.permission.INTERNET` — no device-owner provisioning, factory reset, launcher role, screen pinning, overlays, accessibility service, or usage-access permissions.
- **Course Materials:** All uploaded lecture slides and past papers used in development and demos are synthetic or authorized materials kept locally in app storage (`filesDir/materials/`).
- **AI Assistance Role:** Gemini (via Firebase AI Logic) assists with syllabus unit extraction, generating source-bound worked examples and test/retake items, running a separate validation pass against the matched file to reject ungrounded questions, and grading open/nuanced student answers against rubrics.

---

## Build, Test & Deploy (Windows PowerShell)

Set `JAVA_HOME` to Android Studio's bundled JDK and run unit tests + debug APK build:

```powershell
cd "c:\Users\leuniq\Documents\GasLockinDevelopment\GasLockin_app"
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
.\gradlew.bat testDebugUnitTest assembleDebug
```

Deploy Cloud Firestore security rules:

```powershell
npx -y firebase-tools@latest deploy --only firestore:rules --project gas-lockin
```

Install onto a physical Android device over USB while preserving existing Room data (`-r`):

```powershell
$adb = "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"
& $adb install -r app\build\outputs\apk\debug\app-debug.apk
```
