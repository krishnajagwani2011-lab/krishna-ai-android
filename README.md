# KRISHNA AI ULTRA (`com.krishna.ai` • v3.0.0)

Voice-first personal AI assistant for Android built in **Kotlin + Jetpack Compose (Material 3)** with a dark futuristic JARVIS-inspired HUD, **Smart Background App Cleaner**, **Mummy Mode**, modular **Gemini Direct / Cloud Backend Gateway** providers, persistent local **SQLite** memory, and optional **Smart Home (Home Assistant)** + **Companion Desktop Agent** integrations.

> **Honest Scope:** Built and unit/lint verified on Linux CI/devbox without a physical Android phone or emulator attached. On-device installation, Accessibility UI flows, TTS Indian female voice availability, and OEM battery policies vary by device/ROM.

## Key Features (v3.0.0)
- **5-Tab Futuristic UI (`Core`, `Chat`, `Apps`, `Memory`, `More`)**:
  - **Core:** Large rotating glowing Chakra AI Core reacting to `IDLE / LISTENING / THINKING / SPEAKING / ACTING / WAITING_APPROVAL / BLOCKED / ERROR`, audio waveform bars, **Stop Speaking** + **Mute**, 5 main buttons (**Talk to Krishna**, **Type a message**, **Open Apps**, **Smart Automation**, **AI Settings**), live health metrics + **Clean RAM** & **Close Active** buttons.
  - **Chat:** Multi-turn history, clickable web source chips, **7 AI Modes** (`Assistant`, `Voice`, `Study`, `Coding`, `Web Search`, `Automation`, `Productivity`) + Auto-detect, **Vision** (user-selected image/screenshot picker), **Summarize**, **Clear**.
  - **Apps:** Play Store (`market://`), Chrome/websites (`https://`), YouTube Search, Google Maps Search, Calculator, Settings, Dial Screen (`ACTION_DIAL`, never silent call), Email Draft, searchable installed/sideloaded apps with **real app icons**, **Favorites**, App Info manual Force Stop button, and **Custom Voice Aliases**.
  - **Memory:** On-device `KrishnaLocalDb` (SQLite — zero KSP/Room download fragility) with secret-guarded Memories (blocks passwords/API keys/OTPs/cards), Notes, `WorkManager` Reminders (with Doze timing note), Command History, JSON Export, and Clear All Data.
  - **More:** Permissions/Setup (`ON_RESUME` live status), **Mummy Mode**, **Smart Home** (Home Assistant REST), **Desktop Agent / Coding**, **Settings** (BYOK vs Backend Gateway, 3 Safety Modes, 4 Accent Themes, Custom Name/Wake Word, Speech Speed, Auto-Clean RAM), and **About/Security/Logs**.
- **Mummy Mode (Strict Caring Indian Mom):**
  - 3 levels: `Caring Mummy`, `Strict Mummy`, `Extra Strict Mummy`.
  - Varied, loving, humorous, **non-shaming** Hindi/Hinglish reminders for study, water, sleep, breaks, and unfinished tasks.
  - Configurable interval, sleep hour, quiet hours, pause toggle, `WorkManager` notifications (`MummyReminderWorker`), and Indian female `hi-IN` TTS preference when installed on the device.
  - **Honest disclosure:** Does NOT secretly spy on other apps.
- **Smart Background App Cleaner & Active App Exit:**
  - Safe non-root `killBackgroundProcesses` skipping system, dialer, alarms, launcher, banking/UPI, and KRISHNA AI itself.
  - Optional Accessibility Home exit + manual App Info Force Stop shortcut + optional auto-clean on heat/low RAM.
- **Security Hard-Blocks:**
  - Hard-blocks UPI/GPay/PhonePe/Paytm/banking/password-manager/Play Billing auto-taps, OTP fields, and secret storage in memory.
  - `network_security_config.xml` enforces HTTPS globally (loopback cleartext only for `adb reverse` desktop agent).
- **Cloud Backend Gateway (`backend/`):** Zero-dep Node 22 Cloud Run server keeping Gemini keys off the APK (`node --test backend/test/server.test.js`).
- **Companion Desktop Agent (`desktop-agent/`):** Optional `127.0.0.1` Python helper with required pairing token, root sandbox, and allowlisted checks (`python3 -m unittest discover -s desktop-agent -p "test_*.py"`).

## Build & Verify
```bash
# Backend & desktop agent tests
node --test backend/test/server.test.js
python3 -m unittest discover -s desktop-agent -p "test_*.py"

# Android unit tests, lint, APKs & AAB
gradle clean testDebugUnitTest lintDebug assembleDebug assembleRelease bundleRelease --no-daemon
```
See [DEPLOYMENT.md](DEPLOYMENT.md) for Android 16 install troubleshooting, signing secrets, and Play Store checklist.
