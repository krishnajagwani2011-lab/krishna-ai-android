# KRISHNA AI ULTRA (`com.krishna.ai` • v3.2.0)

Voice-first **Android + Windows PC** personal AI assistant built in **Kotlin + Jetpack Compose (Material 3)** + **Python Companion Windows Agent** + **Node.js 22 Cloud Gateway**, featuring **unified Family Moods (`JARVIS`, `Mummy`, `Papa`, `Sister`, `Brother`)**, **Smart Background App Cleaner**, **live Connected PC Dashboard**, async task progress & remote cancellation, persistent local **SQLite** memory, and optional **Smart Home (Home Assistant)**.

> **Honest Scope:** Built and unit/lint verified on Linux devbox + GitHub Actions CI (`ubuntu-latest` for Android, `windows-latest` for `KRISHNA-Desktop-Agent.exe`) with no physical Android phone or Windows PC attached here. Real on-device pairing, Accessibility UI flows, TTS Indian male/female voice packs, and OEM battery policies vary by device/ROM.

## Key Features (v3.2.0)
- **Phone ↔ Windows PC Bridge (`desktop-agent/` + [`DesktopAgentClient.kt`](app/src/main/java/com/krishna/ai/desktop/DesktopAgentClient.kt)):**
  - Secure pairing via **Pairing JSON** (`url`, `token`, `deviceName`) printed by `agent.py` / `KRISHNA-Desktop-Agent.exe` (bound strictly to `127.0.0.1` over `adb reverse tcp:8787 tcp:8787` or authenticated HTTPS tunnel).
  - **Voice commands:** *"Mere PC par Android Studio kholo"*, *"PC par VS Code open karo"*, *"PC par Chrome kholo"*, *"PC par git status check karo"*, *"PC status"*.
  - **Connected PC Dashboard (`More → Desktop`):** Live **PC badge** on **Core**, quick allowlisted PC apps (`android_studio`, `vscode`, `chrome`, `explorer`, `terminal`, `notepad`, `calculator`), async project checks (`git_status`, `git_diff_stat`, `gradle_test_debug`, `gradle_assemble_debug`, `npm_test`, `python_unittest`) with live progress & **Cancel**, **Disconnect**, and read-only sandboxed project file preview (blocks `.jks`/`.env`/keys).
  - Standalone Windows executable built automatically via `.github/workflows/windows-agent.yml` (`windows-latest` PyInstaller) and locally via `desktop-agent/build_windows.bat`.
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
