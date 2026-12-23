package com.krishna.ai.agent

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.MediaStore
import com.krishna.ai.ai.GeminiAgentClient
import com.krishna.ai.core.AgentActionType
import com.krishna.ai.core.AgentStatus
import com.krishna.ai.core.AgentStep
import com.krishna.ai.core.KrishnaRuntimeState
import com.krishna.ai.core.LogLevel
import com.krishna.ai.core.PendingApproval
import com.krishna.ai.core.PolicyDecision
import com.krishna.ai.core.SecurityPolicy
import com.krishna.ai.data.SecureSettingsStore
import com.krishna.ai.monitor.DeviceHealthMonitor
import com.krishna.ai.services.KrishnaAccessibilityService
import com.krishna.ai.ui.ApprovalOverlayActivity
import com.krishna.ai.voice.VoiceEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.net.URLEncoder

class KrishnaAgentOrchestrator(
    private val context: Context,
    private val settings: SecureSettingsStore,
    private val healthMonitor: DeviceHealthMonitor,
    private val geminiClient: GeminiAgentClient,
    private val voiceEngine: VoiceEngine
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var activeJob: Job? = null

    fun submitCommand(rawCommand: String) {
        val command = rawCommand.trim()
        if (command.isEmpty()) return
        KrishnaRuntimeState.setError(null)
        activeJob?.cancel()
        activeJob = scope.launch { runLoop(command) }
    }

    fun emergencyStop() {
        activeJob?.cancel()
        activeJob = null
        KrishnaRuntimeState.cancelPendingApproval()
        KrishnaRuntimeState.setStatus(AgentStatus.IDLE)
        val msg = "Ji Sir, saare actions turant rok diye hain."
        KrishnaRuntimeState.addLog("STOP", "Emergency stop triggered", LogLevel.WARN)
        speakIfEnabled(msg)
    }

    fun openPlayStore(queryOrPackage: String = ""): String {
        val clean = queryOrPackage.trim()
        val intent = if (clean.isEmpty()) {
            context.packageManager.getLaunchIntentForPackage("com.android.vending")
                ?: Intent(Intent.ACTION_VIEW, Uri.parse("market://"))
        } else if (clean.contains('.') && !clean.contains(' ')) {
            Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$clean"))
        } else {
            val encoded = URLEncoder.encode(clean, "UTF-8")
            Intent(Intent.ACTION_VIEW, Uri.parse("market://search?q=$encoded"))
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(intent)
            "OPENED_PLAY_STORE:${clean.ifEmpty { "home" }}"
        }.getOrElse {
            // Browser fallback if Play Store app is unavailable
            val fallbackUrl = if (clean.isEmpty()) {
                "https://play.google.com/store"
            } else {
                "https://play.google.com/store/search?q=${URLEncoder.encode(clean, "UTF-8")}&c=apps"
            }
            openWebsite(fallbackUrl)
        }
    }

    fun openWebsite(rawUrl: String): String {
        val safeUrl = SecurityPolicy.sanitizeWebUrl(rawUrl) ?: return "INVALID_URL:$rawUrl"
        val uri = Uri.parse(safeUrl)
        val chromeIntent = Intent(Intent.ACTION_VIEW, uri).apply {
            `package` = "com.android.chrome"
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(chromeIntent)
            "OPENED_CHROME_URL:$safeUrl"
        }.getOrElse {
            val defaultBrowser = Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching {
                context.startActivity(defaultBrowser)
                "OPENED_BROWSER_URL:$safeUrl"
            }.getOrElse {
                "BROWSER_UNAVAILABLE"
            }
        }
    }

    fun searchWebInChrome(query: String): String {
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        return openWebsite("https://www.google.com/search?q=$encoded")
    }

    private suspend fun runLoop(command: String) {
        KrishnaRuntimeState.addLog("VOICE", "Command: \"$command\"")

        if (SecurityPolicy.isCommandBlocked(command)) {
            KrishnaRuntimeState.setStatus(AgentStatus.BLOCKED)
            val msg = "Maaf kijiye Sir, UPI, banking, passwords aur OTP safety ke liye locked hain."
            KrishnaRuntimeState.setError(msg)
            KrishnaRuntimeState.addLog("BLOCK", "Hard-blocked sensitive command", LogLevel.BLOCK)
            speakIfEnabled(msg)
            return
        }

        // Fast local smart commands (works instantly even offline or without API key!)
        if (tryLocalCommand(command)) return

        if (settings.geminiApiKey.isBlank()) {
            KrishnaRuntimeState.setStatus(AgentStatus.ERROR)
            val msg = "Sir, smart multi-step AI ke liye Settings tab mein Gemini API key enter kijiye. (Health, Apps, Play Store, Chrome & Websites bina key ke bhi khulenge!)"
            KrishnaRuntimeState.setError(msg)
            KrishnaRuntimeState.addLog("AI", "Missing Gemini API key", LogLevel.WARN)
            speakIfEnabled(msg)
            return
        }

        val installedSummary = buildInstalledAppsSummary()
        val history = mutableListOf<String>()

        try {
            KrishnaRuntimeState.setStatus(AgentStatus.THINKING)
            speakIfEnabled("Ji Sir, samajh gaya. Kaam shuru kar raha hoon.")

            for (stepIndex in 1..MAX_STEPS) {
                val access = KrishnaAccessibilityService.instance
                val activePkg = access?.currentPackageName().orEmpty()
                    .ifBlank { KrishnaRuntimeState.activePackage.value }
                val screenSummary = access?.captureScreenSummary()
                    ?: "(AccessibilityService off — Intents for Play Store, Chrome, Websites, Camera, SMS & Apps available)"
                val health = healthMonitor.capture().also { KrishnaRuntimeState.updateHealth(it) }

                KrishnaRuntimeState.setStatus(AgentStatus.THINKING)
                val plan = geminiClient.planNextStep(
                    apiKey = settings.geminiApiKey,
                    model = settings.geminiModel,
                    assistantName = settings.assistantName,
                    userCommand = command,
                    activePackage = activePkg,
                    screenSummary = screenSummary,
                    health = health,
                    recentNotifications = KrishnaRuntimeState.notifications.value,
                    installedAppsSummary = installedSummary,
                    history = history
                )

                val step = plan.nextAction
                KrishnaRuntimeState.addLog(
                    "GEMINI",
                    "Step $stepIndex: ${step.type.name} (${step.reason.ifBlank { plan.thought }})"
                )

                val decision = SecurityPolicy.evaluate(
                    step = step,
                    activePackage = activePkg,
                    safetyMode = settings.safetyMode,
                    trustedPackages = settings.trustedPackages,
                    targetIsPasswordField = access?.isActiveFieldPassword() == true
                )

                if (decision == PolicyDecision.BLOCK || step.type == AgentActionType.SECURITY_BLOCK) {
                    KrishnaRuntimeState.setStatus(AgentStatus.BLOCKED)
                    val msg = plan.spokenReplyHinglish.ifBlank { "Sir, security policy ne ye action block kar diya." }
                    KrishnaRuntimeState.setError(msg)
                    KrishnaRuntimeState.addLog("BLOCK", "Blocked step: ${step.type}", LogLevel.BLOCK)
                    speakIfEnabled(msg)
                    return
                }

                if (decision == PolicyDecision.REQUIRE_APPROVAL) {
                    KrishnaRuntimeState.setStatus(AgentStatus.WAITING_APPROVAL)
                    val prompt = PendingApproval(
                        title = if (settings.safetyMode.name == "SAFE_STEP_BY_STEP") {
                            "Safe Step-by-Step Approval"
                        } else {
                            "Smart Confirm — Sir, permission chahiye"
                        },
                        description = plan.spokenReplyHinglish.ifBlank { "Kya main ye action kar du?" },
                        detail = "${step.type.name} | app=${step.targetApp.ifBlank { activePkg }} | target=${step.targetText} | input=${step.textInput}",
                        mode = settings.safetyMode
                    )
                    speakIfEnabled("Sir, approval chahiye: ${step.reason.ifBlank { step.type.name }}")
                    val deferred = KrishnaRuntimeState.beginApproval(prompt)
                    runCatching { ApprovalOverlayActivity.launch(context) }
                    val approved = deferred.await()
                    if (!approved) {
                        KrishnaRuntimeState.setStatus(AgentStatus.IDLE)
                        KrishnaRuntimeState.addLog("CANCEL", "User rejected: ${step.type}", LogLevel.WARN)
                        speakIfEnabled("Thik hai Sir, maine ye step rok diya hai.")
                        return
                    }
                    KrishnaRuntimeState.addLog("ALLOW", "Approved: ${step.type}", LogLevel.OK)
                }

                if (step.type == AgentActionType.COMPLETE || plan.status == "done") {
                    KrishnaRuntimeState.setStatus(AgentStatus.IDLE)
                    val doneMsg = plan.spokenReplyHinglish.ifBlank { "Ji Sir, kaam ho gaya hai!" }
                    KrishnaRuntimeState.addLog("DONE", doneMsg, LogLevel.OK)
                    speakIfEnabled(doneMsg)
                    return
                }

                if (step.type == AgentActionType.REQUEST_USER_HELP || plan.status == "need_user") {
                    KrishnaRuntimeState.setStatus(AgentStatus.IDLE)
                    KrishnaRuntimeState.addLog("USER", plan.spokenReplyHinglish, LogLevel.WARN)
                    speakIfEnabled(plan.spokenReplyHinglish)
                    return
                }

                KrishnaRuntimeState.setStatus(AgentStatus.ACTING)
                val execResult = executeStep(step, access)
                history += "Step $stepIndex: ${step.type}(${step.targetApp}/${step.targetText}) -> $execResult"
                delay(900)
            }

            KrishnaRuntimeState.setStatus(AgentStatus.IDLE)
            val limitMsg = "Sir, safety limit ($MAX_STEPS steps) poori ho gayi hai."
            KrishnaRuntimeState.addLog("LIMIT", limitMsg, LogLevel.WARN)
            speakIfEnabled(limitMsg)
        } catch (_: CancellationException) {
            // Stopped cleanly
        } catch (e: Exception) {
            KrishnaRuntimeState.setStatus(AgentStatus.ERROR)
            val msg = e.message ?: "Kuch technical error aa gaya Sir."
            KrishnaRuntimeState.setError(msg)
            KrishnaRuntimeState.addLog("ERROR", msg, LogLevel.WARN)
            speakIfEnabled(msg)
        }
    }

    private fun tryLocalCommand(command: String): Boolean {
        val lower = command.lowercase().trim()

        // 1. Health check
        val hasHealth = listOf("health", "battery", "temperature", "temp", "ram", "storage", "sab thik", "phone check").any { lower.contains(it) }
        val hasAppWord = listOf("whatsapp", "youtube", "instagram", "play store", "chrome", "message", "video", "upload", "website", "search").any { lower.contains(it) }
        if (hasHealth && !hasAppWord) {
            val snap = healthMonitor.capture()
            KrishnaRuntimeState.updateHealth(snap)
            val msg = "Ji Sir, phone status: Battery ${snap.batteryPercent}%, Temp ${"%.1f".format(snap.temperatureCelsius)}°C, RAM ${snap.ramFreeMb} MB free, Storage ${"%.1f".format(snap.storageFreeGb)} GB free, Network ${snap.networkStatus}."
            KrishnaRuntimeState.addLog("HEALTH", snap.toPromptSummary(), LogLevel.OK)
            KrishnaRuntimeState.setStatus(AgentStatus.IDLE)
            speakIfEnabled(msg)
            return true
        }

        // 2. Play Store quick launch / search
        if (lower.contains("play store") || lower.contains("playstore")) {
            val query = lower
                .replace("play store", "")
                .replace("playstore", "")
                .replace(Regex("\\b(open|kholo|khol|karo|par|pe|mein|search|app|download|launch|dikhao)\\b"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
            val res = openPlayStore(query)
            val msg = if (query.isEmpty()) "Ji Sir, Google Play Store khol diya hai!" else "Ji Sir, Play Store par \"$query\" khol diya hai!"
            KrishnaRuntimeState.addLog("PLAY", res, LogLevel.OK)
            KrishnaRuntimeState.setStatus(AgentStatus.IDLE)
            speakIfEnabled(msg)
            return true
        }

        // 3. Direct website URL or Chrome search
        val urlMatch = Regex("(https?://\\S+|[a-zA-Z0-9-]+\\.(com|in|org|net|io|co|ai|gov|edu)(/\\S*)?)").find(command)
        if (urlMatch != null && (lower.contains("open") || lower.contains("khol") || lower.contains("website") || lower.contains("chrome") || lower == urlMatch.value.lowercase())) {
            val url = urlMatch.value
            val res = openWebsite(url)
            KrishnaRuntimeState.addLog("WEB", res, LogLevel.OK)
            KrishnaRuntimeState.setStatus(AgentStatus.IDLE)
            speakIfEnabled("Ji Sir, Chrome mein $url khol raha hoon!")
            return true
        }

        if (lower.contains("chrome") || (lower.contains("search") && !lower.contains("whatsapp") && !lower.contains("youtube"))) {
            val query = lower
                .replace("chrome", "")
                .replace("google", "")
                .replace(Regex("\\b(open|kholo|khol|karo|par|pe|mein|search|website|browser)\\b"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
            val res = if (query.isEmpty()) launchApp("com.android.chrome") else searchWebInChrome(query)
            val msg = if (query.isEmpty()) "Ji Sir, Chrome open kar diya hai!" else "Ji Sir, Chrome par \"$query\" search kar raha hoon!"
            KrishnaRuntimeState.addLog("CHROME", res, LogLevel.OK)
            KrishnaRuntimeState.setStatus(AgentStatus.IDLE)
            speakIfEnabled(msg)
            return true
        }

        // 4. Camera quick open
        if ((lower.contains("camera") || lower.contains("video record")) && !lower.contains("upload") && !lower.contains("youtube") && !lower.contains("instagram")) {
            val res = openCameraVideo()
            KrishnaRuntimeState.addLog("CAMERA", res, LogLevel.OK)
            KrishnaRuntimeState.setStatus(AgentStatus.IDLE)
            speakIfEnabled("Ji Sir, Camera video mode khol diya hai!")
            return true
        }

        // 5. Simple "open <app>" / "<app> kholo" for ANY installed or sideloaded app
        val openPattern = Regex("^(?:open|launch|start)\\s+(.+)$|^(.+?)\\s+(?:kholo|khol do|khol|chalu karo|on karo)$")
        val match = openPattern.find(lower)
        if (match != null && !lower.contains("message") && !lower.contains("upload") && !lower.contains("bhejo")) {
            val appName = (match.groupValues[1].ifBlank { match.groupValues[2] }).trim()
            if (appName.isNotEmpty() && appName.split(" ").size <= 3) {
                val res = launchApp(appName)
                if (res.startsWith("OPENED:")) {
                    KrishnaRuntimeState.addLog("APP", res, LogLevel.OK)
                    KrishnaRuntimeState.setStatus(AgentStatus.IDLE)
                    speakIfEnabled("Ji Sir, $appName khol diya hai!")
                    return true
                }
            }
        }

        return false
    }

    private fun executeStep(step: AgentStep, access: KrishnaAccessibilityService?): String = when (step.type) {
        AgentActionType.OPEN_APP -> launchApp(step.targetApp)
        AgentActionType.OPEN_PLAY_STORE -> openPlayStore(step.targetText.ifBlank { step.targetApp })
        AgentActionType.OPEN_WEBSITE -> openWebsite(step.targetText.ifBlank { step.textInput })
        AgentActionType.WEB_SEARCH -> searchWebInChrome(step.targetText.ifBlank { step.textInput })
        AgentActionType.CLICK_TEXT -> {
            if (access == null) "ERR_NO_ACCESSIBILITY"
            else if (access.clickNodeByText(step.targetText)) "CLICKED"
            else "NOT_FOUND:${step.targetText}"
        }
        AgentActionType.TYPE_TEXT -> {
            if (access == null) "ERR_NO_ACCESSIBILITY"
            else if (access.typeTextIntoField(step.textInput, step.targetText)) "TYPED"
            else "INPUT_NOT_FOUND"
        }
        AgentActionType.SCROLL -> if (access?.scroll(step.direction) == true) "SCROLLED" else "SCROLL_FAILED"
        AgentActionType.GLOBAL_BACK -> if (access?.pressBack() == true) "BACK_OK" else "BACK_FAILED"
        AgentActionType.GLOBAL_HOME -> if (access?.pressHome() == true) "HOME_OK" else "HOME_FAILED"
        AgentActionType.OPEN_CAMERA_VIDEO -> openCameraVideo()
        AgentActionType.OPEN_SHARE_VIDEO -> openLatestVideoShare(step.targetApp)
        AgentActionType.SEND_SMS_INTENT -> openSmsComposer(step.targetText, step.textInput)
        AgentActionType.HEALTH_CHECK -> healthMonitor.capture().toPromptSummary()
        AgentActionType.READ_NOTIFICATIONS -> {
            val notes = KrishnaRuntimeState.notifications.value.take(5)
            if (notes.isEmpty()) "NO_RECENT_NOTIFICATIONS"
            else notes.joinToString(" | ") { "${it.appLabel}: ${it.title} - ${it.text}" }
        }
        AgentActionType.WAIT -> "WAITED"
        else -> "NOOP"
    }

    private fun launchApp(pkgOrName: String): String {
        val pm = context.packageManager
        val resolvedPkg = resolvePackageName(pkgOrName) ?: return "APP_NOT_FOUND:$pkgOrName"
        if (SecurityPolicy.isPackageBlocked(resolvedPkg) && resolvedPkg != "com.android.vending") {
            return "BLOCKED_APP"
        }
        val intent = pm.getLaunchIntentForPackage(resolvedPkg) ?: return "NO_LAUNCH_INTENT"
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(intent)
            KrishnaRuntimeState.setActivePackage(resolvedPkg)
            "OPENED:$resolvedPkg"
        }.getOrElse { "LAUNCH_FAILED:${it.message}" }
    }

    private fun openCameraVideo(): String {
        val intent = Intent(MediaStore.ACTION_VIDEO_CAPTURE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(intent)
            "OPENED_CAMERA_VIDEO"
        }.getOrElse { "CAMERA_UNAVAILABLE" }
    }

    private fun openLatestVideoShare(targetApp: String): String {
        val videoUri = runCatching {
            val projection = arrayOf(MediaStore.Video.Media._ID)
            context.contentResolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI, projection, null, null,
                "${MediaStore.Video.Media.DATE_ADDED} DESC"
            )?.use { c ->
                if (c.moveToFirst()) Uri.withAppendedPath(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, c.getLong(0).toString())
                else null
            }
        }.getOrNull() ?: return "NO_VIDEO_FOUND_ON_DEVICE"

        val share = Intent(Intent.ACTION_SEND).apply {
            type = "video/*"
            putExtra(Intent.EXTRA_STREAM, videoUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            val resolvedPkg = resolvePackageName(targetApp)
            if (resolvedPkg != null && !SecurityPolicy.isPackageBlocked(resolvedPkg)) `package` = resolvedPkg
        }
        return runCatching {
            context.startActivity(Intent.createChooser(share, "Upload Video via KRISHNA AI").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            "OPENED_VIDEO_UPLOAD_SHARE"
        }.getOrElse { "SHARE_FAILED" }
    }

    private fun openSmsComposer(phoneNumber: String, message: String): String {
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$phoneNumber")).apply {
            putExtra("sms_body", message)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            "OPENED_SMS_COMPOSER"
        }.getOrElse { "SMS_FAILED" }
    }

    private fun resolvePackageName(input: String): String? {
        val trimmed = input.trim()
        if (trimmed.contains('.') && isInstalled(trimmed)) return trimmed
        val lower = trimmed.lowercase()
        val aliases = mapOf(
            "whatsapp" to "com.whatsapp",
            "youtube" to "com.google.android.youtube",
            "instagram" to "com.instagram.android",
            "chrome" to "com.android.chrome",
            "play store" to "com.android.vending",
            "playstore" to "com.android.vending",
            "telegram" to "org.telegram.messenger",
            "snapchat" to "com.snapchat.android",
            "facebook" to "com.facebook.katana",
            "sms" to "com.google.android.apps.messaging",
            "messages" to "com.google.android.apps.messaging",
            "maps" to "com.google.android.apps.maps",
            "camera" to "com.android.camera",
            "gmail" to "com.google.android.gm"
        )
        aliases[lower]?.let { if (isInstalled(it)) return it }

        val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = runCatching { context.packageManager.queryIntentActivities(mainIntent, 0) }.getOrDefault(emptyList())
        return apps.firstOrNull {
            it.loadLabel(context.packageManager).toString().contains(trimmed, ignoreCase = true)
        }?.activityInfo?.packageName
    }

    private fun isInstalled(pkg: String): Boolean = runCatching {
        context.packageManager.getPackageInfo(pkg, PackageManager.GET_ACTIVITIES)
        true
    }.getOrDefault(false)

    private fun buildInstalledAppsSummary(): String {
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = runCatching {
            pm.queryIntentActivities(mainIntent, 0)
                .mapNotNull { info ->
                    val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                    if (SecurityPolicy.isPackageBlocked(pkg) && pkg != "com.android.vending") return@mapNotNull null
                    "${info.loadLabel(pm)}=$pkg"
                }
                .distinct()
                .take(40)
        }.getOrDefault(emptyList())
        return if (apps.isEmpty()) "(none visible)" else apps.joinToString(", ")
    }

    private fun speakIfEnabled(text: String) {
        KrishnaRuntimeState.setReply(text)
        if (settings.voiceRepliesEnabled) {
            voiceEngine.speechRate = settings.speechRate
            voiceEngine.speak(text)
        }
    }

    companion object {
        private const val MAX_STEPS = 12
    }
}
