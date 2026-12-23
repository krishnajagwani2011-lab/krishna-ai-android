package com.krishna.ai.data

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.krishna.ai.core.AccentTheme
import com.krishna.ai.core.SafetyMode
import com.krishna.ai.core.SecurityPolicy

class SecureSettingsStore(context: Context) {

    var usingEncryptedStorage: Boolean = true
        private set

    private val prefs: SharedPreferences = createPrefs(context.applicationContext)

    private fun createPrefs(appContext: Context): SharedPreferences {
        return try {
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
    }

    var geminiApiKey: String
        get() = prefs.getString(KEY_GEMINI_API_KEY, "") ?: ""
        set(value) = prefs.edit().putString(KEY_GEMINI_API_KEY, value.trim()).apply()

    var geminiModel: String
        get() = prefs.getString(KEY_GEMINI_MODEL, DEFAULT_MODEL) ?: DEFAULT_MODEL
        set(value) = prefs.edit().putString(KEY_GEMINI_MODEL, value.trim().ifEmpty { DEFAULT_MODEL }).apply()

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
        get() = prefs.getFloat(KEY_SPEECH_RATE, 1.02f).coerceIn(0.8f, 1.4f)
        set(value) = prefs.edit().putFloat(KEY_SPEECH_RATE, value.coerceIn(0.8f, 1.4f)).apply()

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

    var wakeWordEnabled: Boolean
        get() = prefs.getBoolean(KEY_WAKE_WORD, false)
        set(value) = prefs.edit().putBoolean(KEY_WAKE_WORD, value).apply()

    var tempAlertCelsius: Float
        get() = prefs.getFloat(KEY_TEMP_THRESHOLD, 42f)
        set(value) = prefs.edit().putFloat(KEY_TEMP_THRESHOLD, value.coerceIn(36f, 55f)).apply()

    var lowBatteryPercent: Int
        get() = prefs.getInt(KEY_BATTERY_THRESHOLD, 20)
        set(value) = prefs.edit().putInt(KEY_BATTERY_THRESHOLD, value.coerceIn(5, 50)).apply()

    var trustedPackages: Set<String>
        get() = prefs.getStringSet(KEY_TRUSTED_APPS, SecurityPolicy.DEFAULT_TRUSTED_APPS)
            ?.toSet() ?: SecurityPolicy.DEFAULT_TRUSTED_APPS
        set(value) = prefs.edit()
            .putStringSet(KEY_TRUSTED_APPS, value.filterNot { SecurityPolicy.isPackageBlocked(it) }.toSet())
            .apply()

    var lastCrashSummary: String
        get() = prefs.getString(KEY_LAST_CRASH, "") ?: ""
        set(value) = prefs.edit().putString(KEY_LAST_CRASH, value.take(300)).apply()

    companion object {
        private const val TAG = "SecureSettingsStore"
        private const val PREFS_NAME = "krishna_secure_settings"
        private const val PREFS_NAME_FALLBACK = "krishna_settings_fallback"

        private const val KEY_GEMINI_API_KEY = "gemini_api_key"
        private const val KEY_GEMINI_MODEL = "gemini_model"
        private const val KEY_SAFETY_MODE = "safety_mode"
        private const val KEY_ACCENT_THEME = "accent_theme"
        private const val KEY_ASSISTANT_NAME = "assistant_name"
        private const val KEY_CUSTOM_WAKE = "custom_wake_word"
        private const val KEY_SPEECH_RATE = "speech_rate"
        private const val KEY_GUARDIAN_ENABLED = "guardian_enabled"
        private const val KEY_AUTO_START_BOOT = "auto_start_boot"
        private const val KEY_VOICE_REPLIES = "voice_replies"
        private const val KEY_PROACTIVE_ALERTS = "proactive_alerts"
        private const val KEY_WAKE_WORD = "wake_word_enabled"
        private const val KEY_TEMP_THRESHOLD = "temp_threshold_c"
        private const val KEY_BATTERY_THRESHOLD = "low_battery_pct"
        private const val KEY_TRUSTED_APPS = "trusted_packages"
        private const val KEY_LAST_CRASH = "last_crash_summary"

        const val DEFAULT_MODEL = "gemini-3.6-flash"
        val AVAILABLE_MODELS = listOf(
            "gemini-3.6-flash" to "Fast & balanced (Recommended)",
            "gemini-3.8-flash" to "Deep multi-step reasoning",
            "gemini-3.5-flash-lite" to "Ultra-fast / low token cost"
        )
    }
}
