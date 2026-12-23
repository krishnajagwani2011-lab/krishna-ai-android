package com.krishna.ai

import android.app.Application
import com.krishna.ai.agent.KrishnaAgentOrchestrator
import com.krishna.ai.ai.GeminiAgentClient
import com.krishna.ai.core.KrishnaRuntimeState
import com.krishna.ai.data.SecureSettingsStore
import com.krishna.ai.monitor.DeviceHealthMonitor
import com.krishna.ai.services.GuardianWatchdogWorker
import com.krishna.ai.voice.VoiceEngine

class KrishnaApp : Application() {
    lateinit var settings: SecureSettingsStore
        private set
    lateinit var healthMonitor: DeviceHealthMonitor
        private set
    lateinit var geminiClient: GeminiAgentClient
        private set
    lateinit var voiceEngine: VoiceEngine
        private set
    lateinit var orchestrator: KrishnaAgentOrchestrator
        private set

    override fun onCreate() {
        super.onCreate()
        settings = SecureSettingsStore(this)
        installCrashRecorder()

        KrishnaRuntimeState.setAccentTheme(settings.accentTheme)
        healthMonitor = DeviceHealthMonitor(this)
        geminiClient = GeminiAgentClient()
        voiceEngine = VoiceEngine(this).apply {
            speechRate = settings.speechRate
        }
        orchestrator = KrishnaAgentOrchestrator(
            context = this,
            settings = settings,
            healthMonitor = healthMonitor,
            geminiClient = geminiClient,
            voiceEngine = voiceEngine
        )
        runCatching { KrishnaRuntimeState.updateHealth(healthMonitor.capture()) }
        if (settings.guardianEnabled) {
            GuardianWatchdogWorker.schedule(this)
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
        runCatching { voiceEngine.shutdown() }
        super.onTerminate()
    }
}
