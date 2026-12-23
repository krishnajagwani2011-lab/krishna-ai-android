package com.krishna.ai

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.krishna.ai.core.AgentStatus
import com.krishna.ai.core.KrishnaRuntimeState
import com.krishna.ai.core.LogLevel
import com.krishna.ai.services.GuardianWatchdogWorker
import com.krishna.ai.services.KrishnaGuardianService
import com.krishna.ai.services.KrishnaWakeWordService
import com.krishna.ai.ui.KrishnaHudApp
import com.krishna.ai.ui.VoiceCommandActivity
import com.krishna.ai.ui.theme.KrishnaTheme

class MainActivity : ComponentActivity() {

    private lateinit var app: KrishnaApp

    private val runtimePermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results[Manifest.permission.RECORD_AUDIO] == true) {
            KrishnaRuntimeState.addLog("PERM", "Microphone permission granted", LogLevel.OK)
        }
        if (app.settings.guardianEnabled) {
            GuardianWatchdogWorker.schedule(this)
            KrishnaGuardianService.start(this)
        }
    }

    private val micForVoiceLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startVoiceCommand()
        else {
            KrishnaRuntimeState.setError("Mic permission dena zaroori hai Sir voice command ke liye.")
            KrishnaRuntimeState.addLog("MIC", "Microphone permission denied", LogLevel.WARN)
        }
    }

    private val micForWakeLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            app.settings.wakeWordEnabled = true
            KrishnaWakeWordService.start(this)
        } else {
            app.settings.wakeWordEnabled = false
            KrishnaRuntimeState.setError("Hey Krishna mode ke liye Mic permission zaroori hai.")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        app = application as KrishnaApp

        if (app.settings.lastCrashSummary.isNotBlank()) {
            KrishnaRuntimeState.addLog("DIAG", "Last error recovered: ${app.settings.lastCrashSummary}", LogLevel.WARN)
            app.settings.lastCrashSummary = ""
        }

        if (app.settings.guardianEnabled) {
            GuardianWatchdogWorker.schedule(this)
            runCatching { KrishnaGuardianService.start(this) }
        }

        handleDeepLink(intent)

        setContent {
            KrishnaTheme {
                KrishnaHudApp(
                    app = app,
                    onRequestMicAndStartVoice = { ensureMicAndListen() },
                    onRequestRuntimePermissions = { requestCorePermissions() },
                    onToggleWakeWord = { enabled -> toggleWakeWordService(enabled) }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleDeepLink(intent)
    }

    private fun handleDeepLink(intent: Intent?) {
        val data = intent?.data ?: return
        if (data.scheme != "krishnaai") return
        when (data.host) {
            "voice" -> runCatching { startActivity(Intent(this, VoiceCommandActivity::class.java)) }
            "health" -> app.orchestrator.submitCommand("Phone check karo sab thik hai na?")
            "chrome" -> app.orchestrator.submitCommand("Chrome kholo")
            "guardian" -> {
                app.settings.guardianEnabled = true
                GuardianWatchdogWorker.schedule(this)
                KrishnaGuardianService.start(this)
            }
        }
    }

    private fun toggleWakeWordService(enable: Boolean) {
        if (!enable) {
            app.settings.wakeWordEnabled = false
            KrishnaWakeWordService.stop(this)
            return
        }
        val micGranted = ContextCompat.checkSelfPermission(
            this, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (micGranted) {
            app.settings.wakeWordEnabled = true
            KrishnaWakeWordService.start(this)
        } else {
            micForWakeLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun requestCorePermissions() {
        val perms = buildList {
            add(Manifest.permission.RECORD_AUDIO)
            add(Manifest.permission.CAMERA)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.toTypedArray()
        runtimePermissionLauncher.launch(perms)
    }

    private fun ensureMicAndListen() {
        val granted = ContextCompat.checkSelfPermission(
            this, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) startVoiceCommand()
        else micForVoiceLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    private fun startVoiceCommand() {
        KrishnaRuntimeState.setForegroundVoiceActive(true)
        KrishnaRuntimeState.setStatus(AgentStatus.LISTENING)
        app.voiceEngine.startListening(
            onResult = { transcript ->
                KrishnaRuntimeState.setForegroundVoiceActive(false)
                app.orchestrator.submitCommand(transcript)
            },
            onError = { errorMsg ->
                KrishnaRuntimeState.setForegroundVoiceActive(false)
                KrishnaRuntimeState.setStatus(AgentStatus.IDLE)
                KrishnaRuntimeState.setError(errorMsg)
                KrishnaRuntimeState.addLog("MIC", errorMsg, LogLevel.WARN)
                KrishnaRuntimeState.setReply(errorMsg)
            }
        )
    }
}
