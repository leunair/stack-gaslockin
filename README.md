# Gas LockIn!: A Diagnostic Study Planner with a Session Lock

**STACK2026 Hackathon** — *Case 1: Smarter Campus and Learning*  
**Team:** `Janjipalsu_kamimaju` (Malika Nursofia Ridwan, Putri Aulia, Alfatar Genetrio Abudabi, Christian Allen Susanto)

Gas LockIn! is an Android app (Kotlin + Jetpack Compose) for university students in slide-heavy courses. Instead of blindly rereading lecture slides, it maps uploaded slides and past papers into syllabus units, tests what you know before teaching, measures your score prediction **calibration gap**, plans study days **backward from your exam date**, teaches one weak unit at a time with a worked example and adaptive task, lets you commit to an opt-in **Force Mode** focus session, and verifies retention with a **new-seed retake**.

---

## Core 10-Step User Flow

1. **Course Setup** — Enter one course title, pick the exam date (with days remaining), and upload real slides / past papers stored locally on device (`filesDir/materials/`).
2. **Unit Confirmation** — Live Gemini extraction reads uploaded files sequentially into syllabus units with slide citations and past-paper point weights; review, edit, add, delete, and confirm units.
3. **Timed Diagnostic Test** — Generates questions balanced across files and weighted toward past-paper points (`Multiple Choice`, `Fill in the Blank`, `Short Answer`), validates every question against its matched file with one automatic refinement retry, enforces a live countdown timer, requires pre-answer confidence (`1–5`), and hides results until prediction.
4. **Score Prediction** — Shows non-spoiler test stats and locks in your `0–100` predicted score before revealing your actual grade.
5. **Scorecard & Calibration Gap** — Reveals predicted vs. actual score, calibration gap (`Overconfident` / `Underconfident` / `Well-Calibrated`), accuracy by question format, per-unit mastery (`Solid` / `Shaky` / `Needs Work` / `Untested` preserved), and expandable question review.
6. **Backward Study Plan** — Runs a binding **80% Fit Check** (`Normal`, `Compressed`, `Shallow Pass`, plus explicit `Learner Override`), ranks units additively by weakness points plus past-paper weight (`weaknessPoints + 2 × pastPaperWeight`, falling back to weakness and syllabus order when no past papers exist), and schedules study blocks **backward from the exam date** (`D-N` down to `D-1`).
7. **Teaching Session** — Studies one ranked unit at a time using live Gemini over its matched file: a brief source-grounded worked example followed by one source-checked adaptive practice task, pre-answer confidence (`1–5`), grading, fresh-analogy retry on misses, and automatic Knowledge Map & Step 6 `Done` updates.
8. **Force Mode Contract** — Opt-in focus contract choosing the target unit/task, session length (`10–30 min`), and transparent exam-point cost for exiting early (derived from past-paper weight or equal syllabus share clamped to `2–20` points), saved locally and synced to Firestore.
9. **In-App Session Screen** — Distraction-free full-screen study view with `Back` and the navigation drawer disabled while active, live countdown timer, embedded guided worked example & practice check (or manual completion), and one deliberate **Exit Session** control that displays the exam-point cost and logs an exit reason.
10. **Retake Result** — Timed new-seed retake testing the same syllabus concepts at fixed exam difficulty with fresh numbers/scenarios, source-validated against uploaded files, displaying the **before-vs-after score change** overall and per unit.

---

## Architecture & Tech Stack

- **UI:** Android (Kotlin, Jetpack Compose, Material 3), single-course v1 scope (`com.jpkm.gaslockin`), left `ModalNavigationDrawer` (`SessionPickerDrawer`) for switching steps and resuming saved contracts, and locally persisted Light / Dark / System theme switcher.
- **Local Storage:** Room Database (`gas_lockin.db`, **version 7** with incremental migrations `MIGRATION_1_2` through `MIGRATION_6_7`) and private device storage (`filesDir/materials/`). `android:allowBackup="false"` and backup/data-extraction exclusion rules prevent Android Auto Backup from copying uploaded materials to Google Drive.
- **Cloud Auth & Sync:** Firebase Anonymous Authentication + Cloud Firestore (`asia-southeast2`) with strict owner-only schema-validated rules under `users/{uid}/courses/{courseId}` (`courses`, `units`, `attempts`, `calibrations`, `knowledgeMap`, `plans/days`, `sessions`).
- **AI Backend & Routing:** Live Gemini calls via **Firebase AI Logic** using the **Gemini Developer API** backend (`Firebase.ai(backend = GenerativeBackend.googleAI())`) with zero Gemini API keys embedded in the APK or Git repository. `FirebaseAiModelRouter` routes across `gemini-3.8-flash`, `gemini-3.6-flash`, `gemini-3.5-flash-lite`, and `gemini-3.1-flash-lite` with sticky failover and rate-limit cooldown handling.
- **Verification:** **43 passing domain unit tests** across 10 logic modules (`CourseDateUtils`, `UnitExtractionParser`, `DiagnosticParser`, `FirebaseAiModelRouter`, `CalibrationUtils`, `ScorecardUtils`, `StudyPlanGenerator`, `TeachingSessionParser`, `SessionContractUtils`, `RetakeUtils`) plus manual end-to-end checks on physical Android devices.

---

## Plain & Honest Disclosures

- **Session Lock Is In-App Only:** Step 9 locks navigation **only inside this app** (full-screen session, `Back` button and navigation drawer disabled while active, and a deliberate Exit dialog that displays the exam-point price and requires logging an exit reason). **Home, Recents, switching to other apps, force-stop, and uninstall remain available.** The app uses only `android.permission.INTERNET` — no device-owner provisioning, factory reset, launcher role, screen pinning, overlays, accessibility service, or usage-access permissions.
- **Course Materials & Privacy Boundaries:** Uploaded lecture slides and past papers used in development and demos are authorized or clearly labeled synthetic materials kept in private device storage (`filesDir/materials/`) with `android:allowBackup="false"`, and are never uploaded to Cloud Firestore or Google Drive. During active AI steps, prepared text or file bytes (`<= 14 MB`) are sent transiently over HTTPS to free-tier Gemini via Firebase AI Logic without personal identifiers (subject to Google's unpaid API terms). Structured study records (including prompts, answers, filenames, and exit reasons) sync to Firestore under the student's anonymous UID; clearing Android app data wipes local storage only, while a dedicated one-tap in-app course and cloud-record reset control remains a planned feature.
- **Material AI Assistance Disclosure (STACK 2026 Technology & AI Usage #4):**

| Category | Tool / Model | Role and Team Responsibility |
| --- | --- | --- |
| Runtime AI (In-App) | Live Gemini (`gemini-3.8-flash`, `3.6-flash`, `3.5-flash-lite`, `3.1-flash-lite`) via Firebase AI Logic (`Gemini Developer API`) | Syllabus unit extraction with citations and past-paper weights, source-grounded question and <=200-word worked-example generation, separate AI source-validation pass (with 1 refinement retry), and rubric-assisted grading for open-ended answers. |
| Development, UI, and Writing Assistance | Antigravity AI coding assistant, Google Stitch, and LLM drafting/editing assistance (Gemini and Claude) | Assisted with Kotlin and Jetpack Compose boilerplate, Room and Cloud Firestore scaffolding, Material 3 layout ideation, and English proposal and video-script editing. All architecture decisions, code integration, physical-device verification, empirical citations, and submission claims were reviewed and verified by the registered team members. |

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
