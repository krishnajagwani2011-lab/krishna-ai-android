package com.krishna.ai.data

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.krishna.ai.core.AccentTheme
import com.krishna.ai.core.AiMode
import com.krishna.ai.core.AiProviderType
import com.krishna.ai.core.SafetyMode
import com.krishna.ai.core.SecurityPolicy
import com.krishna.ai.mummy.MummyStrictnessLevel

class SecureSettingsStore(context: Context) {

    var usingEncryptedStorage: Boolean = true
        private set

    private val prefs: SharedPreferences = createPrefs(context.applicationContext)

    private fun createPrefs(appContext: Context): SharedPreferences = try {
        val masterKey = MasterKey.Builder(appContext)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            appContext,
            PREFS_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    } catch (t: Throwable) {
        Log.w(TAG, "EncryptedSharedPreferences unavailable; using private prefs fallback", t)
        usingEncryptedStorage = false
        appContext.getSharedPreferences(PREFS_NAME_FALLBACK, Context.MODE_PRIVATE)
    }

    // ---- AI Provider & Keys ----
    var aiProviderType: AiProviderType
        get() = AiProviderType.fromStored(prefs.getString(KEY_AI_PROVIDER, AiProviderType.GEMINI_BYOK.name))
        set(value) = prefs.edit().putString(KEY_AI_PROVIDER, value.name).apply()

    var geminiApiKey: String
        get() = prefs.getString(KEY_GEMINI_API_KEY, "") ?: ""
        set(value) = prefs.edit().putString(KEY_GEMINI_API_KEY, value.trim()).apply()

    var geminiModel: String
        get() = prefs.getString(KEY_GEMINI_MODEL, DEFAULT_MODEL) ?: DEFAULT_MODEL
        set(value) = prefs.edit().putString(KEY_GEMINI_MODEL, value.trim().ifEmpty { DEFAULT_MODEL }).apply()

    var backendUrl: String
        get() = prefs.getString(KEY_BACKEND_URL, "") ?: ""
        set(value) = prefs.edit().putString(KEY_BACKEND_URL, value.trim()).apply()

    var backendToken: String
        get() = prefs.getString(KEY_BACKEND_TOKEN, "") ?: ""
        set(value) = prefs.edit().putString(KEY_BACKEND_TOKEN, value.trim()).apply()

    var personalityHint: String
        get() = prefs.getString(KEY_PERSONALITY, "Calm, sharp, loyal Indian AI assistant.") ?: ""
        set(value) = prefs.edit().putString(KEY_PERSONALITY, value.trim()).apply()

    var activeAiMode: AiMode
        get() = AiMode.fromStored(prefs.getString(KEY_AI_MODE, AiMode.ASSISTANT.name))
        set(value) = prefs.edit().putString(KEY_AI_MODE, value.name).apply()

