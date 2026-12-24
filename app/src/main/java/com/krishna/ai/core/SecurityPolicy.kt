package com.krishna.ai.core

object SecurityPolicy {

    val HARD_BLOCKED_PACKAGES: Set<String> = setOf(
        "com.google.android.apps.nbu.paisa.user",
        "com.phonepe.app",
        "net.one97.paytm",
        "in.org.npci.upiapp",
        "in.amazon.mShop.android.shopping",
        "com.dreamplug.androidapp",
        "com.mobikwik_new",
        "com.freecharge.android",
        "com.sbi.lotusintouch",
        "com.sbi.upi",
        "com.snapwork.hdfc",
        "com.csam.icici.bank.imobile",
        "com.axis.mobile",
        "com.msf.kbank.mobile",
        "com.bob.bobworld",
        "com.pnb.pnbone",
        "com.canarabank.mobility",
        "com.android.vending",
        "com.onepassword.android",
        "com.x8bit.bitwarden",
        "com.lastpass.lpandroid",
        "com.google.android.gms"
    )

    private val KILL_PROTECTED_TOKENS = listOf(
        "dialer", "telecom", "phone", "call", "alarm", "deskclock", "clock",
        "systemui", "settings", "launcher", "inputmethod", "keyboard",
        "emergency", "cellbroadcast", "incallui"
    )

    private val BLOCKED_KEYWORDS = listOf(
        "gpay", "google pay", "phonepe", "paytm", "bhim", "upi",
        "bank transfer", "netbanking", "neft", "rtgs", "imps",
        "otp", "cvv", "atm pin", "upi pin", "password", "passcode",
        "factory reset", "format phone", "delete all"
    )

    private val SECRET_MEMORY_PATTERNS = listOf(
        Regex("(?i)(api[_ -]?key|password|passcode|token|secret|cvv|atm\\s*pin|upi\\s*pin|otp)\\s*[:=]?\\s*\\S+"),
        Regex("AIza[0-9A-Za-z\\-_]{20,}"),
        Regex("\\b(?:\\d[ -]*?){13,16}\\b") // credit/debit card numbers
    )

    private val IRREVERSIBLE_UI_WORDS = listOf(
        "send", "bhejo", "post", "upload", "publish", "share",
        "delete", "remove", "clear", "uninstall", "pay", "confirm",
        "submit", "call", "dial", "tweet", "story", "reel", "buy"
    )

    private val OTP_REGEX = Regex("(?i)(otp|code|pin|password|verification).{0,18}\\b\\d{4,8}\\b")
    private val STANDALONE_OTP_REGEX = Regex("\\b\\d{6}\\b")

    val DEFAULT_TRUSTED_APPS: Set<String> = setOf(
        "com.whatsapp",
        "com.whatsapp.w4b",
        "com.google.android.youtube",
        "com.instagram.android",
        "com.google.android.apps.messaging",
        "com.android.camera",
        "com.android.camera2",
        "com.google.android.GoogleCamera",
        "com.android.chrome"
    )

    fun isPackageBlocked(packageName: String): Boolean {
        val pkg = packageName.trim().lowercase()
        if (pkg.isEmpty()) return false
        if (HARD_BLOCKED_PACKAGES.any { pkg == it.lowercase() }) return true
        return listOf("upi", "bank", "wallet", "pay", "authenticator", "password", "keyguard")
            .any { token ->
                pkg.contains(".$token") || pkg.contains("${token}.") || pkg.endsWith(token)
            } && pkg != "com.google.android.apps.photos"
    }

    fun isProtectedFromKill(packageName: String, ownPackage: String): Boolean {
        val pkg = packageName.trim().lowercase()
        if (pkg.isEmpty() || pkg == ownPackage.lowercase()) return true
        if (isPackageBlocked(pkg)) return true
        if (pkg.startsWith("com.android.system") || pkg == "android") return true
        return KILL_PROTECTED_TOKENS.any { token -> pkg.contains(token) }
    }

    fun isCommandBlocked(rawCommand: String): Boolean {
        val lower = rawCommand.lowercase()
        return BLOCKED_KEYWORDS.any { lower.contains(it) }
    }

    fun containsSensitiveSecret(text: String): Boolean {
        if (text.isBlank()) return false
        return SECRET_MEMORY_PATTERNS.any { it.containsMatchIn(text) }
    }

    fun isIrreversibleStep(step: AgentStep): Boolean {
        if (step.isIrreversible) return true
        if (step.type in setOf(
                AgentActionType.SEND_SMS_INTENT,
                AgentActionType.OPEN_SHARE_VIDEO,
                AgentActionType.PC_RUN_CHECK
            )
        ) {
            return true
        }
        if (step.type == AgentActionType.CLICK_TEXT) {
            val lower = step.targetText.lowercase()
            return IRREVERSIBLE_UI_WORDS.any { lower.contains(it) }
        }
        return false
    }

