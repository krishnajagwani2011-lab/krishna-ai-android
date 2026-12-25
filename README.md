# KRISHNA AI ULTRA (`com.krishna.ai` • v4.4.0 — Front Face Cam, Upgraded Voice & Full FastAPI Gateway Integration)

Voice-first **Android + Windows PC** personal AI assistant built in **Kotlin + Jetpack Compose (Material 3)** + **Python Companion Windows Agent** + **FastAPI v2.0 Adapter Backend (`max-jarvis-api/`)** + **Node.js 22 Cloud Gateway**, upgraded to **v4.4.0** with **instant mirrored Front/Face Camera preview**, **upgraded Indian TTS voice picker + markdown/emoji speech cleanup**, **full Secure Backend Gateway ↔ FastAPI (`/health`, `/v1/chat`, `/ask`) integration**, and **real-phone UI/bug fixes**.

> **Honest Scope:** Built and unit/lint verified on Linux devbox + GitHub Actions CI (`ubuntu-latest` for Android, `windows-latest` for `KRISHNA-Desktop-Agent.exe`) with no physical Redmi 14C / Android 16 phone or Windows PC attached to this VM. Real on-device HyperOS Autostart, Overlay orb, Accessibility blocking, exact alarms, Camera2, MediaProjection, Gemini Live audio streaming, and Usage Access vary by device/ROM.

## What's New in v4.4.0
- **Front Face Camera Preview ([`LiveCameraController.kt`](app/src/main/java/com/krishna/ai/live/LiveCameraController.kt), [`LiveModeTab.kt`](app/src/main/java/com/krishna/ai/ui/LiveModeTab.kt)):** Defaults to the **front camera** with natural horizontal mirror preview + upright sensor-rotated JPEG frames (`<= 1 FPS`), instant `Front (Face)` / `Rear` Flip toggle, and works immediately for face preview even before setting a Gemini Live key.
- **Upgraded Voice Quality ([`VoiceEngine.kt`](app/src/main/java/com/krishna/ai/voice/VoiceEngine.kt)):** Scores installed `hi-IN` / `en-IN` voices for high-quality/neural playback, smooths default speed (`0.96x`) & natural pitch, strips markdown/backticks/URLs/emojis before speaking, and adds **Indian Voice Selector + `Test Voice Now` button** in **More → Settings**.
- **Full Secure Backend Gateway ↔ FastAPI Integration ([`BackendGatewayProvider.kt`](app/src/main/java/com/krishna/ai/ai/BackendGatewayProvider.kt), [`max-jarvis-api/main.py`](max-jarvis-api/main.py)):** Modular `ProviderAdapter` architecture (`GeminiAdapter` → `GroqAdapter` → `OpenRouterAdapter`) supporting **`GET /health`**, **`GET /`**, **`POST /ask`**, and **`POST /v1/chat`**, with Bearer auth, HTTPS validation, transient retry, readable Hinglish HTTP/network errors, `.env.example`, and live engine status badge.
- **Real-Phone Screenshot Fixes:** Fixed clipped **`CAMER` / `SCREE`** buttons → crisp `LIVE` / `CAMERA` / `SCREEN` pills; removed raw backticks around `gemini-3.8-live`; turned **Control Center** & **Memory** chip strips into single-line scrollable rows; renamed `"JARVIS Profile Memory (Isolated)"` → `"Add Personal Memory"`; fixed [`StealthCommandParser`](app/src/main/java/com/krishna/ai/automation/SchoolStealthManager.kt) false-positives on `"baat na manu to phone lock kar diya karo"`.

## Gautam's 3 Real Concerns — Solved Honestly in v4.3.0
| Concern | Engineering Fix in v4.3.0 |
|---|---|
| **1. "AI ko apna server chahiye memory ke liye warna task bhul jayega"** | Local **SQLite DB v3** (offline reminders, scheduled actions, memories, notes, chat) + **Firebase Firestore Enterprise (`krishna-ai-db`)** cloud sync under Google Sign-In with strict owner-only `firestore.rules`. `max-jarvis-api/` also accepts saved `memories[]` in `POST /ask` context. |
| **2. "API free nahi hai, kaise laoge?"** | **Zero keys hardcoded.** 3-layer approach: (a) **₹0 Offline Mode** (apps, Play Store, Chrome, YouTube, Maps, Volume, Stealth Lock, Scheduled SMS/Call/WhatsApp, Health, Notes, Reminders), (b) **Google AI Studio free tier** (`aistudio.google.com/apikey`, rate-limited), (c) **`max-jarvis-api/` 3-tier automatic backup**: Gemini (`gemini-3.6-flash`) → **Groq free tier** (`llama-3.3-70b-versatile`) → **OpenRouter free** (`meta-llama/llama-3.3-70b-instruct:free`). |
| **3. "Mobile mein full control hardly possible hai kyunki filters lage hote hain"** | True! Android intentionally sandboxes banking/OTP, silent 3rd-party sends, hidden recording, and lock-screen bypass — we **never** bypass those filters. Permitted automation runs cleanly via **More → Setup** (HyperOS Autostart, Overlay Orb, Accessibility, Notification Listener, Usage Access, Exact Alarms) + optional **Windows Desktop Agent** for PC tasks. |

