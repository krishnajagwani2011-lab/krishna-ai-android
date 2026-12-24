# KRISHNA AI ULTRA v4.1 — Deployment, Redmi 14C / HyperOS, Android 16 Install & Play Store Guide

## 1. Fixing `"App not installed"` & HyperOS Background Kills
Common causes and verified fixes built into v3.0.0–v4.1.0:
1. **Unsigned APK uploaded earlier:** CI now uploads only **signed** `app-debug.apk` (with `v1+v2+v3` signatures) unless release secrets are configured.
2. **Signature conflict:** Debug uses package ID `com.krishna.ai.debug`; Release uses `com.krishna.ai`. Uninstall any older test build signed by a different key before installing a release APK over it.
3. **16 KB page alignment & modern metadata:** Built with `jniLibs.useLegacyPackaging = false`, `zipalign -p 4` verified (`zipalign -c -P 16 4`), optional `<uses-feature>` for camera/mic/telephony, and explicit `data_extraction_rules.xml` / `backup_rules.xml`.
4. **Google Drive direct-install trap:** Download the APK to **Files / Downloads** first, then tap to install (tapping inside the Drive preview app fails on many Android 13–16 ROMs).
5. **Play Protect / Samsung Auto Blocker / HyperOS Restricted Settings:**
   - Tap **More details → Install anyway** if Play Protect prompts for an unknown sideloaded app.
   - Samsung One UI: temporarily allow outside-store installs under **Security & Privacy → Auto Blocker**.
   - **Redmi 14C / Xiaomi HyperOS:** Open **More → Setup** wizard to allow **Display over other apps**, **Battery → No restrictions**, **Autostart**, and lock the app in Recents (`🔒`).
   - After installing, if Accessibility is greyed out: **App Info → ⋮ (top right) → Allow restricted settings**.

## 2. Cloud Backend Gateway (`backend/`)
Keeps Gemini API keys strictly server-side (never inside the APK or GitHub repo). Includes **`POST /v1/live-token`** for short-lived (`uses: 1`) **Gemini Live (`models/gemini-3.8-live`)** ephemeral tokens.
- Tests: `node --test backend/test/server.test.js`
- Deploy: see [backend/README.md](backend/README.md) (Cloud Run free tier has monthly quotas, not unlimited usage; billing budgets and `BACKEND_AUTH_TOKEN` are strongly recommended).

## 3. Optional Paired Desktop Agent (`desktop-agent/`)
- Runs on `127.0.0.1` only with mandatory `KRISHNA_PAIRING_TOKEN`, sandboxed `KRISHNA_APPROVED_ROOT`, and allowlisted read-only checks.
- Tests: `python3 -m unittest discover -s desktop-agent -p "test_*.py" -v`
- Setup: see [desktop-agent/README.md](desktop-agent/README.md).

## 4. Play Store Release Checklist (Manual Owner Actions Required)
Before publishing `app/build/outputs/bundle/release/app-release.aab`:
1. **Google Play Developer Account:** Requires registration fee (\$25 one-time), identity verification, and closed testing track (for new personal accounts).
2. **Release Keystore Backup:** Keep `krishna-release.jks` and passwords backed up offline (NEVER commit them to GitHub; store base64 + creds in GitHub Secrets for `.github/workflows/release.yml`).
3. **High-Risk Permission Declarations:** You must submit Play Console justification forms for `QUERY_ALL_PACKAGES`, `PACKAGE_USAGE_STATS`, `SEND_SMS`, `CALL_PHONE`, `SCHEDULE_EXACT_ALARM`, `USE_FULL_SCREEN_INTENT`, `SYSTEM_ALERT_WINDOW`, `BIND_ACCESSIBILITY_SERVICE`, `BIND_NOTIFICATION_LISTENER_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PROJECTION`, and `FOREGROUND_SERVICE_SPECIAL_USE`.
4. **Privacy Policy URL:** Host a public privacy policy disclosing microphone, optional camera/Vision uploads, optional contacts picker, notifications, and Gemini/backend data processing.
5. **Store Listing Assets:** Feature graphic (1024×500), screenshots, short/full description, and content rating questionnaire.
6. **Never auto-publish** without explicit owner review and Play Console approval.
