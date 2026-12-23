package com.krishna.ai.core

object SecurityPolicy {

    /**
     * Hard-blocked from automated Accessibility tapping/typing in ALL safety modes.
     * Note: Opening Play Store via safe `market://` intent (`OPEN_PLAY_STORE`) IS allowed so the user
     * can view/install apps manually, while auto-tapping Buy/Pay inside Play Store stays strictly blocked.
     */
    val HARD_BLOCKED_PACKAGES: Set<String> = setOf(
        "com.google.android.apps.nbu.paisa.user", // Google Pay
        "com.phonepe.app",                         // PhonePe
        "net.one97.paytm",                         // Paytm
        "in.org.npci.upiapp",                      // BHIM UPI
        "in.amazon.mShop.android.shopping",        // Amazon Pay checkout
        "com.dreamplug.androidapp",                // CRED
        "com.mobikwik_new",                        // MobiKwik
        "com.freecharge.android",                  // Freecharge
        "com.sbi.lotusintouch",                    // YONO SBI
        "com.sbi.upi",                             // BHIM SBI Pay
        "com.snapwork.hdfc",                       // HDFC Bank
        "com.csam.icici.bank.imobile",             // ICICI iMobile
        "com.axis.mobile",                         // Axis Mobile
        "com.msf.kbank.mobile",                    // Kotak Bank
        "com.bob.bobworld",                        // Bank of Baroda
        "com.pnb.pnbone",                          // PNB One
        "com.canarabank.mobility",                 // Canara ai1
        "com.android.vending",                     // Play Store auto-tap/billing blocked
        "com.onepassword.android",                 // 1Password
        "com.x8bit.bitwarden",                     // Bitwarden
        "com.lastpass.lpandroid",                  // LastPass
        "com.google.android.gms"                   // Auth/credential dialogs
    )

    private val BLOCKED_KEYWORDS = listOf(
        "gpay", "google pay", "phonepe", "paytm", "bhim", "upi",
        "bank transfer", "netbanking", "neft", "rtgs", "imps",
        "otp", "cvv", "atm pin", "upi pin", "password", "passcode",
        "factory reset", "format phone", "delete all"
    )

    private val IRREVERSIBLE_UI_WORDS = listOf(
        "send", "bhejo", "post", "upload", "publish", "share",
        "delete", "remove", "clear", "uninstall", "pay", "confirm",
        "submit", "call", "dial", "tweet", "story", "reel"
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

    fun isCommandBlocked(rawCommand: String): Boolean {
        val lower = rawCommand.lowercase()
        return BLOCKED_KEYWORDS.any { lower.contains(it) }
    }

    fun isIrreversibleStep(step: AgentStep): Boolean {
        if (step.isIrreversible) return true
        if (step.type == AgentActionType.SEND_SMS_INTENT || step.type == AgentActionType.OPEN_SHARE_VIDEO) {
            return true
        }
        if (step.type == AgentActionType.CLICK_TEXT) {
            val lower = step.targetText.lowercase()
            return IRREVERSIBLE_UI_WORDS.any { lower.contains(it) }
        }
        return false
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

        // Safe viewer intents for Play Store, Chrome/websites, and web search are always allowed
        if (step.type in setOf(
                AgentActionType.OPEN_PLAY_STORE,
                AgentActionType.OPEN_WEBSITE,
                AgentActionType.WEB_SEARCH,
                AgentActionType.HEALTH_CHECK,
                AgentActionType.READ_NOTIFICATIONS,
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
                } else {
                    PolicyDecision.REQUIRE_APPROVAL
                }
            }

            SafetyMode.SMART_CONFIRM -> {
                if (irreversible) PolicyDecision.REQUIRE_APPROVAL else PolicyDecision.ALLOW
            }

            SafetyMode.AUTO_EXECUTE -> {
                if (isTrusted || !irreversible) PolicyDecision.ALLOW else PolicyDecision.REQUIRE_APPROVAL
            }
        }
    }

    /**
     * Validates and normalizes user/AI website strings strictly to https/http URLs.
     * Rejects javascript:, file:, content:, or malformed inputs.
     */
    fun sanitizeWebUrl(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed.contains(' ')) return null
        val lower = trimmed.lowercase()
        if (lower.startsWith("javascript:") || lower.startsWith("file:") || lower.startsWith("content:") || lower.startsWith("data:")) {
            return null
        }
        val withScheme = when {
            lower.startsWith("https://") || lower.startsWith("http://") -> trimmed
            trimmed.contains('.') -> "https://$trimmed"
            else -> return null
        }
        return withScheme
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