## What's New in v4.3.0
- **Mandatory Google ID Login Gate ([`GoogleSignInGate.kt`](app/src/main/java/com/krishna/ai/ui/GoogleSignInGate.kt)):** Uses official `play-services-auth` with `app/google-services.json` (both `com.krishna.ai` & `com.krishna.ai.debug` SHA-1/SHA-256 registered in Firebase). Dashboard unlocks only after sign-in; greets `"Hey <firstName>! Main ready hoon. Batao kya karna hai?"` with persistent session, top-bar **Logout**, and **Sync Now** button in **More → Settings**.
- **Owner-Only Firestore Cloud Sync ([`FirebaseAuthSyncManager.kt`](app/src/main/java/com/krishna/ai/firebase/FirebaseAuthSyncManager.kt)):** Lightweight REST client (no bloated native gRPC binaries; keeps APK small & 16 KB page aligned) syncing `users/{uid}`, `memories`, and `notes` to **`krishna-ai-db`** (`resonant-filament-p3zd3`, `asia-east1`) under strict owner-only [`firestore.rules`](firestore.rules) with `SecurityPolicy` secret redaction.
- **24/7 Cloud Backend API ([`max-jarvis-api/`](max-jarvis-api/)):** FastAPI server using current `google-genai` SDK (`gemini-3.6-flash`) → Groq (`llama-3.3-70b-versatile`) → OpenRouter free-tier fallback + saved `memories[]` injection + optional Bearer token auth (`MAX_API_TOKEN`) + [`MaxBrainClient.kt`](app/src/main/java/com/krishna/ai/ai/MaxBrainClient.kt) with **Test FastAPI /ask** button. *(Source ready; not auto-deployed to Cloud Run.)*
- **Voice Volume Control ([`AudioVolumeHelper.kt`](app/src/main/java/com/krishna/ai/device/AudioVolumeHelper.kt)) & YouTube Song Search:** Say *"volume badhao"*, *"awaaz 50% kar do"*, *"mute"*, *"ring volume full"*, or *"YouTube par Kesariya song play karo"*.

## What's New in v4.2.0
- **3D Fibonacci-Sphere Particle Orb ([`KrishnaOrb3D.kt`](app/src/main/java/com/krishna/ai/ui/KrishnaOrb3D.kt)):** Replaces both old 2D orbs on **Core** and **Live** with 260 depth-sorted rotating 3D golden-ratio sphere particles + radial glow + plasma glint + **real-time microphone RMS pulse**. Adapts color & speed automatically (`IDLE` Cyan, `LISTENING` Bright Blue, `THINKING` Purple, `EXECUTING` Neon Green, `SPEAKING` Aqua, `ATTENTION` Amber, `ERROR` Coral) using Kotlin 2.0 Compose Compiler (no deprecated `1.5.14` extension).
- **Inline API Key Quick-Setup on Core:** Moved **`Get Key`** (AI Studio) and **`Paste Key`** directly inside the top Core alert card when no API key is configured — spotted directly from real phone testing!
- **End-to-End Audit & Lint Cleanup:** Fixed TalkBack `performClick()` accessibility + window-attached layout checks in [`KrishnaOverlayService.kt`](app/src/main/java/com/krishna/ai/services/KrishnaOverlayService.kt), race-safe `isAttachedToWindow` dismissal + `strings.xml` i18n resources in [`SchoolStealthManager.kt`](app/src/main/java/com/krishna/ai/automation/SchoolStealthManager.kt), `mutableLongStateOf` in `KrishnaMoreTab.kt`, Screen Share live-connection hint in [`LiveSessionManager.kt`](app/src/main/java/com/krishna/ai/live/LiveSessionManager.kt), and removed obsolete `SDK_INT >= O` checks (`minSdk = 26`).

