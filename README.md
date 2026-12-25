# KRISHNA AI ULTRA (`com.krishna.ai` • v4.2.0 — Redmi 14C / HyperOS + 3D Particle Orb)

Voice-first **Android + Windows PC** personal AI assistant built in **Kotlin + Jetpack Compose (Material 3)** + **Python Companion Windows Agent** + **Node.js 22 Cloud Gateway**, upgraded to **v4.2.0** with a **3D Fibonacci-sphere particle orb (`KrishnaOrb3D`)**, **inline `Get Key` / `Paste Key` buttons on Core**, full end-to-end bug/lint audit fixes, **Unified Single-Brain Auto-Blending Persona**, **Floating Overlay Orb**, **Redmi 14C / Xiaomi HyperOS Setup Wizard**, **Dynamic School Stealth Voice App Lock**, **Dynamic Scheduled Actions (SMS, Call & WhatsApp)**, **Gemini Live (`gemini-3.8-live`)**, and the **Device Intelligence Engine**.

> **Honest Scope:** Built and unit/lint verified on Linux devbox + GitHub Actions CI (`ubuntu-latest` for Android, `windows-latest` for `KRISHNA-Desktop-Agent.exe`) with no physical Redmi 14C / Android 16 phone or Windows PC attached to this VM. (The user confirmed `v4.1.0` launched cleanly on their own phone via screenshot.) Real on-device HyperOS Autostart, Overlay orb, Accessibility blocking, exact alarms, Camera2, MediaProjection, Gemini Live audio streaming, and Usage Access vary by device/ROM.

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
