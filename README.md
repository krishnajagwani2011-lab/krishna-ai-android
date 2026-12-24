# KRISHNA AI ULTRA (`com.krishna.ai` • v3.1.0)

Voice-first personal AI assistant for Android built in **Kotlin + Jetpack Compose (Material 3)** with a dark futuristic JARVIS-inspired HUD, **unified Family Moods (`JARVIS`, `Mummy`, `Papa`, `Sister`, `Brother`)**, **Smart Background App Cleaner**, modular **Gemini Direct / Cloud Backend Gateway** providers, persistent local **SQLite** memory, and optional **Smart Home (Home Assistant)** + **Companion Desktop Agent** integrations.

> **Honest Scope:** Built and unit/lint verified on Linux CI/devbox without a physical Android phone or emulator attached. On-device installation, Accessibility UI flows, TTS Indian male/female voice availability, and OEM battery policies vary by device/ROM.

## Key Features (v3.1.0)
- **Unified Family Moods (`JARVIS` • `Mummy` • `Papa` • `Sister` • `Brother`) — Right Inside Core, Chat & Voice:**
  - Switch moods directly from the **Core** orb screen, **Chat** screen, **Settings**, or voice commands (`"Mummy mode on"`, `"Papa ban jao"`, `"Didi/Sister mode"`, `"Bhai/Brother mode"`, `"Jarvis mode"`).
  - Live orb color tint, mood-specific offline replies/greetings, 3 shared intensity levels (`Caring`, `Strict`, `Extra Strict`), female/male `hi-IN` TTS voice preference when installed, configurable WorkManager check-ins, quiet hours, and strict non-shaming / non-spying rules.
- **1-Tap AI Studio Key Shortcut:** Direct `Get Key (aistudio.google.com)` button opens `https://aistudio.google.com/apikey` in Chrome so you can paste your own key locally into AES-256 `EncryptedSharedPreferences` (never hardcoded into the APK or GitHub!).
- **5-Tab Futuristic UI (`Core`, `Chat`, `Apps`, `Memory`, `More`):**
  - **Core:** Large rotating glowing Chakra AI Core reacting to state & active mood, audio waveform bars, **Mute/Stop**, 5 main buttons, live health metrics + **Clean RAM** & **Close Active** buttons.
  - **Chat:** Multi-turn history, clickable web sources, **Mood chips**, **7 AI Modes** (`Assistant`, `Voice`, `Study`, `Coding`, `Web Search`, `Automation`, `Productivity`) + Auto-detect, **Vision** image picker, **Summarize**, **Clear**.
  - **Apps:** Play Store (`market://`), Chrome/websites (`https://`), YouTube Search, Google Maps Search, Calculator, Settings, Dial Screen (`ACTION_DIAL`), Email Draft, searchable installed/sideloaded apps with **real app icons**, **Favorites**, App Info manual Force Stop button, and **Custom Voice Aliases**.
  - **Memory:** On-device `KrishnaLocalDb` (SQLite) with secret-guarded Memories, Notes, `WorkManager` Reminders, Command History, JSON Export, and Clear All Data.
  - **More:** `Setup` (`ON_RESUME` live status), `Smart Home` (Home Assistant REST), `Desktop` (paired `desktop-agent/agent.py` & Coding mode), `Settings` (AI provider, unified Family Mood & reminders, 3 Safety Modes, 4 Accent Themes, Custom Name/Wake Word, Speech Speed, Auto-Clean RAM), and `About`.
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