## Highlights from v4.1.0
- **Strict Unified Single-Brain Persona (`UnifiedBrainEngine.kt` — No Manual Mode Buttons):**
  - Removed manual Mummy/Papa/Sister/Dost mode buttons from **Core**, **Live**, **Chat**, and **Settings**.
  - One unified brain (name customizable to `"MAX-JARVIS"` in Settings!) automatically blends **Dost** (default everyday Hinglish vibe + fast phone helper), **Mummy Care** (health/food/water/sleep/study/late-night; gently firmer when check-ins are snoozed via notification **Snooze**/**Done** actions), **Papa Guide** (goals/discipline/time/savings), and **Sister Vibe** (banter/organizing tips).
  - Respectful guardrails: never insults, shames, threatens, impersonates real relatives, or pretends to see screens/apps without permissions or attached visual frames.
- **Floating Overlay Orb (`KrishnaOverlayService.kt` — `SYSTEM_ALERT_WINDOW`):**
  - Draggable glowing neon orb over other apps with 1-tap **Speak**, **Explain** (safe redacted active-window UI summary via Accessibility, or opens Live Screen Share), **Live**, **Open**, and **Hide (`✕`)** quick actions.
- **Redmi 14C / Xiaomi HyperOS Setup Wizard (`HyperOsHelper.kt` + `More → Setup`):**
  - Live `ON_RESUME` 7-step checklist: Mic/Camera/Notifications, **Display Over Other Apps**, Accessibility, Notification Listener, Usage Access, **Battery Bypass ("No Restrictions")**, and **Xiaomi / HyperOS Autostart** shortcut intent (with safe fallback to App Info) + Restricted Settings & Recents Lock tips.
- **Bounded WakeLock & Expanded Phone Awareness (`DeviceIntelligence.kt`, `KrishnaGuardianService.kt`):**
  - Bounded `PARTIAL_WAKE_LOCK` (`10s` per sweep, released in `finally`) for reliable screen-off health checks without endless drain.
  - Added offline voice readers for **Next Alarm** (`AlarmManager.nextAlarmClock`), **Upcoming Calendar (next 24h)** (strictly gated by optional `READ_CALENDAR`), **Daily Screen Time total** (strictly gated by Usage Access), and **Recent Notification Summary** (OTP-redacted).
- **Dynamic School Stealth / Voice App-Hide & Lock Mode (`SchoolStealthManager.kt`):**
  - Zero hardcoded apps or times! Say e.g. *"Instagram aur Free Fire hide kar do, main 2 baje wapas aaunga"* or *"YouTube lock kar do jab tak main wapas na aaun"*, and unlock anytime with *"main wapas aa gaya, sab apps unhide kar do"* or **Unlock All Apps Now**.
  - Enforced via `AccessibilityService` (`TYPE_WINDOW_STATE_CHANGED` → `GLOBAL_ACTION_HOME` + optional `SYSTEM_ALERT_WINDOW` lock card) + `AlarmManager.setExactAndAllowWhileIdle()` (guarded by `canScheduleExactAlarms()`) + `BootReceiver` persistence. Never allows locking Settings, Phone/Emergency Dialer, Launcher, or UPI/banking apps.
- **Dynamic Scheduled Actions (`ScheduledActionsManager.kt` — SQLite DB v3):**
  - Parses recipient, message, action type (`SMS`, `CALL`, `WHATSAPP`), and spoken time dynamically (`"subah 7 baje Mayank ko SMS bhej dena ki main school aa raha hu"`, `"8 am Papa ko call laga dena"`, `"raat 10 baje Rahul ko WhatsApp pe message bhej dena ki good night"`).
  - Survives reboots via `scheduled_actions` SQLite table (`DB_VERSION = 3` non-destructive upgrade) + `BootReceiver` rescheduling + `AlarmManager.setExactAndAllowWhileIdle()` with bounded `PARTIAL_WAKE_LOCK`.
  - **Safety-First Defaults:** Both **Pre-Confirmed Auto-SMS** (`SEND_SMS`) and **Pre-Confirmed Auto-Call** (`CALL_PHONE`) are **OFF by default** (high-priority full-screen/heads-up notification with 1-tap `Send SMS` / `Call Now` / `Open WhatsApp`!). **Scheduled WhatsApp** always opens official `https://api.whatsapp.com/send?phone=...&text=...` with your draft and **never** blindly auto-taps Send behind a locked screen.

## Core Features Preserved from v3.x–v4.0
- **Gemini Live (`models/gemini-3.8-live`) Real-Time Voice / Camera2 / MediaProjection Screen Sharing** (`<= 1 FPS` JPEG frames) + backend `POST /v1/live-token` ephemeral token route.
- **Phone ↔ Windows PC Bridge (`desktop-agent/` + `KRISHNA-Desktop-Agent.exe`)**
- **1-Tap AI Studio Key Shortcut (`aistudio.google.com/apikey`)**
- **Smart Background App Cleaner**, **Smart Home (Home Assistant)**, **Play Store / Chrome / Sideloaded Apps**, **Local SQLite Memory**, and **UPI/banking/OTP hard-blocks**.

## Build & Verify
```bash
node --test backend/test/server.test.js
python3 -m unittest discover -s desktop-agent -p "test_*.py" -v
gradle testDebugUnitTest lintDebug assembleDebug assembleRelease bundleRelease --no-daemon
```
See [DEPLOYMENT.md](DEPLOYMENT.md) for Redmi 14C / HyperOS & Android 16 install tips, signing secrets, and Play Store checklist.
