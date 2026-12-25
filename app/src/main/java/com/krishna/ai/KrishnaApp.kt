package com.krishna.ai

import android.app.Application
import com.krishna.ai.agent.KrishnaAgentOrchestrator
import com.krishna.ai.ai.BackendGatewayProvider
import com.krishna.ai.ai.GeminiAgentClient
import com.krishna.ai.ai.MaxBrainClient
import com.krishna.ai.core.AiProviderType
import com.krishna.ai.core.KrishnaRuntimeState
import com.krishna.ai.data.KrishnaLocalDb
import com.krishna.ai.data.SecureSettingsStore
import com.krishna.ai.desktop.DesktopAgentClient
import com.krishna.ai.device.DeviceIntelligenceEngine
import com.krishna.ai.firebase.FirebaseAuthSyncManager
import com.krishna.ai.live.LiveSessionManager
import com.krishna.ai.monitor.BackgroundAppCleaner
import com.krishna.ai.monitor.DeviceHealthMonitor
import com.krishna.ai.services.GuardianWatchdogWorker
import com.krishna.ai.services.MummyReminderWorker
import com.krishna.ai.smarthome.HomeAssistantClient
import com.krishna.ai.voice.VoiceEngine

class KrishnaApp : Application() {
    lateinit var settings: SecureSettingsStore
        private set
    lateinit var localDb: KrishnaLocalDb
        private set
    lateinit var healthMonitor: DeviceHealthMonitor
        private set
    lateinit var deviceIntel: DeviceIntelligenceEngine
        private set
    lateinit var liveSession: LiveSessionManager
        private set
    lateinit var appCleaner: BackgroundAppCleaner
        private set
    lateinit var geminiClient: GeminiAgentClient
        private set
    lateinit var backendProvider: BackendGatewayProvider
        private set
    lateinit var maxBrain: MaxBrainClient
        private set
    lateinit var authSync: FirebaseAuthSyncManager
        private set
    lateinit var homeAssistant: HomeAssistantClient
        private set
    lateinit var desktopClient: DesktopAgentClient
        private set
    lateinit var voiceEngine: VoiceEngine
        private set
    lateinit var orchestrator: KrishnaAgentOrchestrator
        private set

    override fun onCreate() {
        super.onCreate()
        settings = SecureSettingsStore(this)
        installCrashRecorder()

        localDb = KrishnaLocalDb(this)
        healthMonitor = DeviceHealthMonitor(this)
        deviceIntel = DeviceIntelligenceEngine(this)
        liveSession = LiveSessionManager(this, settings, localDb)
        appCleaner = BackgroundAppCleaner(this)
        homeAssistant = HomeAssistantClient()
        desktopClient = DesktopAgentClient()
        geminiClient = GeminiAgentClient(
            apiKeyProvider = { settings.geminiApiKey },
            modelProvider = { settings.geminiModel }
        )
        backendProvider = BackendGatewayProvider(
            baseUrlProvider = { settings.backendUrl },
            authTokenProvider = { settings.backendToken },
            modelProvider = { settings.geminiModel },
            parser = geminiClient
        )
        maxBrain = MaxBrainClient(
            baseUrlProvider = { settings.backendUrl },
            bearerTokenProvider = { settings.backendToken }
        )
        authSync = FirebaseAuthSyncManager(this, settings)
        voiceEngine = VoiceEngine(this).apply {
            speechRate = settings.speechRate
            preferredVoiceName = settings.preferredVoiceName
            preferredVoiceGender = settings.activeFamilyMood.voicePref
        }
        orchestrator = KrishnaAgentOrchestrator(
            context = this,
            settings = settings,
            localDb = localDb,
            healthMonitor = healthMonitor,
            deviceIntel = deviceIntel,
            appCleaner = appCleaner,
            desktopClient = desktopClient,
            providerSelector = {
                if (settings.aiProviderType == AiProviderType.BACKEND_GATEWAY) backendProvider else geminiClient
            },
            voiceEngine = voiceEngine
        )

        val initialTrait = com.krishna.ai.mummy.UnifiedBrainEngine.detectTrait(
            command = "",
            sleepHour = if (settings.mummySleepReminders) settings.mummySleepHour else 99,
            ignoredCheckIns = settings.ignoredCheckIns
        )
        settings.activeFamilyMood = com.krishna.ai.mummy.FamilyMood.JARVIS
        KrishnaRuntimeState.setAccentTheme(settings.accentTheme)
        KrishnaRuntimeState.setActiveMode(settings.activeAiMode)
        KrishnaRuntimeState.setActiveFamilyMood(com.krishna.ai.mummy.FamilyMood.JARVIS)
        KrishnaRuntimeState.setActiveTrait(initialTrait)
        KrishnaRuntimeState.setFavoritePackages(settings.favoritePackages)
        KrishnaRuntimeState.setPcConnectionStatus(
            if (settings.desktopAgentUrl.isNotBlank() && settings.desktopAgentToken.isNotBlank()) "PC: Paired"
            else "PC: Not Paired"
        )
        KrishnaRuntimeState.setBackendStatus(
            when {
                settings.aiProviderType == AiProviderType.BACKEND_GATEWAY && settings.backendUrl.isNotBlank() -> "Backend Configured"
                settings.geminiApiKey.isNotBlank() -> "Gemini BYOK Ready"
                else -> "Offline Ready"
            }
        )
        refreshDbState()
        runCatching { KrishnaRuntimeState.updateHealth(healthMonitor.capture()) }
        if (settings.guardianEnabled) GuardianWatchdogWorker.schedule(this)
        if (settings.mummyModeEnabled) MummyReminderWorker.schedule(this, settings.mummyReminderMinutes)
    }

    fun refreshDbState() {
        val pid = com.krishna.ai.mummy.FamilyMood.JARVIS.name
        runCatching {
            KrishnaRuntimeState.setChatMessages(localDb.getChatMessages(profileId = pid))
            KrishnaRuntimeState.setMemories(localDb.getMemories(profileId = pid))
            KrishnaRuntimeState.setNotes(localDb.getNotes(profileId = pid))
            KrishnaRuntimeState.setReminders(localDb.getReminders())
            KrishnaRuntimeState.setVoiceAliases(localDb.getVoiceAliases())
            KrishnaRuntimeState.setCommandHistory(localDb.getCommandHistory())
            KrishnaRuntimeState.setScheduledActions(localDb.getScheduledActions())
            val unlock = settings.stealthUnlockAtMs.takeIf { it > 0L }
            KrishnaRuntimeState.setStealthActive(
                settings.stealthActive,
                settings.stealthLockedPackages.size,
                unlock
            )
        }
    }

    private fun installCrashRecorder() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                settings.lastCrashSummary = "${throwable::class.java.simpleName}: ${throwable.message ?: "unknown"}"
            }
            previous?.uncaughtException(thread, throwable)
        }
    }

    override fun onTerminate() {
        runCatching { liveSession.endSession() }
        runCatching { voiceEngine.shutdown() }
        runCatching { localDb.close() }
        super.onTerminate()
    }
}