    fun detectAiMode(rawInput: String): AiMode {
        val lower = rawInput.lowercase()
        return when {
            listOf("code", "kotlin", "python", "java", "bug", "error", "debug", "compile", "api", "html", "js").any { lower.contains(it) } -> AiMode.CODING
            listOf("study", "homework", "exam", "class 10", "maths", "science", "physics", "explain", "samjhao", "padhai", "chapter").any { lower.contains(it) } -> AiMode.STUDY
            listOf("search", "news", "latest", "weather", "price", "score", "internet", "google par").any { lower.contains(it) } -> AiMode.WEB_SEARCH
            listOf("remind", "reminder", "note", "schedule", "plan", "summarize", "summary", "todo").any { lower.contains(it) } -> AiMode.PRODUCTIVITY
            listOf("open ", "kholo", "khol", "play store", "chrome", "camera", "whatsapp", "instagram", "youtube", "calculator", "maps", "battery", "ram", "clean", "band karo", "call", "dial").any { lower.contains(it) } -> AiMode.AUTOMATION
            else -> AiMode.ASSISTANT
        }
    }

    fun evaluate(
        step: AgentStep,
        activePackage: String,
        safetyMode: SafetyMode,
        trustedPackages: Set<String>,
        targetIsPasswordField: Boolean = false
    ): PolicyDecision {
        if (targetIsPasswordField) return PolicyDecision.BLOCK
        if (step.type == AgentActionType.SECURITY_BLOCK) return PolicyDecision.BLOCK

        if (step.type in setOf(
                AgentActionType.OPEN_PLAY_STORE,
                AgentActionType.OPEN_WEBSITE,
                AgentActionType.WEB_SEARCH,
                AgentActionType.OPEN_YOUTUBE_SEARCH,
                AgentActionType.OPEN_MAPS_SEARCH,
                AgentActionType.OPEN_CALCULATOR,
                AgentActionType.OPEN_SETTINGS,
                AgentActionType.OPEN_DIAL_SCREEN,
                AgentActionType.PREPARE_EMAIL_DRAFT,
                AgentActionType.CREATE_NOTE,
                AgentActionType.CREATE_REMINDER,
                AgentActionType.SAVE_MEMORY,
                AgentActionType.HEALTH_CHECK,
                AgentActionType.READ_NOTIFICATIONS,
                AgentActionType.CLEAN_BACKGROUND_APPS,
                AgentActionType.CLOSE_ACTIVE_APP,
                AgentActionType.WAIT,
                AgentActionType.COMPLETE,
                AgentActionType.REQUEST_USER_HELP
            )
        ) {
            return PolicyDecision.ALLOW
        }

        if (isPackageBlocked(activePackage)) return PolicyDecision.BLOCK
        if (step.targetApp.isNotBlank() && isPackageBlocked(step.targetApp)) return PolicyDecision.BLOCK
        if (step.type == AgentActionType.TYPE_TEXT && isCommandBlocked(step.targetText)) {
            return PolicyDecision.BLOCK
        }

        val irreversible = isIrreversibleStep(step)
        val effectivePkg = step.targetApp.ifBlank { activePackage }
        val isTrusted = trustedPackages.contains(effectivePkg)

        return when (safetyMode) {
            SafetyMode.SAFE_STEP_BY_STEP -> {
                if (step.type == AgentActionType.GLOBAL_BACK || step.type == AgentActionType.GLOBAL_HOME) {
                    PolicyDecision.ALLOW
                } else PolicyDecision.REQUIRE_APPROVAL
            }
            SafetyMode.SMART_CONFIRM -> {
                if (irreversible) PolicyDecision.REQUIRE_APPROVAL else PolicyDecision.ALLOW
            }
            SafetyMode.AUTO_EXECUTE -> {
                if (isTrusted || !irreversible) PolicyDecision.ALLOW else PolicyDecision.REQUIRE_APPROVAL
            }
        }
    }

    fun sanitizeWebUrl(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed.contains(' ')) return null
        val lower = trimmed.lowercase()
        if (lower.startsWith("javascript:") || lower.startsWith("file:") || lower.startsWith("content:") || lower.startsWith("data:")) {
            return null
        }
        return when {
            lower.startsWith("https://") || lower.startsWith("http://") -> trimmed
            trimmed.contains('.') -> "https://$trimmed"
            else -> null
        }
    }

    fun redactOtpAndSecrets(text: String): String {
        if (text.isBlank()) return text
        var safe = OTP_REGEX.replace(text, "[REDACTED_OTP]")
        if (text.contains("otp", ignoreCase = true) ||
            text.contains("verify", ignoreCase = true) ||
            text.contains("debit", ignoreCase = true) ||
            text.contains("credit", ignoreCase = true)
        ) {
            safe = STANDALONE_OTP_REGEX.replace(safe, "******")
        }
        return safe
    }
}
