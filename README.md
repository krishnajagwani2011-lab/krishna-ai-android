# KRISHNA AI — Android Personal AI Assistant (v2.0.0)

A complete, working **Android AI Assistant** built with **Kotlin**, **Jetpack Compose**, **Google Gemini Interactions API**, **WorkManager 24/7 Watchdog**, **AccessibilityService**, **NotificationListenerService**, **Google Play Store & Chrome Launchers**, **Quick Settings Tile**, and **Hands-Free Voice Wake (`"Hey Krishna"`)**.

## Key Features
- **Name & Branding:** **KRISHNA AI** (`com.krishna.ai`) with custom multi-density PNG & adaptive cyan-gold-emerald Chakra **K** icons.
- **24/7 Background Assistant (Android-safe):**
  - `KrishnaGuardianService` (`FOREGROUND_SERVICE_TYPE_SPECIAL_USE`, explicit API 34+ startForeground type)
  - `onTaskRemoved()` restart guard + `BootReceiver` (`BOOT_COMPLETED`, `MY_PACKAGE_REPLACED`, `QUICKBOOT_POWERON`)
  - `GuardianWatchdogWorker` (15-min WorkManager periodic recovery respecting Android battery restrictions)
  - Proactive overheating, low battery, and low storage Hinglish voice & notification alerts
- **All Apps, Sideloaded Apps, Play Store & Chrome:**
  - `QUERY_ALL_PACKAGES` + explicit `<queries>` for `LAUNCHER`, `market://`, `http://`, `https://`, `com.android.chrome`, and `com.android.vending`
  - **Apps & Web Tab:** Direct Chrome URL launcher, Google search, Play Store app search/open, and searchable list of **all installed & sideloaded apps**
  - Fast local offline commands (*"Play Store kholo"*, *"Chrome kholo"*, *"youtube.com kholo"*, *"Phone check karo"*, *"Camera video record"*, *"open <app>"*) work even **without** an API key or internet
- **Google AI / Gemini Integration:**
  - `POST https://generativelanguage.googleapis.com/v1beta/interactions` (`x-goog-api-key` header)
  - Models: `gemini-3.6-flash`, `gemini-3.8-flash`, `gemini-3.5-flash-lite`
  - AES-256 `EncryptedSharedPreferences` key storage + live **Test** button with progress bar
- **Voice Assistant & Smart Commands:**
  - Optional hands-free `"Hey Krishna"` / `"सुनो कृष्णा"` / custom wake-word service (`FOREGROUND_SERVICE_TYPE_MICROPHONE`, echo guard, backoff)
  - One-breath commands (*"Hey Krishna Play Store par Telegram search karo"*) + sleep command (*"Hey Krishna band ho jao"*)
  - Zero-battery launch via `"Hey Google, open KRISHNA AI"` (`krishnaai://voice`), Quick Settings Tile, and notification `Speak` button
- **Beautiful Animated UI & Customization:**
  - Rotating & breathing **Chakra Energy Orb**, live **listening waveform bars**, smooth **`Crossfade`** tab transitions, inline error banners, and **4 live accent themes** (`Cyan Arc`, `Royal Gold`, `Emerald Live`, `Violet Nova`)
  - Custom Assistant Name, Custom Wake Word, and Voice Speed Slider (`0.8x`–`1.4x`)
- **Safety Policy:** All 3 modes (`Smart Confirm`, `Auto-Execute`, `Safe Step-by-Step`) + hard-locked UPI/GPay/PhonePe/Paytm/banking/Play Billing auto-tap/passwords/OTP redaction & URL sanitization (`https`/`http` only).

## Setup on Android Phone
1. Download and install the APK from **GitHub Releases** (or Actions artifact). Allow *Install unknown apps* once.
2. Open **Settings** → enter your Gemini API key → **Save Key** → **Test** (`Connected!`).
3. Open **Setup** tab → enable items 1–5 (and optional item 6 for `"Hey Krishna"` hands-free wake).
4. On Xiaomi/Redmi/Oppo/Realme/Vivo/Samsung, enable **Autostart / Never Sleeping Apps** so Android doesn't kill the 24/7 Guardian service.

## Build Locally or via GitHub Actions
GitHub Actions (`.github/workflows/android-build.yml`) runs unit tests and builds APK artifacts automatically on every push to `main`.

```bash
gradle testDebugUnitTest assembleDebug assembleRelease --no-daemon
```
*(Signing keystores `*.jks` and `keystore.properties` are excluded from git via `.gitignore`.)*
