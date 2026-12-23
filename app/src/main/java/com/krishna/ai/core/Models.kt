package com.krishna.ai.core

enum class SafetyMode(val title: String, val shortDesc: String) {
    SMART_CONFIRM(
        title = "Smart Confirm",
        shortDesc = "Apps auto open/navigate; send ya upload se pehle confirm lega."
    ),
    AUTO_EXECUTE(
        title = "Auto-Execute",
        shortDesc = "Trusted apps mein turant run (banking/UPI/Play billing phir bhi locked)."
    ),
    SAFE_STEP_BY_STEP(
        title = "Safe Step-by-Step",
        shortDesc = "Har risky step par screen Approve / Cancel dialog dikhayega."
    );

    companion object {
        fun fromStored(value: String?): SafetyMode =
            entries.firstOrNull { it.name == value } ?: SMART_CONFIRM
    }
}

enum class AccentTheme(val label: String, val primaryHex: Long, val secondaryHex: Long) {
    CYAN_STARK("Cyan Arc", 0xFF22D3EEL, 0xFF10B981L),
    ROYAL_GOLD("Royal Gold", 0xFFF59E0BL, 0xFF22D3EEL),
    EMERALD_PULSE("Emerald Live", 0xFF10B981L, 0xFF38BDF8L),
    VIOLET_NOVA("Violet Nova", 0xFFA78BFA, 0xFF22D3EE);

    companion object {
        fun fromStored(value: String?): AccentTheme =
            entries.firstOrNull { it.name == value } ?: CYAN_STARK
    }
}

enum class AgentActionType {
    OPEN_APP,
    OPEN_PLAY_STORE,
    OPEN_WEBSITE,
    WEB_SEARCH,
    CLICK_TEXT,
    TYPE_TEXT,
    SCROLL,
    GLOBAL_BACK,
    GLOBAL_HOME,
    OPEN_CAMERA_VIDEO,
    OPEN_SHARE_VIDEO,
    SEND_SMS_INTENT,
    HEALTH_CHECK,
    READ_NOTIFICATIONS,
    WAIT,
    COMPLETE,
    REQUEST_USER_HELP,
    SECURITY_BLOCK;

    companion object {
        fun fromWire(value: String?): AgentActionType =
            entries.firstOrNull { it.name.equals(value?.trim(), ignoreCase = true) }
                ?: REQUEST_USER_HELP
    }
}

enum class PolicyDecision { ALLOW, REQUIRE_APPROVAL, BLOCK }

enum class AgentStatus { IDLE, LISTENING, THINKING, ACTING, WAITING_APPROVAL, BLOCKED, ERROR }

data class AgentStep(
    val type: AgentActionType,
    val targetApp: String = "",
    val targetText: String = "",
    val textInput: String = "",
    val direction: String = "down",
    val reason: String = "",
    val isIrreversible: Boolean = false
)

data class GeminiPlanResponse(
    val thought: String,
    val status: String,
    val spokenReplyHinglish: String,
    val nextAction: AgentStep
)

data class DeviceHealthSnapshot(
    val batteryPercent: Int = 100,
    val isCharging: Boolean = false,
    val temperatureCelsius: Float = 32f,
    val ramFreeMb: Long = 0,
    val ramTotalMb: Long = 0,
    val storageFreeGb: Float = 0f,
    val networkStatus: String = "Unknown",
    val isConnected: Boolean = false,
    val timestampMs: Long = System.currentTimeMillis()
) {
    fun toPromptSummary(): String =
        "Battery=$batteryPercent% (charging=$isCharging), Temp=${"%.1f".format(temperatureCelsius)}C, " +
            "RAM_Free=${ramFreeMb}MB/${ramTotalMb}MB, Storage_Free=${"%.1f".format(storageFreeGb)}GB, " +
            "Network=$networkStatus (connected=$isConnected)"
}

data class NotificationEntry(
    val packageName: String,
    val appLabel: String,
    val title: String,
    val text: String,
    val timestampMs: Long
)

data class ActionLogEntry(
    val id: Long = System.nanoTime(),
    val timestampMs: Long = System.currentTimeMillis(),
    val tag: String,
    val message: String,
    val level: LogLevel = LogLevel.INFO
)

enum class LogLevel { INFO, OK, WARN, BLOCK }

data class PendingApproval(
    val title: String,
    val description: String,
    val detail: String,
    val mode: SafetyMode
)
