# KRISHNA AI ULTRA (`com.krishna.ai` • v4.0.0)

Voice-first **Android + Windows PC** personal AI assistant built in **Kotlin + Jetpack Compose (Material 3)** + **Python Companion Windows Agent** + **Node.js 22 Cloud Gateway**, upgraded to **v4.0.0** with **Gemini Live (`gemini-3.8-live`) real-time voice/camera/screen sharing**, **7 isolated Family AI Profiles**, and the **Device Intelligence Engine (Smart Phone Friend)**.

> **Honest Scope:** Built and unit/lint verified on Linux devbox + GitHub Actions CI (`ubuntu-latest` for Android, `windows-latest` for `KRISHNA-Desktop-Agent.exe`) with no physical Android phone or Windows PC attached here. Real on-device Camera2, MediaProjection, Gemini Live audio streaming, Usage Access, Accessibility UI flows, TTS Indian voice packs, and OEM battery policies vary by device/ROM.

## What's New in v4.0.0
- **KRISHNA AI LIVE (`Live` tab • [`LiveSessionManager.kt`](app/src/main/java/com/krishna/ai/live/LiveSessionManager.kt)):**
  - Real-time bidirectional voice over **Gemini Live API (`models/gemini-3.8-live`)** via zero-dependency TLS WebSocket ([`SimpleWebSocketClient.kt`](app/src/main/java/com/krishna/ai/live/SimpleWebSocketClient.kt), [`GeminiLiveProtocol.kt`](app/src/main/java/com/krishna/ai/live/GeminiLiveProtocol.kt)): **16 kHz PCM mono in / 24 kHz PCM mono out** ([`LiveAudioEngine.kt`](app/src/main/java/com/krishna/ai/live/LiveAudioEngine.kt)), AEC/NS when supported, live RMS waveform, barge-in interruption, mute, end session, and text fallback.
  - **Live Camera (`Camera2`):** Native `TextureView` preview with front/back flip and **`<= 1 FPS` JPEG frames** (`max 640px`, q62) sent over `realtimeInput.video` ([`LiveCameraController.kt`](app/src/main/java/com/krishna/ai/live/LiveCameraController.kt)).
  - **Live Screen Sharing (`MediaProjection`):** Android 14–16 compliant foreground service (`foregroundServiceType="mediaProjection"`), explicit user consent dialog, callback registered before `createVirtualDisplay`, persistent **Stop Sharing** notification, and **`<= 1 FPS` JPEG frames** ([`KrishnaScreenShareService.kt`](app/src/main/java/com/krishna/ai/live/KrishnaScreenShareService.kt)).
  - **Secure Ephemeral Token Route:** Backend [`backend/server.js`](backend/server.js) adds **`POST /v1/live-token`** calling `POST /v1beta/auth_tokens` (`uses: 1`, 30m TTL, 1m session-start TTL, locked to `models/gemini-3.8-live` audio) so permanent API keys never ship inside the APK. (Local BYOK key in AES-256 `EncryptedSharedPreferences` also supported as fallback.)
- **ULTRA FAMILY EDITION — 7 Isolated AI Profiles ([`FamilyMoodEngine.kt`](app/src/main/java/com/krishna/ai/mummy/FamilyMoodEngine.kt), [`KrishnaLocalDb.kt`](app/src/main/java/com/krishna/ai/data/KrishnaLocalDb.kt) v2):**
  - Switch between **`JARVIS`**, **`Friend`**, **`Universal`**, **`Mummy AI`**, **`Papa AI`**, **`Sister AI`**, and **`Brother AI`** right inside **Core**, **Live**, **Chat**, **Settings**, or voice commands (`"Mummy mode on"`, `"Papa ban jao"`, `"Didi mode"`, `"Bhai mode"`, `"Smart friend mode"`, `"Universal mode"`, `"Jarvis mode"`).
  - Each profile gets its own system instructions, **distinct Live prebuilt voice** (`Fenrir`, `Puck`, `Aoede`, `Kore`, `Charon`), accent color, local `hi-IN` TTS preference, and **isolated SQLite `profile_id` chat history, memories, and notes** (non-destructive v1 → v2 schema migration).
  - Respectful guardrails: no shaming, threats, emotional manipulation, human-relative impersonation, or pretending to see apps/screens without granted permissions or attached frames.
