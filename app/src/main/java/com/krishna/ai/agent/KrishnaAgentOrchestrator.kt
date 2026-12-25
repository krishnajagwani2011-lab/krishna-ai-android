package com.krishna.ai.agent

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.MediaStore
import android.provider.Settings
import com.krishna.ai.ai.AiProvider
import com.krishna.ai.core.AgentActionType
import com.krishna.ai.core.AgentStatus
import com.krishna.ai.core.AgentStep
import com.krishna.ai.core.AiMode
import com.krishna.ai.core.KrishnaRuntimeState
import com.krishna.ai.core.LogLevel
import com.krishna.ai.core.PendingApproval
import com.krishna.ai.core.PolicyDecision
import com.krishna.ai.core.SecurityPolicy
import com.krishna.ai.data.KrishnaLocalDb
import com.krishna.ai.data.SecureSettingsStore
import com.krishna.ai.desktop.DesktopAgentClient
import com.krishna.ai.device.DeviceIntelligenceEngine
import com.krishna.ai.monitor.BackgroundAppCleaner
import com.krishna.ai.monitor.DeviceHealthMonitor
import com.krishna.ai.mummy.FamilyMood
import com.krishna.ai.mummy.FamilyMoodEngine
import com.krishna.ai.mummy.MummyTopic
import com.krishna.ai.services.KrishnaAccessibilityService
import com.krishna.ai.services.ReminderWorker
import com.krishna.ai.ui.ApprovalOverlayActivity
import com.krishna.ai.voice.VoiceEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

