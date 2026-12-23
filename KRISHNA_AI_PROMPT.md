# KRISHNA AI — Master Build Prompt

Build a complete, production-ready Android AI Assistant app named **KRISHNA AI** (`com.krishna.ai`) in **Kotlin + Jetpack Compose (Material 3)**:

1. **Identity & Branding:**
   - Name: **KRISHNA AI** with custom dark obsidian + cyan/gold/emerald Chakra **K** adaptive and multi-density PNG launcher icons.
2. **24/7 Background Service (Android 8–16 safe):**
   - Foreground Guardian Service (`FOREGROUND_SERVICE_TYPE_SPECIAL_USE`, explicit API 34+ `startForeground` type) monitoring battery %, temperature °C, charging, RAM, storage, and network with proactive Hinglish voice & notification alerts.
   - Automatic recovery via `BootReceiver` (`BOOT_COMPLETED`, `MY_PACKAGE_REPLACED`, `QUICKBOOT_POWERON`), `onTaskRemoved()` AlarmManager restart, and 15-min `WorkManager` watchdog (`GuardianWatchdogWorker`).
3. **Google AI / Gemini Integration:**
   - Uses Gemini Interactions REST API (`POST /v1beta/interactions`, `x-goog-api-key` header) with selectable `gemini-3.6-flash`, `gemini-3.8-flash`, and `gemini-3.5-flash-lite` models.
   - Stores API key locally in AES-256 `EncryptedSharedPreferences`, with a live **Test Connection** button and clear HTTP error feedback.
4. **All Apps, Sideloaded Apps, Play Store & Chrome:**
   - Full `QUERY_ALL_PACKAGES` + `<queries>` visibility for Play Store (`market://`), Chrome (`com.android.chrome`), `http`/`https`, and all installed & sideloaded launcher apps.
   - Fast offline local router for opening Play Store, searching apps, opening Chrome/any `https://` website, web search, camera video recording, health check, and opening any installed app even without an API key.
5. **Voice Assistant & Hands-Free Wake:**
   - Hindi/Hinglish/English `SpeechRecognizer` + `TextToSpeech` replying warmly (*"Ji Sir, kaam ho gaya hai!"*).
   - Optional `"Hey Krishna"` / custom wake-word foreground microphone service with echo guard and backoff + zero-battery launch via Google Assistant shortcuts (`krishnaai://voice`), Quick Settings Tile, and notification `Speak` button.
6. **Animated UI & Customization:**
   - Rotating/breathing Chakra energy orb, animated listening waveform bars, `Crossfade` tab navigation, smooth loading indicators, dismissible error banners.
   - Live customizable accent themes (`Cyan Arc`, `Royal Gold`, `Emerald Live`, `Violet Nova`), custom assistant name, custom wake word, and TTS speed slider (`0.8x`–`1.4x`).
7. **Safety & Security:**
   - All 3 safety modes: `Smart Confirm`, `Auto-Execute`, and `Safe Step-by-Step` with voice-confirm overlay.
   - Hard-blocked UPI/banking/password/Play Billing auto-taps, OTP redaction, and `https`/`http` URL sanitization.
8. **GitHub Setup & Verification:**
   - `.gitignore` excluding keystores/secrets, GitHub Actions workflow running unit tests, `lintVitalRelease`, and uploading APK artifacts automatically.