- **Smart Phone Friend & Device Intelligence Engine ([`DeviceIntelligence.kt`](app/src/main/java/com/krishna/ai/device/DeviceIntelligence.kt)):**
  - Modular `DeviceInfoManager`, `BatteryMonitor`, `StorageAnalyzer`, `AppUsageAnalyzer` (strictly gated behind Android **Usage Access** / `OPSTR_GET_USAGE_STATS` with 1-tap settings shortcut), `NetworkStatusManager`, `PhoneHealthReportBuilder`, and `DeviceIntelligenceEngine`.
  - **Phone Health Report** (`More → Phone Health` + Core shortcut + offline voice commands like *"battery check"*, *"storage analyze"*, *"kaun se apps zyada use ho rahe hain"*, *"phone slow kyu ho raha hai"*, *"phone health report banao"*, *"Wi-Fi/Bluetooth settings kholo"*). Save reports locally to profile Notes — never uploaded without consent.
  - Honest power-state disclosure: distinguishes screen locked, screen off, app closed, and completely powered off (nothing runs when powered off; permitted services resume after reboot).

## Core Features Preserved from v3.x
- **Phone ↔ Windows PC Bridge (`desktop-agent/` + [`DesktopAgentClient.kt`](app/src/main/java/com/krishna/ai/desktop/DesktopAgentClient.kt)):** Pairing JSON (`127.0.0.1` via `adb reverse tcp:8787 tcp:8787` or HTTPS tunnel), live PC badge, allowlisted apps (`android_studio`, `vscode`, `chrome`, etc.), async project checks with progress & cancel, sandboxed file preview. Windows `.exe` built via `.github/workflows/windows-agent.yml`.
- **1-Tap AI Studio Key Shortcut:** Opens `https://aistudio.google.com/apikey` so you can paste your own key locally into AES-256 `EncryptedSharedPreferences`.
- **5-Tab Futuristic UI (`Core` • `Live` • `Chat` • `Apps` • `More`):**
  - `Core`: Glowing rotating Chakra AI Core, waveform bars, mood chips, **Phone Health Report**, **Live Voice/Cam/Screen** pills, PC badge, **Clean RAM** & **Close Active** controls.
  - `Live`: Dedicated Gemini Live voice + Camera2 + MediaProjection screen-share interface with real RMS waveform, timer, frame count, and transcripts.
  - `Chat`: Profile-isolated multi-turn history, clickable web sources, 7 AI modes, Vision image picker, Summarize, Clear.
  - `Apps`: Play Store (`market://`), Chrome/websites (`https://`), YouTube/Maps search, Calculator, Settings, Dial (`ACTION_DIAL`), Email Draft, searchable installed/sideloaded apps with real icons, Favorites, and Custom Voice Aliases.
  - `More`: `Memory` (profile-isolated SQLite, Notes, Reminders, History, JSON export), `Phone Health`, `Setup`, `Smart Home` (Home Assistant REST), `Desktop`, `Settings` (AI provider, Family Mood, 3 Safety Modes, 4 Themes, Wake Word, Speech Speed, Auto-Clean RAM), and `About`.
- **Smart Background App Cleaner & Security Hard-Blocks:** Safe `killBackgroundProcesses` + optional Accessibility exit + hard-blocks on UPI/banking/Play Billing auto-taps, OTP fields, and secrets in memory.

## Build & Verify
```bash
# Backend & desktop agent tests
node --test backend/test/server.test.js
python3 -m unittest discover -s desktop-agent -p "test_*.py" -v

# Android unit tests, lint, APKs & AAB
gradle clean testDebugUnitTest lintDebug assembleDebug assembleRelease bundleRelease --no-daemon
```
See [DEPLOYMENT.md](DEPLOYMENT.md) for Android 16 install troubleshooting, signing secrets, and Play Store checklist.
