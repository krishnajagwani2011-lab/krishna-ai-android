package com.krishna.ai.core

enum class SafetyMode(val title: String, val shortDesc: String) {
    SMART_CONFIRM(
        title = "Smart Confirm",
        shortDesc = "Apps auto open/navigate; send, publish, delete ya purchase se pehle confirm."
    ),
    AUTO_EXECUTE(
        title = "Auto-Execute",
        shortDesc = "Trusted apps mein fast run (banking/UPI/Play Billing/passwords phir bhi locked)."
    ),
    SAFE_STEP_BY_STEP(
        title = "Safe Step-by-Step",
        shortDesc = "Har mutating step par screen Approve / Cancel dialog."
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

enum class AiProviderType(val label: String, val desc: String) {
    GEMINI_BYOK("Gemini Direct (BYOK)", "Aapki encrypted local API key se direct Gemini API."),
    BACKEND_GATEWAY("Secure Backend Gateway", "Cloud Run/Firebase server ke through — APK mein koi key nahi.");

    companion object {
        fun fromStored(value: String?): AiProviderType =
            entries.firstOrNull { it.name == value } ?: GEMINI_BYOK
    }
}

enum class AiMode(val label: String, val shortHint: String, val systemInstruction: String) {
    ASSISTANT(
        "Assistant",
        "Smart daily JARVIS helper",
        "Act as a calm, loyal, context-aware personal AI assistant replying clearly in Hinglish/English/Hindi matching the user's language."
    ),
    VOICE(
        "Voice",
        "Concise spoken answers",
        "Keep answers short (1-3 crisp sentences), warm, and easy to listen to via Text-to-Speech. Avoid markdown symbols."
    ),
    STUDY(
        "Study",
        "Tutor, homework & plans",
        "Act as a patient teacher explaining tough concepts simply with examples, bullet points, practice questions, and study plans."
    ),
    CODING(
        "Coding",
        "Debug, code & architecture",
        "Act as a senior software engineer providing clean, bug-free code, root-cause debugging, and concise technical explanations."
    ),
    WEB_SEARCH(
        "Web Search",
        "Live info & source links",
        "Summarize verified facts clearly, distinguish uncertain info honestly, and always include source URLs when provided."
    ),
    AUTOMATION(
        "Automation",
        "Apps, phone & reminders",
        "Convert user commands into safe, structured Android actions, app launches, notes, reminders, and drafts."
    ),
    PRODUCTIVITY(
        "Productivity",
        "Schedules, notes & summaries",
        "Organize schedules, homework lists, notes, priorities, and concise conversation/task summaries."
    );

    companion object {
        fun fromStored(value: String?): AiMode =
            entries.firstOrNull { it.name == value } ?: ASSISTANT
    }
}

enum class AgentActionType {
    OPEN_APP,
    OPEN_PLAY_STORE,
    OPEN_WEBSITE,
    WEB_SEARCH,
    OPEN_YOUTUBE_SEARCH,
    OPEN_MAPS_SEARCH,
    OPEN_CALCULATOR,
    OPEN_SETTINGS,
    OPEN_DIAL_SCREEN,
    PREPARE_EMAIL_DRAFT,
    CREATE_NOTE,
    CREATE_REMINDER,
    SAVE_MEMORY,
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
    CLEAN_BACKGROUND_APPS,
    CLOSE_ACTIVE_APP,
    PC_OPEN_APP,
    PC_OPEN_URL,
    PC_RUN_CHECK,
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

data class CleanupResult(
    val clearedAppsCount: Int,
    val freedMb: Long,
    val freeRamAfterMb: Long,
    val closedActiveApp: Boolean = false
)

enum class PolicyDecision { ALLOW, REQUIRE_APPROVAL, BLOCK }

enum class AgentStatus { IDLE, LISTENING, THINKING, SPEAKING, ACTING, WAITING_APPROVAL, BLOCKED, ERROR }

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
    val nextAction: AgentStep,
    val sources: List<WebSource> = emptyList()
)

data class WebSource(val title: String, val url: String)

data class ChatMessage(
    val id: Long = 0,
    val role: String, // "user" | "assistant" | "system"
    val content: String,
    val mode: AiMode = AiMode.ASSISTANT,
    val timestampMs: Long = System.currentTimeMillis(),
    val sourcesJson: String = ""
)

data class MemoryEntry(
    val id: Long = 0,
    val category: String, // "preference" | "fact" | "website" | "study"
    val key: String,
    val value: String,
    val updatedAtMs: Long = System.currentTimeMillis()
)

data class NoteEntry(
    val id: Long = 0,
    val title: String,
    val body: String,
    val createdAtMs: Long = System.currentTimeMillis()
)

data class ReminderEntry(
    val id: Long = 0,
    val title: String,
    val triggerAtMs: Long,
    val repeatDaily: Boolean = false,
    val status: String = "SCHEDULED", // "SCHEDULED" | "DONE" | "CANCELLED"
    val workRequestId: String = ""
)

data class VoiceAlias(
    val id: Long = 0,
    val aliasPhrase: String,
    val targetPackage: String,
    val targetLabel: String
)

data class CommandHistoryEntry(
    val id: Long = 0,
    val command: String,
    val source: String, // "voice" | "text" | "wake"
    val status: String, // "OK" | "FAILED" | "BLOCKED" | "CANCELLED"
    val resultSummary: String,
    val timestampMs: Long = System.currentTimeMillis()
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