    var autoDetectMode: Boolean
        get() = prefs.getBoolean(KEY_AUTO_MODE, true)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_MODE, value).apply()

    // ---- Safety & UI Customization ----
    var safetyMode: SafetyMode
        get() = SafetyMode.fromStored(prefs.getString(KEY_SAFETY_MODE, SafetyMode.SMART_CONFIRM.name))
        set(value) = prefs.edit().putString(KEY_SAFETY_MODE, value.name).apply()

    var accentTheme: AccentTheme
        get() = AccentTheme.fromStored(prefs.getString(KEY_ACCENT_THEME, AccentTheme.CYAN_STARK.name))
        set(value) = prefs.edit().putString(KEY_ACCENT_THEME, value.name).apply()

    var assistantName: String
        get() = prefs.getString(KEY_ASSISTANT_NAME, "KRISHNA AI") ?: "KRISHNA AI"
        set(value) = prefs.edit().putString(KEY_ASSISTANT_NAME, value.trim().ifEmpty { "KRISHNA AI" }).apply()

    var customWakeWord: String
        get() = prefs.getString(KEY_CUSTOM_WAKE, "krishna") ?: "krishna"
        set(value) = prefs.edit().putString(KEY_CUSTOM_WAKE, value.trim().lowercase().ifEmpty { "krishna" }).apply()

    var speechRate: Float
        get() = prefs.getFloat(KEY_SPEECH_RATE, 0.96f).coerceIn(0.8f, 1.4f)
        set(value) = prefs.edit().putFloat(KEY_SPEECH_RATE, value.coerceIn(0.8f, 1.4f)).apply()

    var preferredVoiceName: String
        get() = prefs.getString(KEY_TTS_VOICE, "") ?: ""
        set(value) = prefs.edit().putString(KEY_TTS_VOICE, value.trim()).apply()

    // ---- 24/7 Guardian & Cleanup ----
    var guardianEnabled: Boolean
        get() = prefs.getBoolean(KEY_GUARDIAN_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_GUARDIAN_ENABLED, value).apply()

    var autoStartOnBoot: Boolean
        get() = prefs.getBoolean(KEY_AUTO_START_BOOT, true)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_START_BOOT, value).apply()

    var voiceRepliesEnabled: Boolean
        get() = prefs.getBoolean(KEY_VOICE_REPLIES, true)
        set(value) = prefs.edit().putBoolean(KEY_VOICE_REPLIES, value).apply()

    var proactiveAlertsEnabled: Boolean
        get() = prefs.getBoolean(KEY_PROACTIVE_ALERTS, true)
        set(value) = prefs.edit().putBoolean(KEY_PROACTIVE_ALERTS, value).apply()

    var autoCleanBackgroundEnabled: Boolean
        get() = prefs.getBoolean(KEY_AUTO_CLEAN_BG, false)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_CLEAN_BG, value).apply()

    var lowRamCleanMb: Long
        get() = prefs.getLong(KEY_LOW_RAM_MB, 900L).coerceIn(300L, 4096L)
        set(value) = prefs.edit().putLong(KEY_LOW_RAM_MB, value.coerceIn(300L, 4096L)).apply()

    var wakeWordEnabled: Boolean
        get() = prefs.getBoolean(KEY_WAKE_WORD, false)
        set(value) = prefs.edit().putBoolean(KEY_WAKE_WORD, value).apply()

    var tempAlertCelsius: Float
        get() = prefs.getFloat(KEY_TEMP_THRESHOLD, 42f)
        set(value) = prefs.edit().putFloat(KEY_TEMP_THRESHOLD, value.coerceIn(36f, 55f)).apply()

    var lowBatteryPercent: Int
        get() = prefs.getInt(KEY_BATTERY_THRESHOLD, 20)
        set(value) = prefs.edit().putInt(KEY_BATTERY_THRESHOLD, value.coerceIn(5, 50)).apply()

    // ---- Unified Family Mood & Reminders ----
    var activeFamilyMood: com.krishna.ai.mummy.FamilyMood
        get() {
            val stored = prefs.getString(KEY_FAMILY_MOOD, null)
            if (stored != null) return com.krishna.ai.mummy.FamilyMood.fromStored(stored)
            return if (prefs.getBoolean(KEY_MUMMY_ENABLED, false)) {
                com.krishna.ai.mummy.FamilyMood.MUMMY
            } else {
                com.krishna.ai.mummy.FamilyMood.JARVIS
            }
        }
        set(value) = prefs.edit().putString(KEY_FAMILY_MOOD, value.name).apply()

    var mummyModeEnabled: Boolean
        get() = prefs.getBoolean(KEY_MUMMY_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_MUMMY_ENABLED, value).apply()

    var mummyStrictnessLevel: MummyStrictnessLevel
        get() = MummyStrictnessLevel.fromStored(prefs.getString(KEY_MUMMY_LEVEL, MummyStrictnessLevel.STRICT.name))
        set(value) = prefs.edit().putString(KEY_MUMMY_LEVEL, value.name).apply()

    var mummyReminderMinutes: Long
        get() = prefs.getLong(KEY_MUMMY_INTERVAL, 90L).coerceIn(30L, 360L)
        set(value) = prefs.edit().putLong(KEY_MUMMY_INTERVAL, value.coerceIn(30L, 360L)).apply()

    var mummySleepReminders: Boolean
        get() = prefs.getBoolean(KEY_MUMMY_SLEEP_ON, true)
        set(value) = prefs.edit().putBoolean(KEY_MUMMY_SLEEP_ON, value).apply()

    var mummySleepHour: Int
        get() = prefs.getInt(KEY_MUMMY_SLEEP_HOUR, 23).coerceIn(20, 23)
        set(value) = prefs.edit().putInt(KEY_MUMMY_SLEEP_HOUR, value.coerceIn(20, 23)).apply()

    var mummyQuietStartHour: Int
        get() = prefs.getInt(KEY_MUMMY_QUIET_START, 23).coerceIn(0, 23)
        set(value) = prefs.edit().putInt(KEY_MUMMY_QUIET_START, value.coerceIn(0, 23)).apply()

    var mummyQuietEndHour: Int
        get() = prefs.getInt(KEY_MUMMY_QUIET_END, 7).coerceIn(0, 23)
        set(value) = prefs.edit().putInt(KEY_MUMMY_QUIET_END, value.coerceIn(0, 23)).apply()

    var mummyWaterReminders: Boolean
        get() = prefs.getBoolean(KEY_MUMMY_WATER, true)
        set(value) = prefs.edit().putBoolean(KEY_MUMMY_WATER, value).apply()

    var mummyStudyPriority: Boolean
        get() = prefs.getBoolean(KEY_MUMMY_STUDY, true)
        set(value) = prefs.edit().putBoolean(KEY_MUMMY_STUDY, value).apply()

    var overlayEnabled: Boolean
        get() = prefs.getBoolean(KEY_OVERLAY_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_OVERLAY_ENABLED, value).apply()

    var ignoredCheckIns: Int
        get() = prefs.getInt(KEY_IGNORED_CHECKINS, 0).coerceIn(0, 10)
        set(value) = prefs.edit().putInt(KEY_IGNORED_CHECKINS, value.coerceIn(0, 10)).apply()

    // ---- School Stealth Lock & Scheduled Actions ----
    var stealthActive: Boolean
        get() = prefs.getBoolean(KEY_STEALTH_ACTIVE, false)
        set(value) = prefs.edit().putBoolean(KEY_STEALTH_ACTIVE, value).apply()

    var stealthLockedPackages: Set<String>
        get() = prefs.getStringSet(KEY_STEALTH_PACKAGES, emptySet())?.toSet() ?: emptySet()
        set(value) = prefs.edit().putStringSet(KEY_STEALTH_PACKAGES, value.toSet()).apply()

    var stealthUnlockAtMs: Long
        get() = prefs.getLong(KEY_STEALTH_UNLOCK_AT, 0L)
        set(value) = prefs.edit().putLong(KEY_STEALTH_UNLOCK_AT, value).apply()

    var allowAutoScheduledSms: Boolean
        get() = prefs.getBoolean(KEY_AUTO_SCHED_SMS, false)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_SCHED_SMS, value).apply()

    var allowAutoScheduledCall: Boolean
        get() = prefs.getBoolean(KEY_AUTO_SCHED_CALL, false)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_SCHED_CALL, value).apply()

    // ---- Firebase Auth (Google Sign-In) Encrypted Session ----
    var authUid: String
        get() = prefs.getString(KEY_AUTH_UID, "") ?: ""
        set(value) = prefs.edit().putString(KEY_AUTH_UID, value).apply()

    var authEmail: String
        get() = prefs.getString(KEY_AUTH_EMAIL, "") ?: ""
        set(value) = prefs.edit().putString(KEY_AUTH_EMAIL, value).apply()

    var authDisplayName: String
        get() = prefs.getString(KEY_AUTH_NAME, "") ?: ""
        set(value) = prefs.edit().putString(KEY_AUTH_NAME, value).apply()

    var authPhotoUrl: String
        get() = prefs.getString(KEY_AUTH_PHOTO, "") ?: ""
        set(value) = prefs.edit().putString(KEY_AUTH_PHOTO, value).apply()

    var authIdToken: String
        get() = prefs.getString(KEY_AUTH_ID_TOKEN, "") ?: ""
        set(value) = prefs.edit().putString(KEY_AUTH_ID_TOKEN, value).apply()

    var authRefreshToken: String
        get() = prefs.getString(KEY_AUTH_REFRESH_TOKEN, "") ?: ""
        set(value) = prefs.edit().putString(KEY_AUTH_REFRESH_TOKEN, value).apply()

    var authExpiresAtMs: Long
        get() = prefs.getLong(KEY_AUTH_EXPIRES_AT, 0L)
        set(value) = prefs.edit().putLong(KEY_AUTH_EXPIRES_AT, value).apply()

    fun clearAuthSession() {
        prefs.edit()
            .remove(KEY_AUTH_UID)
            .remove(KEY_AUTH_EMAIL)
            .remove(KEY_AUTH_NAME)
            .remove(KEY_AUTH_PHOTO)
            .remove(KEY_AUTH_ID_TOKEN)
            .remove(KEY_AUTH_REFRESH_TOKEN)
            .remove(KEY_AUTH_EXPIRES_AT)
            .apply()
    }

    var mummyLastPrompt: String
        get() = prefs.getString(KEY_MUMMY_LAST, "") ?: ""
        set(value) = prefs.edit().putString(KEY_MUMMY_LAST, value.take(250)).apply()

    // ---- Smart Home & Desktop Agent (Optional) ----
    var homeAssistantUrl: String
        get() = prefs.getString(KEY_HA_URL, "") ?: ""
        set(value) = prefs.edit().putString(KEY_HA_URL, value.trim()).apply()

    var homeAssistantToken: String
        get() = prefs.getString(KEY_HA_TOKEN, "") ?: ""
        set(value) = prefs.edit().putString(KEY_HA_TOKEN, value.trim()).apply()

    var desktopAgentUrl: String
        get() = prefs.getString(KEY_DESKTOP_URL, "") ?: ""
        set(value) = prefs.edit().putString(KEY_DESKTOP_URL, value.trim()).apply()

    var desktopAgentToken: String
        get() = prefs.getString(KEY_DESKTOP_TOKEN, "") ?: ""
        set(value) = prefs.edit().putString(KEY_DESKTOP_TOKEN, value.trim()).apply()

    // ---- Apps & Diagnostics ----
    var trustedPackages: Set<String>
        get() = prefs.getStringSet(KEY_TRUSTED_APPS, SecurityPolicy.DEFAULT_TRUSTED_APPS)
            ?.toSet() ?: SecurityPolicy.DEFAULT_TRUSTED_APPS
        set(value) = prefs.edit()
            .putStringSet(KEY_TRUSTED_APPS, value.filterNot { SecurityPolicy.isPackageBlocked(it) }.toSet())
            .apply()

    var favoritePackages: Set<String>
        get() = prefs.getStringSet(KEY_FAVORITE_APPS, setOf("com.whatsapp", "com.google.android.youtube", "com.android.chrome"))
            ?.toSet() ?: emptySet()
        set(value) = prefs.edit().putStringSet(KEY_FAVORITE_APPS, value.toSet()).apply()

    var lastCrashSummary: String
        get() = prefs.getString(KEY_LAST_CRASH, "") ?: ""
        set(value) = prefs.edit().putString(KEY_LAST_CRASH, value.take(300)).apply()

    companion object {
        private const val TAG = "SecureSettingsStore"
        private const val PREFS_NAME = "krishna_secure_settings"
        private const val PREFS_NAME_FALLBACK = "krishna_settings_fallback"

        private const val KEY_AI_PROVIDER = "ai_provider_type"
        private const val KEY_GEMINI_API_KEY = "gemini_api_key"
        private const val KEY_GEMINI_MODEL = "gemini_model"
        private const val KEY_BACKEND_URL = "backend_gateway_url"
        private const val KEY_BACKEND_TOKEN = "backend_gateway_token"
        private const val KEY_PERSONALITY = "ai_personality_hint"
        private const val KEY_AI_MODE = "active_ai_mode"
        private const val KEY_AUTO_MODE = "auto_detect_mode"
        private const val KEY_SAFETY_MODE = "safety_mode"
        private const val KEY_ACCENT_THEME = "accent_theme"
        private const val KEY_ASSISTANT_NAME = "assistant_name"
        private const val KEY_CUSTOM_WAKE = "custom_wake_word"
        private const val KEY_SPEECH_RATE = "speech_rate"
        private const val KEY_TTS_VOICE = "preferred_tts_voice"
        private const val KEY_GUARDIAN_ENABLED = "guardian_enabled"
        private const val KEY_AUTO_START_BOOT = "auto_start_boot"
        private const val KEY_VOICE_REPLIES = "voice_replies"
        private const val KEY_PROACTIVE_ALERTS = "proactive_alerts"
        private const val KEY_AUTO_CLEAN_BG = "auto_clean_background"
        private const val KEY_LOW_RAM_MB = "low_ram_clean_mb"
        private const val KEY_WAKE_WORD = "wake_word_enabled"
        private const val KEY_TEMP_THRESHOLD = "temp_threshold_c"
        private const val KEY_BATTERY_THRESHOLD = "low_battery_pct"
        private const val KEY_FAMILY_MOOD = "active_family_mood"
        private const val KEY_MUMMY_ENABLED = "mummy_mode_enabled"
        private const val KEY_MUMMY_LEVEL = "mummy_strictness_level"
        private const val KEY_MUMMY_INTERVAL = "mummy_reminder_minutes"
        private const val KEY_MUMMY_SLEEP_ON = "mummy_sleep_reminders"
        private const val KEY_MUMMY_SLEEP_HOUR = "mummy_sleep_hour"
        private const val KEY_MUMMY_QUIET_START = "mummy_quiet_start"
        private const val KEY_MUMMY_QUIET_END = "mummy_quiet_end"
        private const val KEY_MUMMY_WATER = "mummy_water_reminders"
        private const val KEY_MUMMY_STUDY = "mummy_study_priority"
        private const val KEY_MUMMY_LAST = "mummy_last_prompt"
        private const val KEY_OVERLAY_ENABLED = "overlay_orb_enabled"
        private const val KEY_IGNORED_CHECKINS = "ignored_check_ins"
        private const val KEY_STEALTH_ACTIVE = "stealth_active"
        private const val KEY_STEALTH_PACKAGES = "stealth_locked_packages"
        private const val KEY_STEALTH_UNLOCK_AT = "stealth_unlock_at_ms"
        private const val KEY_AUTO_SCHED_SMS = "allow_auto_scheduled_sms"
        private const val KEY_AUTO_SCHED_CALL = "allow_auto_scheduled_call"
        private const val KEY_AUTH_UID = "auth_uid"
        private const val KEY_AUTH_EMAIL = "auth_email"
        private const val KEY_AUTH_NAME = "auth_display_name"
        private const val KEY_AUTH_PHOTO = "auth_photo_url"
        private const val KEY_AUTH_ID_TOKEN = "auth_id_token"
        private const val KEY_AUTH_REFRESH_TOKEN = "auth_refresh_token"
        private const val KEY_AUTH_EXPIRES_AT = "auth_expires_at_ms"
        private const val KEY_HA_URL = "ha_url"
        private const val KEY_HA_TOKEN = "ha_token"
        private const val KEY_DESKTOP_URL = "desktop_agent_url"
        private const val KEY_DESKTOP_TOKEN = "desktop_agent_token"
        private const val KEY_TRUSTED_APPS = "trusted_packages"
        private const val KEY_FAVORITE_APPS = "favorite_packages"
        private const val KEY_LAST_CRASH = "last_crash_summary"

        const val DEFAULT_MODEL = "gemini-3.6-flash"
        val AVAILABLE_MODELS = listOf(
            "gemini-3.6-flash" to "Fast & balanced (Recommended)",
            "gemini-3.8-flash" to "Deep multi-step reasoning",
            "gemini-3.5-flash-lite" to "Ultra-fast / low token cost"
        )
    }
}