class KrishnaAgentOrchestrator(
    private val context: Context,
    private val settings: SecureSettingsStore,
    private val localDb: KrishnaLocalDb,
    private val healthMonitor: DeviceHealthMonitor,
    private val deviceIntel: DeviceIntelligenceEngine,
    private val appCleaner: BackgroundAppCleaner,
    private val desktopClient: DesktopAgentClient,
    private val providerSelector: () -> AiProvider,
    private val voiceEngine: VoiceEngine
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var activeJob: Job? = null

    private fun currentProfileId(): String = settings.activeFamilyMood.name

    fun submitCommand(
        rawCommand: String,
        source: String = "text",
        imageBase64: String? = null,
        imageMimeType: String? = null
    ) {
        val command = rawCommand.trim()
        if (command.isEmpty()) return
        KrishnaRuntimeState.setError(null)
        activeJob?.cancel()
        activeJob = scope.launch { runLoop(command, source, imageBase64, imageMimeType) }
    }

    fun emergencyStop() {
        activeJob?.cancel()
        activeJob = null
        voiceEngine.stopSpeaking()
        KrishnaRuntimeState.cancelPendingApproval()
        KrishnaRuntimeState.setStatus(AgentStatus.IDLE)
        KrishnaRuntimeState.addLog("STOP", "Stopped by user", LogLevel.WARN)
        KrishnaRuntimeState.setReply("Ji Sir, sab kuch rok diya hai.")
    }

    fun setFamilyMood(mood: FamilyMood, speakGreeting: Boolean = true) {
        settings.activeFamilyMood = mood
        KrishnaRuntimeState.setActiveFamilyMood(mood)
        voiceEngine.preferredVoiceGender = mood.voicePref
        val pid = mood.name
        KrishnaRuntimeState.setChatMessages(localDb.getChatMessages(profileId = pid))
        KrishnaRuntimeState.setMemories(localDb.getMemories(profileId = pid))
        KrishnaRuntimeState.setNotes(localDb.getNotes(profileId = pid))
        KrishnaRuntimeState.addLog("PROFILE", "Switched isolated profile to ${mood.label}", LogLevel.OK)
        if (speakGreeting) {
            speakIfEnabled(mood.greeting)
        } else {
            KrishnaRuntimeState.setReply(mood.greeting)
        }
    }

    fun openAiStudioKeyPage(): String = openWebsite("https://aistudio.google.com/apikey")

    fun cleanBackgroundAppsNow(): String {
        val res = appCleaner.cleanIdleBackgroundApps()
        val core = "${res.clearedAppsCount} background apps saaf kiye! Free RAM ab ${res.freeRamAfterMb} MB hai (+${res.freedMb} MB)."
        val msg = FamilyMoodEngine.styleOfflineReply(settings.activeFamilyMood, core)
        KrishnaRuntimeState.updateHealth(healthMonitor.capture())
        KrishnaRuntimeState.addLog("CLEAN", msg, LogLevel.OK)
        localDb.addCommandHistory("Clean background apps", "ui", "OK", msg)
        KrishnaRuntimeState.setCommandHistory(localDb.getCommandHistory())
        speakIfEnabled(msg)
        return msg
    }

    fun triggerUnifiedCheckIn() {
        val unfinished = localDb.getReminders().count { it.status == "SCHEDULED" }
        val (trait, msg) = com.krishna.ai.mummy.UnifiedBrainEngine.pickProactiveMessage(
            sleepHour = if (settings.mummySleepReminders) settings.mummySleepHour else 99,
            ignoredCheckIns = settings.ignoredCheckIns,
            unfinishedTaskCount = unfinished,
            waterEnabled = settings.mummyWaterReminders,
            studyPriority = settings.mummyStudyPriority,
            lastMessage = settings.mummyLastPrompt
        )
        settings.mummyLastPrompt = msg
        settings.ignoredCheckIns = 0
        KrishnaRuntimeState.setActiveTrait(trait)
        val pid = currentProfileId()
        localDb.addChatMessage("assistant", msg, AiMode.PRODUCTIVITY, profileId = pid)
        KrishnaRuntimeState.setChatMessages(localDb.getChatMessages(profileId = pid))
        KrishnaRuntimeState.addLog(trait.label.uppercase(), msg, LogLevel.INFO)
        voiceEngine.preferredVoiceGender = trait.voicePref
        speakIfEnabled(msg)
    }

    fun triggerFamilyCheckIn(moodOverride: FamilyMood? = null) = triggerUnifiedCheckIn()

    fun triggerMummyCheckIn() = triggerUnifiedCheckIn()

    fun openMessageDraft(draft: ParsedMessageDraft): String {
        val safeText = if (draft.messageBody.isNotBlank()) draft.messageBody else "Hi ${draft.recipient}"
        return if (draft.channel == "sms") {
            val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")).apply {
                putExtra("sms_body", safeText)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching {
                context.startActivity(intent)
                "DRAFT_SMS_READY"
            }.getOrElse { "SMS_UNAVAILABLE" }
        } else {
            val waIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                setPackage("com.whatsapp")
                putExtra(Intent.EXTRA_TEXT, safeText)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching {
                context.startActivity(waIntent)
                "DRAFT_WHATSAPP_READY"
            }.getOrElse {
                openPlayStore("WhatsApp")
                "WHATSAPP_MISSING_PLAYSTORE"
            }
        }
    }

    fun summarizeConversation() {
        val msgs = localDb.getChatMessages(30, profileId = currentProfileId())
        if (msgs.isEmpty()) {
            speakIfEnabled("Summarize karne ke liye abhi koi conversation nahi hai.")
            return
        }
        submitCommand("Summarize our conversation above clearly in 3-5 short bullet points.", "text")
    }

    fun openPlayStore(queryOrPackage: String = ""): String {
        val clean = queryOrPackage.trim()
        val intent = if (clean.isEmpty()) {
            context.packageManager.getLaunchIntentForPackage("com.android.vending")
                ?: Intent(Intent.ACTION_VIEW, Uri.parse("market://"))
        } else if (clean.contains('.') && !clean.contains(' ')) {
            Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$clean"))
        } else {
            Intent(Intent.ACTION_VIEW, Uri.parse("market://search?q=${URLEncoder.encode(clean, "UTF-8")}"))
        }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(intent)
            "OPENED_PLAY_STORE:${clean.ifEmpty { "home" }}"
        }.getOrElse {
            openWebsite(
                if (clean.isEmpty()) "https://play.google.com/store"
                else "https://play.google.com/store/search?q=${URLEncoder.encode(clean, "UTF-8")}&c=apps"
            )
        }
    }

    fun openWebsite(rawUrl: String): String {
        val safeUrl = SecurityPolicy.sanitizeWebUrl(rawUrl) ?: return "INVALID_URL:$rawUrl"
        val uri = Uri.parse(safeUrl)
        val chrome = Intent(Intent.ACTION_VIEW, uri).apply {
            `package` = "com.android.chrome"
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(chrome)
            "OPENED_CHROME:$safeUrl"
        }.getOrElse {
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                "OPENED_BROWSER:$safeUrl"
            }.getOrElse { "BROWSER_UNAVAILABLE" }
        }
    }

    fun searchWebInChrome(query: String): String =
        openWebsite("https://www.google.com/search?q=${URLEncoder.encode(query.trim(), "UTF-8")}")

    fun openYouTubeSearch(query: String): String =
        openWebsite("https://www.youtube.com/results?search_query=${URLEncoder.encode(query.trim(), "UTF-8")}")

    fun openMapsSearch(place: String): String {
        val encoded = URLEncoder.encode(place.trim(), "UTF-8")
        val mapsIntent = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=$encoded")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(mapsIntent)
            "OPENED_MAPS:$place"
        }.getOrElse {
            openWebsite("https://www.google.com/maps/search/?api=1&query=$encoded")
        }
    }

    fun openCalculator(): String {
        val intent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_APP_CALCULATOR)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            "OPENED_CALCULATOR"
        }.getOrElse {
            launchApp("com.google.android.calculator")
        }
    }

    fun openSettingsScreen(target: String = "main"): String {
        val action = when (target.lowercase()) {
            "wifi", "internet" -> Settings.ACTION_WIFI_SETTINGS
            "sound", "volume" -> Settings.ACTION_SOUND_SETTINGS
            "display", "brightness" -> Settings.ACTION_DISPLAY_SETTINGS
            "battery" -> Settings.ACTION_BATTERY_SAVER_SETTINGS
            "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
            else -> Settings.ACTION_SETTINGS
        }
        return runCatching {
            context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            "OPENED_SETTINGS:$target"
        }.getOrElse { "SETTINGS_UNAVAILABLE" }
    }

    fun openDialScreen(phone: String): String {
        val clean = phone.filter { it.isDigit() || it == '+' }
        val uri = if (clean.isNotEmpty()) Uri.parse("tel:$clean") else Uri.parse("tel:")
        return runCatching {
            context.startActivity(Intent(Intent.ACTION_DIAL, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            "OPENED_DIAL:$clean"
        }.getOrElse { "DIAL_UNAVAILABLE" }
    }

    fun prepareEmailDraft(to: String, subjectAndBody: String): String {
        val parts = subjectAndBody.split("|", limit = 2)
        val subject = parts.getOrNull(0).orEmpty()
        val body = parts.getOrNull(1).orEmpty()
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$to")).apply {
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            "OPENED_EMAIL_DRAFT"
        }.getOrElse { "EMAIL_UNAVAILABLE" }
    }

    fun createNote(title: String, body: String): String {
        val pid = currentProfileId()
        localDb.addNote(title, body, profileId = pid)
        KrishnaRuntimeState.setNotes(localDb.getNotes(profileId = pid))
        return "NOTE_SAVED:$title"
    }

    fun createReminder(title: String, delayMinutes: Long, repeatDaily: Boolean = false): String {
        val safeMinutes = delayMinutes.coerceAtLeast(1L)
        val triggerMs = System.currentTimeMillis() + safeMinutes * 60_000L
        val id = localDb.addReminder(title, triggerMs, repeatDaily, "")
        val workId = ReminderWorker.schedule(context, id, title, safeMinutes, repeatDaily)
        KrishnaRuntimeState.setReminders(localDb.getReminders())
        return "REMINDER_SET:$title (${safeMinutes}m, work=$workId)"
    }

    private suspend fun runLoop(
        command: String,
        source: String,
        imageBase64: String?,
        imageMimeType: String?
    ) {
        val effectiveMode = if (settings.autoDetectMode) SecurityPolicy.detectAiMode(command) else settings.activeAiMode
        KrishnaRuntimeState.setActiveMode(effectiveMode)
        val pid = currentProfileId()
        localDb.addChatMessage("user", command, effectiveMode, profileId = pid)
        KrishnaRuntimeState.setChatMessages(localDb.getChatMessages(profileId = pid))
        KrishnaRuntimeState.addLog("VOICE", "[$source • ${effectiveMode.label}] \"$command\"")

        if (SecurityPolicy.isCommandBlocked(command)) {
            KrishnaRuntimeState.setStatus(AgentStatus.BLOCKED)
            val msg = "Maaf kijiye Sir, UPI, banking, passwords aur OTP safety ke liye locked hain."
            finishTurn(command, source, "BLOCKED", msg, effectiveMode)
            return
        }

        // Paired Windows PC command router (runs real authenticated Desktop Agent calls!)
        if (imageBase64 == null && tryDesktopVoiceCommand(command, source, effectiveMode)) return

        // Offline local fast router (works cleanly with zero API key!)
        if (imageBase64 == null && tryLocalCommand(command, source, effectiveMode)) return

        val provider = providerSelector()
        val hasDirectKey = settings.geminiApiKey.isNotBlank()
        val hasBackend = settings.backendUrl.isNotBlank()
        if (!hasDirectKey && !hasBackend) {
            KrishnaRuntimeState.setStatus(AgentStatus.ERROR)
            val msg = "Sir, AI chat/vision ke liye More → Settings mein Gemini API key ya Backend Gateway URL daalein. (Apps, Play Store, Chrome, Maps, YouTube, Calculator, Notes, Reminders & RAM Clean offline bhi chalte hain!)"
            KrishnaRuntimeState.setError(msg)
            finishTurn(command, source, "FAILED", msg, effectiveMode)
            return
        }

        val activeTrait = com.krishna.ai.mummy.UnifiedBrainEngine.detectTrait(
            command = command,
            sleepHour = if (settings.mummySleepReminders) settings.mummySleepHour else 99,
            ignoredCheckIns = settings.ignoredCheckIns
        )
        KrishnaRuntimeState.setActiveTrait(activeTrait)
        voiceEngine.preferredVoiceGender = activeTrait.voicePref

        val installedSummary = buildInstalledAppsSummary()
        val memoriesSummary = localDb.getMemories(profileId = pid).take(12).joinToString("\n") { "- ${it.key}: ${it.value}" }
        val personality = buildString {
            append(settings.personalityHint)
            append("\n")
            append(
                com.krishna.ai.mummy.UnifiedBrainEngine.buildUnifiedSystemInstruction(
                    assistantName = settings.assistantName,
                    activeTrait = activeTrait,
                    ignoredCheckIns = settings.ignoredCheckIns,
                    studyPriority = settings.mummyStudyPriority
                )
            )
        }

        val stepHistory = mutableListOf<String>()
        try {
            KrishnaRuntimeState.setStatus(AgentStatus.THINKING)
            for (stepIndex in 1..MAX_STEPS) {
                val access = KrishnaAccessibilityService.instance
                val activePkg = access?.currentPackageName().orEmpty().ifBlank { KrishnaRuntimeState.activePackage.value }
                val screenSummary = access?.captureScreenSummary()
                    ?: "(Accessibility off — Intents/Notes/Reminders/Apps/Web/RAM Cleaner still work)"
                val health = healthMonitor.capture().also { KrishnaRuntimeState.updateHealth(it) }

                val plan = provider.planOrRespond(
                    mode = effectiveMode,
                    assistantName = settings.assistantName,
                    personalityHint = personality,
                    userCommand = command,
                    activePackage = activePkg,
                    screenSummary = screenSummary,
                    health = health,
                    recentNotifications = KrishnaRuntimeState.notifications.value,
                    memoriesSummary = memoriesSummary,
                    chatHistory = localDb.getChatMessages(8, profileId = pid),
                    installedAppsSummary = installedSummary,
                    stepHistory = stepHistory,
                    imageBase64 = if (stepIndex == 1) imageBase64 else null,
                    imageMimeType = if (stepIndex == 1) imageMimeType else null
                )

                val step = plan.nextAction
                val decision = SecurityPolicy.evaluate(
                    step = step,
                    activePackage = activePkg,
                    safetyMode = settings.safetyMode,
                    trustedPackages = settings.trustedPackages,
                    targetIsPasswordField = access?.isActiveFieldPassword() == true
                )

                if (decision == PolicyDecision.BLOCK || step.type == AgentActionType.SECURITY_BLOCK) {
                    KrishnaRuntimeState.setStatus(AgentStatus.BLOCKED)
                    finishTurn(command, source, "BLOCKED", plan.spokenReplyHinglish.ifBlank { "Security policy ne block kar diya." }, effectiveMode)
                    return
                }

                if (decision == PolicyDecision.REQUIRE_APPROVAL) {
                    KrishnaRuntimeState.setStatus(AgentStatus.WAITING_APPROVAL)
                    val prompt = PendingApproval(
                        title = if (settings.safetyMode.name == "SAFE_STEP_BY_STEP") "Safe Step-by-Step" else "Smart Confirm",
                        description = plan.spokenReplyHinglish.ifBlank { "Kya main ye action kar du?" },
                        detail = "${step.type.name} | ${step.targetApp.ifBlank { activePkg }} | ${step.targetText}",
                        mode = settings.safetyMode
                    )
                    speakIfEnabled("Approval chahiye: ${step.reason.ifBlank { step.type.name }}")
                    val deferred = KrishnaRuntimeState.beginApproval(prompt)
                    runCatching { ApprovalOverlayActivity.launch(context) }
                    if (!deferred.await()) {
                        KrishnaRuntimeState.setStatus(AgentStatus.IDLE)
                        finishTurn(command, source, "CANCELLED", "Thik hai Sir, step cancel kar diya.", effectiveMode)
                        return
                    }
                }

                val sourcesJson = if (plan.sources.isEmpty()) "" else {
                    JSONArray().apply {
                        plan.sources.forEach { put(JSONObject().put("title", it.title).put("url", it.url)) }
                    }.toString()
                }

                if (step.type == AgentActionType.COMPLETE || plan.status == "done" || step.type == AgentActionType.REQUEST_USER_HELP) {
                    KrishnaRuntimeState.setStatus(AgentStatus.IDLE)
                    val replyText = plan.spokenReplyHinglish.ifBlank { "Ji Sir, kaam ho gaya hai!" }
                    finishTurn(command, source, "OK", replyText, effectiveMode, sourcesJson)
                    return
                }

                KrishnaRuntimeState.setStatus(AgentStatus.ACTING)
                val execResult = executeStep(step, access)
                stepHistory += "Step $stepIndex: ${step.type} -> $execResult"
                KrishnaRuntimeState.addLog("ACTION", "${step.type}: $execResult", LogLevel.OK)
                delay(700)
            }
            KrishnaRuntimeState.setStatus(AgentStatus.IDLE)
            finishTurn(command, source, "OK", "Safety limit ($MAX_STEPS steps) poori ho gayi hai Sir.", effectiveMode)
        } catch (_: CancellationException) {
            // Stopped cleanly
        } catch (e: Exception) {
            KrishnaRuntimeState.setStatus(AgentStatus.ERROR)
            val err = e.message ?: "Technical error aa gaya Sir."
            KrishnaRuntimeState.setError(err)
            finishTurn(command, source, "FAILED", err, effectiveMode)
        }
    }

    private fun tryLocalCommand(command: String, source: String, mode: AiMode): Boolean {
        val lower = command.lowercase().trim()
        val trait = com.krishna.ai.mummy.UnifiedBrainEngine.detectTrait(
            command = command,
            sleepHour = if (settings.mummySleepReminders) settings.mummySleepHour else 99,
            ignoredCheckIns = settings.ignoredCheckIns
        )
        KrishnaRuntimeState.setActiveTrait(trait)
        voiceEngine.preferredVoiceGender = trait.voicePref

        // -1. Explain unified single-brain personality if user asks to switch modes
        if (FamilyMoodEngine.detectMoodSwitch(command) != null) {
            val msg = "Ab koi alag manual mode buttons nahi hain — ek hi Unified Brain (${settings.assistantName}) time aur situation ke hisaab se Mummy, Papa, Sister aur Dost traits ko automatically blend karta hai! Abhi main \"${trait.label}\" vibe mein hoon."
            finishTurn(command, source, "OK", msg, mode)
            return true
        }

        // -0.5. Friendly offline greeting matching unified single brain & time of day
        if (lower in setOf("hi", "hello", "hey", "namaste", "kaise ho", "kya hal hai", "kya haal hai", "good morning", "good night")) {
            val reply = if (lower.contains("good night") || lower.contains("so raha")) {
                com.krishna.ai.mummy.MummyModeEngine.pickMessage(MummyTopic.SLEEP, settings.mummyStrictnessLevel)
            } else {
                com.krishna.ai.mummy.UnifiedBrainEngine.buildUnifiedGreeting(
                    assistantName = settings.assistantName,
                    ignoredCheckIns = settings.ignoredCheckIns
                )
            }
            finishTurn(command, source, "OK", reply, mode)
            return true
        }

        // -0.40. Voice Volume Control (AudioManager media & ring)
        val volRes = com.krishna.ai.device.AudioVolumeHelper.handleVoiceCommand(context, command)
        if (volRes.handled) {
            finishTurn(command, source, "OK", volRes.reply, mode)
            return true
        }

        // -0.38. Honest playful reply for "baat na manu to phone lock kar diya karo"
        if (listOf("baat na", "bat na", "na manu", "na maanu", "mana karu").any { lower.contains(it) } &&
            (lower.contains("lock") || lower.contains("band"))
        ) {
            finishTurn(
                command,
                source,
                "OK",
                "Haha, samajh gaya! Android security mujhe tumhe zabardasti apne phone se lock-out karne nahi deti (aur main aisa karunga bhi nahi). Focus chahiye to bolo: \"Instagram aur Free Fire hide kar do 2 baje tak\" — main unhe School Stealth Mode mein lock kar dunga!",
                mode
            )
            return true
        }

        // -0.35. Dynamic School Stealth / Voice App-Hide & Lock Mode (zero hardcoded apps/times)
        com.krishna.ai.automation.StealthCommandParser.parse(command)?.let { stealth ->
            if (stealth.isUnlock) {
                com.krishna.ai.automation.SchoolStealthManager.deactivate(context, notify = false)
                finishTurn(command, source, "OK", "Welcome back! School Stealth OFF kar diya — sab apps unlock ho gaye.", mode)
                return true
            }
            val resolvedPkgs = stealth.appNames.mapNotNull { resolvePackageName(it) }.toSet()
            if (resolvedPkgs.isEmpty()) {
                finishTurn(command, source, "FAILED", "Lock karne ke liye app name clear nahi mila (e.g. \"Instagram aur Free Fire hide kar do 2 baje tak\").", mode)
                return true
            }
            val locked = com.krishna.ai.automation.SchoolStealthManager.activate(context, resolvedPkgs, stealth.unlockAtMs)
            val accessTip = if (KrishnaAccessibilityService.instance == null) " (Note: Enforcement ke liye Setup Wizard mein Accessibility ON karein.)" else ""
            val msg = "Done! ${locked.size} app(s) School Stealth Mode mein lock kar diye (${stealth.timeLabel}).$accessTip"
            finishTurn(command, source, "OK", msg, mode)
            return true
        }

        // -0.30. Dynamic Scheduled Actions (SMS, Call & WhatsApp via exact AlarmManager + SQLite)
        com.krishna.ai.automation.DynamicScheduleParser.parse(command)?.let { sched ->
            val resolvedPhone = com.krishna.ai.automation.ScheduledActionScheduler.resolveContactPhone(context, sched.recipientName)
            val id = localDb.addScheduledAction(
                actionType = sched.actionType,
                recipientName = sched.recipientName,
                phoneNumber = resolvedPhone,
                messageBody = sched.messageBody,
                triggerAtMs = sched.triggerAtMs
            )
            val entry = localDb.getScheduledActions().firstOrNull { it.id == id }
            if (entry != null) {
                com.krishna.ai.automation.ScheduledActionScheduler.schedule(context, entry)
                KrishnaRuntimeState.setScheduledActions(localDb.getScheduledActions())
            }
            val phoneNote = if (resolvedPhone.isNotBlank()) " ($resolvedPhone)" else " (number not found — grant Contacts or edit in Setup)"
            val bodyNote = if (sched.messageBody.isNotBlank()) ": \"${sched.messageBody}\"" else ""
            val safetyNote = when (sched.actionType) {
                com.krishna.ai.automation.ScheduledActionType.SMS ->
                    if (settings.allowAutoScheduledSms) " (Auto-SMS ON)" else " (trigger par 1-tap Send notification aayega)"
                com.krishna.ai.automation.ScheduledActionType.CALL ->
                    if (settings.allowAutoScheduledCall) " (Auto-Call ON)" else " (trigger par 1-tap Call notification aayega)"
                com.krishna.ai.automation.ScheduledActionType.WHATSAPP ->
                    " (trigger par pre-filled WhatsApp open notification aayega; Send aap tap karein)"
            }
            finishTurn(
                command, source, "OK",
                "Done! ${sched.actionType.label} schedule ho gaya: ${sched.recipientName}$phoneNote @ ${sched.timeLabel}$bodyNote.$safetyNote",
                mode
            )
            return true
        }

        // -0.25. Safe WhatsApp / SMS message draft (never silently auto-sends)
        MessageDraftParser.parse(command)?.let { draft ->
            val res = openMessageDraft(draft)
            val msg = when (res) {
                "DRAFT_WHATSAPP_READY" -> "WhatsApp par ${draft.recipient} ke liye message draft ready kar diya hai! Contact select karke Send button aap confirm karein (safety ke liye silent auto-send off hai)."
                "DRAFT_SMS_READY" -> "SMS draft ready kar diya hai (${draft.recipient}). Review karke aap Send tap karein."
                "WHATSAPP_MISSING_PLAYSTORE" -> "WhatsApp installed nahi mila — Play Store khol diya hai."
                else -> "Message app open nahi ho paya ($res)."
            }
            finishTurn(command, source, if (res.startsWith("DRAFT_")) "OK" else "FAILED", msg, mode)
            return true
        }

        // -0.1. Alarm / Calendar / Screen Time / Notification Summary (read-only safe telemetry)
        if (lower.contains("alarm") && !lower.contains("set alarm")) {
            finishTurn(command, source, "OK", deviceIntel.readNextAlarmSummary(), mode)
            return true
        }
        if (lower.contains("calendar") || lower.contains("aaj ka plan") || lower.contains("upcoming event")) {
            finishTurn(command, source, "OK", deviceIntel.readUpcomingCalendarSummary(), mode)
            return true
        }
        if (lower.contains("screen time") || lower.contains("kitni der phone") || lower.contains("usage time")) {
            finishTurn(command, source, "OK", deviceIntel.readDailyScreenTimeSummary(), mode)
            return true
        }
        if (lower.contains("notification") || lower.contains("kya message aaya") || lower.contains("notifications")) {
            val notifs = KrishnaRuntimeState.notifications.value
            val msg = if (notifs.isEmpty()) {
                "Abhi koi recent notification captured nahi hai (Setup Wizard mein Notification Listener check karein)."
            } else {
                "Recent notifications (OTP redacted):\n" + notifs.take(5).joinToString("\n") {
                    "• ${it.appLabel}: ${it.title} — ${it.text.take(80)}"
                }
            }
            finishTurn(command, source, "OK", msg, mode)
            return true
        }

        // 0. Custom voice aliases from SQLite
        localDb.getVoiceAliases().firstOrNull { lower.contains(it.aliasPhrase) }?.let { alias ->
            val res = launchApp(alias.targetPackage)
            val msg = if (res.startsWith("OPENED:")) "${alias.targetLabel} khol diya!" else "App open nahi hua ($res). Play Store check karein?"
            finishTurn(command, source, if (res.startsWith("OPENED:")) "OK" else "FAILED", msg, mode)
            return true
        }

        // 1. Background RAM clean / Active app close
        if (listOf("active app band", "close active", "close app", "sab app band", "ye app band").any { lower.contains(it) }) {
            val res = appCleaner.closeActiveAndClean(KrishnaAccessibilityService.instance)
            val msg = if (res.closedActiveApp) {
                "Active app se bahar aa gaya aur ${res.clearedAppsCount} background apps saaf kiye! Free RAM: ${res.freeRamAfterMb} MB."
            } else {
                "${res.clearedAppsCount} idle background apps saaf kiye (Free RAM: ${res.freeRamAfterMb} MB). Active app band karne ke liye Accessibility ON karein."
            }
            finishTurn(command, source, "OK", msg, mode)
            return true
        }
        if (listOf("faltu app", "background app", "ram clean", "clean ram", "free ram", "phone boost", "unused app").any { lower.contains(it) }) {
            val msg = cleanBackgroundAppsNow()
            val pid = currentProfileId()
            localDb.addChatMessage("assistant", msg, mode, profileId = pid)
            KrishnaRuntimeState.setChatMessages(localDb.getChatMessages(profileId = pid))
            return true
        }

        // 2. Full Phone Intelligence Report / Battery / Storage / Slow / App Usage
        if (listOf("health report", "phone report", "phone slow", "zyada use", "top apps", "usage", "health", "battery", "temperature", "temp", "storage", "sab thik", "phone check").any { lower.contains(it) } &&
            listOf("whatsapp", "youtube", "instagram", "play store", "chrome", "message", "video", "upload").none { lower.contains(it) }
        ) {
            val report = deviceIntel.generateReport()
            KrishnaRuntimeState.updateHealth(healthMonitor.capture())
            val msg = if (lower.contains("report") || lower.contains("slow") || lower.contains("zyada use") || lower.contains("usage") || lower.contains("top apps")) {
                report.toReadableSummary()
            } else {
                "Battery ${report.battery.levelPercent}% (${if (report.battery.isCharging) "Charging" else "Battery"}), Temp ${"%.1f".format(report.battery.temperatureC)}°C, RAM Free ${report.ramFreeMb} MB, Storage Free ${"%.1f".format(report.storage.freeGb)} GB, Score ${report.overallScore}/100, Network ${report.network.connectionType}."
            }
            finishTurn(command, source, "OK", msg, mode)
            return true
        }
        if (lower.contains("bluetooth") && (lower.contains("open") || lower.contains("khol") || lower.contains("setting"))) {
            openSettingsScreen("bluetooth")
            finishTurn(command, source, "OK", "Bluetooth settings open kar di hai.", mode)
            return true
        }
        if ((lower.contains("wi-fi") || lower.contains("wifi")) && (lower.contains("open") || lower.contains("khol") || lower.contains("setting"))) {
            openSettingsScreen("wifi")
            finishTurn(command, source, "OK", "Wi-Fi settings open kar di hai.", mode)
            return true
        }

        // 3. YouTube search / song play
        if (lower.contains("youtube") && (lower.contains("search") || lower.contains("tutorial") || lower.contains("video") || lower.contains("play") || lower.contains("song") || lower.contains("gaana") || lower.contains("bajao"))) {
            val q = lower.replace("youtube", "").replace(Regex("\\b(par|pe|mein|search|karo|open|kholo|for|on|videos?|play|song|gaana|bajao|chala|chalao)\\b"), " ").replace(Regex("\\s+"), " ").trim()
            val res = openYouTubeSearch(q.ifEmpty { "trending music" })
            finishTurn(command, source, "OK", "Ji Sir, YouTube par \"${q.ifEmpty { "trending music" }}\" search kar diya! ($res)", mode)
            return true
        }

        // 4. Google Maps search
        if (lower.contains("maps") || lower.contains("google maps") || lower.contains("navigate")) {
            val place = lower.replace("google maps", "").replace("maps", "").replace(Regex("\\b(par|pe|mein|search|karo|open|kholo|navigate|to|direction)\\b"), " ").replace(Regex("\\s+"), " ").trim()
            val res = openMapsSearch(place.ifEmpty { "India" })
            finishTurn(command, source, "OK", "Ji Sir, Maps par \"$place\" open kar raha hoon! ($res)", mode)
            return true
        }

        // 5. Calculator & Settings
        if (lower.contains("calculator")) {
            val res = openCalculator()
            finishTurn(command, source, "OK", "Ji Sir, Calculator khol diya! ($res)", mode)
            return true
        }
        if (lower.contains("settings") && (lower.contains("open") || lower.contains("khol"))) {
            val target = when {
                lower.contains("wifi") -> "wifi"
                lower.contains("sound") -> "sound"
                lower.contains("display") -> "display"
                lower.contains("battery") -> "battery"
                else -> "main"
            }
            openSettingsScreen(target)
            finishTurn(command, source, "OK", "Ji Sir, Settings ($target) open kar di hai!", mode)
            return true
        }

        // 6. Dial screen (never silent call)
        val numMatch = Regex("(\\+?\\d{10,13})").find(lower)
        if ((lower.contains("call") || lower.contains("dial")) && numMatch != null) {
            openDialScreen(numMatch.value)
            finishTurn(command, source, "OK", "Ji Sir, ${numMatch.value} ke liye calling screen khol di hai. Call button aap tap karein.", mode)
            return true
        }

        // 7. Quick Note & Reminder
        if (lower.startsWith("note ") || lower.contains("note banao") || lower.contains("create a note")) {
            val body = command.replace(Regex("(?i)(note banao|create a note|about|note:)"), "").trim().ifEmpty { command }
            createNote("Quick Note", body)
            finishTurn(command, source, "OK", "Ji Sir, note save kar diya hai: \"$body\".", mode)
            return true
        }
        if (lower.contains("remind") || lower.contains("reminder")) {
            val minMatch = Regex("(\\d+)\\s*(min|minute|minutes|ghante|hour)").find(lower)
            val mins = if (minMatch != null) {
                val n = minMatch.groupValues[1].toLongOrNull() ?: 30L
                if (minMatch.groupValues[2].startsWith("gh") || minMatch.groupValues[2].startsWith("h")) n * 60L else n
            } else 60L
            createReminder(command.take(60), mins, lower.contains("every morning") || lower.contains("daily") || lower.contains("roj"))
            finishTurn(command, source, "OK", "Ji Sir, reminder set kar diya ($mins min baad; Doze mode mein thoda up-down ho sakta hai).", mode)
            return true
        }

        // 8. Play Store
        if (lower.contains("play store") || lower.contains("playstore")) {
            val q = lower.replace("play store", "").replace("playstore", "").replace(Regex("\\b(open|kholo|khol|karo|par|pe|search|app|download|launch)\\b"), " ").replace(Regex("\\s+"), " ").trim()
            openPlayStore(q)
            finishTurn(command, source, "OK", if (q.isEmpty()) "Ji Sir, Play Store khol diya!" else "Ji Sir, Play Store par \"$q\" search kar diya!", mode)
            return true
        }

        // 9. Website / Chrome
        val urlMatch = Regex("(https?://\\S+|[a-zA-Z0-9-]+\\.(com|in|org|net|io|co|ai|gov|edu)(/\\S*)?)").find(command)
        if (urlMatch != null && (lower.contains("open") || lower.contains("khol") || lower.contains("website") || lower.contains("chrome") || lower == urlMatch.value.lowercase())) {
            openWebsite(urlMatch.value)
            finishTurn(command, source, "OK", "Ji Sir, Chrome mein ${urlMatch.value} khol raha hoon!", mode)
            return true
        }
        if (lower.contains("chrome") || (lower.contains("search") && !lower.contains("whatsapp") && !lower.contains("youtube"))) {
            val q = lower.replace("chrome", "").replace("google", "").replace(Regex("\\b(open|kholo|khol|karo|par|pe|mein|search|website|browser)\\b"), " ").replace(Regex("\\s+"), " ").trim()
            if (q.isEmpty()) launchApp("com.android.chrome") else searchWebInChrome(q)
            finishTurn(command, source, "OK", if (q.isEmpty()) "Ji Sir, Chrome khol diya!" else "Ji Sir, Chrome par \"$q\" search kar raha hoon!", mode)
            return true
        }

        // 10. Camera
        if ((lower.contains("camera") || lower.contains("video record")) && !lower.contains("upload")) {
            openCameraVideo()
            finishTurn(command, source, "OK", "Ji Sir, Camera video mode khol diya!", mode)
            return true
        }

        // 11. Simple "open <app>" / "<app> kholo" (offers Play Store if missing!)
        val openPattern = Regex("^(?:open|launch|start)\\s+(.+)$|^(.+?)\\s+(?:kholo|khol do|khol|chalu karo|on karo)$")
        openPattern.find(lower)?.let { m ->
            val appName = (m.groupValues[1].ifBlank { m.groupValues[2] }).trim()
            if (appName.isNotEmpty() && appName.split(" ").size <= 3 && !lower.contains("message") && !lower.contains("bhejo")) {
                val res = launchApp(appName)
                if (res.startsWith("OPENED:")) {
                    finishTurn(command, source, "OK", "Ji Sir, $appName khol diya!", mode)
                    return true
                } else if (res.startsWith("APP_NOT_FOUND:")) {
                    openPlayStore(appName)
                    finishTurn(command, source, "OK", "$appName installed nahi mila — maine Play Store par \"$appName\" search khol diya hai.", mode)
                    return true
                }
            }
        }
        return false
    }

    private fun finishTurn(command: String, source: String, status: String, reply: String, mode: AiMode, sourcesJson: String = "") {
        val pid = currentProfileId()
        localDb.addChatMessage("assistant", reply, mode, sourcesJson, profileId = pid)
        localDb.addCommandHistory(command, source, status, reply)
        KrishnaRuntimeState.setChatMessages(localDb.getChatMessages(profileId = pid))
        KrishnaRuntimeState.setCommandHistory(localDb.getCommandHistory())
        KrishnaRuntimeState.addLog(status, reply, when (status) { "OK" -> LogLevel.OK; "BLOCKED" -> LogLevel.BLOCK; else -> LogLevel.WARN })
        if (status != "BLOCKED" && status != "FAILED") KrishnaRuntimeState.setStatus(AgentStatus.IDLE)
        speakIfEnabled(reply)
    }

    private suspend fun tryDesktopVoiceCommand(command: String, source: String, mode: AiMode): Boolean {
        val lower = command.lowercase().trim()
        val mentionsPc = listOf("pc ", "pc par", "pc pe", "mere pc", "computer", "laptop").any { lower.contains(it) }
        if (!mentionsPc) return false

        val pcUrl = settings.desktopAgentUrl
        val pcToken = settings.desktopAgentToken
        if (pcUrl.isBlank() || pcToken.isBlank()) {
            KrishnaRuntimeState.setPcConnectionStatus("PC: Not Paired")
            finishTurn(
                command, source, "FAILED",
                "Sir, aapka Windows PC abhi paired nahi hai. More → Desktop mein Pairing JSON paste karke connect kijiye.",
                mode
            )
            return true
        }

        KrishnaRuntimeState.setStatus(AgentStatus.ACTING)
        val appMap = listOf(
            "android studio" to "android_studio",
            "vs code" to "vscode", "vscode" to "vscode",
            "chrome" to "chrome",
            "explorer" to "explorer", "files" to "explorer",
            "notepad" to "notepad",
            "terminal" to "terminal", "cmd" to "terminal",
            "calculator" to "calculator"
        )
        appMap.firstOrNull { (k, _) -> lower.contains(k) }?.let { (label, key) ->
            val res = desktopClient.openApp(pcUrl, pcToken, key)
            res.onSuccess {
                KrishnaRuntimeState.setPcConnectionStatus("PC: Connected")
                finishTurn(command, source, "OK", FamilyMoodEngine.styleOfflineReply(settings.activeFamilyMood, "PC par $label open kar diya hai!"), mode)
            }.onFailure { err ->
                KrishnaRuntimeState.setPcConnectionStatus("PC: Offline")
                finishTurn(command, source, "FAILED", "PC par $label nahi khul paya: ${err.message}", mode)
            }
            return true
        }

        if (listOf("git status", "project check", "error check", "build", "test").any { lower.contains(it) }) {
            val check = when {
                lower.contains("assemble") || lower.contains("build") -> "gradle_assemble_debug"
                lower.contains("test") -> "gradle_test_debug"
                lower.contains("diff") -> "git_diff_stat"
                else -> "git_status"
            }
            val res = desktopClient.startTask(pcUrl, pcToken, check)
            res.onSuccess { task ->
                KrishnaRuntimeState.setPcConnectionStatus("PC: Connected")
                finishTurn(
                    command, source, "OK",
                    "PC par task '${task.check}' start kar diya (ID: ${task.id}). Live progress More → Desktop mein dekhein ya Cancel karein.",
                    mode
                )
            }.onFailure { err ->
                KrishnaRuntimeState.setPcConnectionStatus("PC: Offline")
                finishTurn(command, source, "FAILED", "PC task start nahi hua: ${err.message}", mode)
            }
            return true
        }

        val urlMatch = Regex("(https?://\\S+|[a-zA-Z0-9-]+\\.(com|in|org|net|io|co|ai)(/\\S*)?)").find(command)
        if (urlMatch != null) {
            val targetUrl = SecurityPolicy.sanitizeWebUrl(urlMatch.value) ?: return false
            val res = desktopClient.openUrl(pcUrl, pcToken, targetUrl)
            res.onSuccess {
                KrishnaRuntimeState.setPcConnectionStatus("PC: Connected")
                finishTurn(command, source, "OK", "PC browser mein $targetUrl open kar diya hai!", mode)
            }.onFailure { err ->
                KrishnaRuntimeState.setPcConnectionStatus("PC: Offline")
                finishTurn(command, source, "FAILED", "PC browser mein URL nahi khula: ${err.message}", mode)
            }
            return true
        }

        if (lower.contains("status") || lower.contains("check") || lower.contains("connected")) {
            val res = desktopClient.fetchStatus(pcUrl, pcToken)
            res.onSuccess { st ->
                KrishnaRuntimeState.setPcConnectionStatus("PC: Connected")
                KrishnaRuntimeState.setPcActiveTasksCount(st.activeTasks)
                finishTurn(
                    command, source, "OK",
                    "PC Connected: ${st.deviceName} (${st.os}), root=${st.approvedRootName}, active tasks=${st.activeTasks}.",
                    mode
                )
            }.onFailure { err ->
                KrishnaRuntimeState.setPcConnectionStatus("PC: Offline")
                finishTurn(command, source, "FAILED", "PC unreachable: ${err.message}", mode)
            }
            return true
        }
        return false
    }

    private suspend fun executeStep(step: AgentStep, access: KrishnaAccessibilityService?): String = when (step.type) {
        AgentActionType.OPEN_APP -> launchApp(step.targetApp)
        AgentActionType.OPEN_PLAY_STORE -> openPlayStore(step.targetText.ifBlank { step.targetApp })
        AgentActionType.OPEN_WEBSITE -> openWebsite(step.targetText.ifBlank { step.textInput })
        AgentActionType.WEB_SEARCH -> searchWebInChrome(step.targetText.ifBlank { step.textInput })
        AgentActionType.OPEN_YOUTUBE_SEARCH -> openYouTubeSearch(step.targetText.ifBlank { step.textInput })
        AgentActionType.OPEN_MAPS_SEARCH -> openMapsSearch(step.targetText.ifBlank { step.textInput })
        AgentActionType.OPEN_CALCULATOR -> openCalculator()
        AgentActionType.OPEN_SETTINGS -> openSettingsScreen(step.targetText)
        AgentActionType.OPEN_DIAL_SCREEN -> openDialScreen(step.targetText)
        AgentActionType.PREPARE_EMAIL_DRAFT -> prepareEmailDraft(step.targetText, step.textInput)
        AgentActionType.CREATE_NOTE -> createNote(step.targetText, step.textInput)
        AgentActionType.CREATE_REMINDER -> createReminder(step.targetText, step.textInput.toLongOrNull() ?: 60L)
        AgentActionType.SAVE_MEMORY -> {
            val pid = currentProfileId()
            val id = localDb.saveMemory("fact", step.targetText, step.textInput, profileId = pid)
            if (id < 0) "REFUSED_SENSITIVE_MEMORY" else { KrishnaRuntimeState.setMemories(localDb.getMemories(profileId = pid)); "MEMORY_SAVED" }
        }
        AgentActionType.CLEAN_BACKGROUND_APPS -> cleanBackgroundAppsNow()
        AgentActionType.CLOSE_ACTIVE_APP -> {
            val res = appCleaner.closeActiveAndClean(access)
            "CLOSED_ACTIVE=${res.closedActiveApp},CLEARED=${res.clearedAppsCount}"
        }
        AgentActionType.PC_OPEN_APP -> desktopClient.openApp(settings.desktopAgentUrl, settings.desktopAgentToken, step.targetApp)
            .fold(onSuccess = { "PC_OPENED:$it" }, onFailure = { "PC_FAILED:${it.message}" })
        AgentActionType.PC_OPEN_URL -> desktopClient.openUrl(settings.desktopAgentUrl, settings.desktopAgentToken, step.targetText)
            .fold(onSuccess = { "PC_URL_OPENED:$it" }, onFailure = { "PC_FAILED:${it.message}" })
        AgentActionType.PC_RUN_CHECK -> desktopClient.startTask(settings.desktopAgentUrl, settings.desktopAgentToken, step.targetText)
            .fold(onSuccess = { "PC_TASK_STARTED:${it.id}:${it.check}" }, onFailure = { "PC_FAILED:${it.message}" })
        AgentActionType.CLICK_TEXT -> if (access?.clickNodeByText(step.targetText) == true) "CLICKED" else "NOT_FOUND:${step.targetText}"
        AgentActionType.TYPE_TEXT -> if (access?.typeTextIntoField(step.textInput, step.targetText) == true) "TYPED" else "INPUT_NOT_FOUND"
        AgentActionType.SCROLL -> if (access?.scroll(step.direction) == true) "SCROLLED" else "SCROLL_FAILED"
        AgentActionType.GLOBAL_BACK -> if (access?.pressBack() == true) "BACK_OK" else "BACK_FAILED"
        AgentActionType.GLOBAL_HOME -> if (access?.pressHome() == true) "HOME_OK" else "HOME_FAILED"
        AgentActionType.OPEN_CAMERA_VIDEO -> openCameraVideo()
        AgentActionType.OPEN_SHARE_VIDEO -> openLatestVideoShare(step.targetApp)
        AgentActionType.SEND_SMS_INTENT -> openSmsComposer(step.targetText, step.textInput)
        AgentActionType.HEALTH_CHECK -> healthMonitor.capture().toPromptSummary()
        AgentActionType.READ_NOTIFICATIONS -> KrishnaRuntimeState.notifications.value.take(5).joinToString(" | ") { "${it.appLabel}: ${it.title} - ${it.text}" }.ifBlank { "NO_RECENT" }
        else -> "NOOP"
    }

    private fun launchApp(pkgOrName: String): String {
        val pm = context.packageManager
        val resolvedPkg = resolvePackageName(pkgOrName) ?: return "APP_NOT_FOUND:$pkgOrName"
        if (SecurityPolicy.isPackageBlocked(resolvedPkg) && resolvedPkg != "com.android.vending") return "BLOCKED_APP"
        val intent = pm.getLaunchIntentForPackage(resolvedPkg) ?: return "NO_LAUNCH_INTENT"
        return runCatching {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            KrishnaRuntimeState.setActivePackage(resolvedPkg)
            "OPENED:$resolvedPkg"
        }.getOrElse { "LAUNCH_FAILED:${it.message}" }
    }

    private fun openCameraVideo(): String = runCatching {
        context.startActivity(Intent(MediaStore.ACTION_VIDEO_CAPTURE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        "OPENED_CAMERA_VIDEO"
    }.getOrElse { "CAMERA_UNAVAILABLE" }

    private fun openLatestVideoShare(targetApp: String): String {
        val uri = runCatching {
            context.contentResolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI, arrayOf(MediaStore.Video.Media._ID),
                null, null, "${MediaStore.Video.Media.DATE_ADDED} DESC"
            )?.use { c -> if (c.moveToFirst()) Uri.withAppendedPath(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, c.getLong(0).toString()) else null }
        }.getOrNull() ?: return "NO_VIDEO_FOUND"
        val share = Intent(Intent.ACTION_SEND).apply {
            type = "video/*"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            resolvePackageName(targetApp)?.let { if (!SecurityPolicy.isPackageBlocked(it)) `package` = it }
        }
        return runCatching {
            context.startActivity(Intent.createChooser(share, "Upload Video").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            "OPENED_SHARE"
        }.getOrElse { "SHARE_FAILED" }
    }

    private fun openSmsComposer(phoneNumber: String, message: String): String = runCatching {
        context.startActivity(
            Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$phoneNumber"))
                .putExtra("sms_body", message)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        "OPENED_SMS_DRAFT"
    }.getOrElse { "SMS_FAILED" }

    private fun resolvePackageName(input: String): String? {
        val trimmed = input.trim()
        if (trimmed.contains('.') && isInstalled(trimmed)) return trimmed
        val lower = trimmed.lowercase()
        val aliases = mapOf(
            "whatsapp" to "com.whatsapp", "youtube" to "com.google.android.youtube",
            "instagram" to "com.instagram.android", "chrome" to "com.android.chrome",
            "play store" to "com.android.vending", "playstore" to "com.android.vending",
            "telegram" to "org.telegram.messenger", "snapchat" to "com.snapchat.android",
            "facebook" to "com.facebook.katana", "sms" to "com.google.android.apps.messaging",
            "messages" to "com.google.android.apps.messaging", "maps" to "com.google.android.apps.maps",
            "camera" to "com.android.camera", "gmail" to "com.google.android.gm"
        )
        aliases[lower]?.let { if (isInstalled(it)) return it }
        val apps = runCatching {
            context.packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
        }.getOrDefault(emptyList())
        return apps.firstOrNull { it.loadLabel(context.packageManager).toString().contains(trimmed, ignoreCase = true) }?.activityInfo?.packageName
    }

    private fun isInstalled(pkg: String): Boolean = runCatching {
        context.packageManager.getPackageInfo(pkg, PackageManager.GET_ACTIVITIES); true
    }.getOrDefault(false)

    private fun buildInstalledAppsSummary(): String {
        val pm = context.packageManager
        return runCatching {
            pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
                .mapNotNull { info ->
                    val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                    if (SecurityPolicy.isPackageBlocked(pkg) && pkg != "com.android.vending") return@mapNotNull null
                    "${info.loadLabel(pm)}=$pkg"
                }.distinct().take(40).joinToString(", ")
        }.getOrDefault("(none)")
    }

    private fun speakIfEnabled(text: String) {
        KrishnaRuntimeState.setReply(text)
        if (settings.voiceRepliesEnabled && !KrishnaRuntimeState.isMuted.value) {
            voiceEngine.speechRate = settings.speechRate
            voiceEngine.preferredVoiceGender = KrishnaRuntimeState.activeTrait.value.voicePref
            voiceEngine.speak(text)
        }
    }

    companion object {
        private const val MAX_STEPS = 12
    }
}
