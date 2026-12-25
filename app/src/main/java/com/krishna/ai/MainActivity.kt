package com.krishna.ai

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.ContactsContract
import android.util.Base64
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.krishna.ai.core.AgentStatus
import com.krishna.ai.core.KrishnaRuntimeState
import com.krishna.ai.core.LogLevel
import com.krishna.ai.live.KrishnaScreenShareService
import com.krishna.ai.mummy.FamilyMood
import com.krishna.ai.services.GuardianWatchdogWorker
import com.krishna.ai.services.KrishnaGuardianService
import com.krishna.ai.services.KrishnaWakeWordService
import com.krishna.ai.services.MummyReminderWorker
import com.krishna.ai.ui.GoogleSignInGate
import com.krishna.ai.ui.KrishnaHudApp
import com.krishna.ai.ui.VoiceCommandActivity
import com.krishna.ai.ui.theme.KrishnaTheme
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream

class MainActivity : ComponentActivity() {

    private lateinit var app: KrishnaApp
    private var pendingVisionPrompt: String = "Is image ya screenshot mein kya hai? Error ho to explain karo aur fix batao."
    private var pendingLiveWithCamera = false
    private var authLoading by mutableStateOf(false)
    private var authError by mutableStateOf<String?>(null)

    private val googleSignInLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        authLoading = true
        authError = null
        lifecycleScope.launch {
            app.authSync.handleGoogleSignInResult(result.data)
                .onSuccess { session ->
                    authLoading = false
                    val greeting = "Hey ${session.firstName}! Main ready hoon. Batao kya karna hai?"
                    KrishnaRuntimeState.setReply(greeting)
                    if (app.settings.voiceRepliesEnabled && !KrishnaRuntimeState.isMuted.value) {
                        app.voiceEngine.speak(greeting)
                    }
                    syncCloudMemory()
                }
                .onFailure { err ->
                    authLoading = false
                    authError = err.message ?: "Google Sign-In cancel ya fail ho gaya."
                    KrishnaRuntimeState.addLog("AUTH", authError.orEmpty(), LogLevel.WARN)
                }
        }
    }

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

    private val livePermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val micOk = results[Manifest.permission.RECORD_AUDIO] == true
        val camOk = results[Manifest.permission.CAMERA] == true
        val hasLiveKey = app.settings.geminiApiKey.isNotBlank() || app.settings.backendUrl.isNotBlank()
        if (pendingLiveWithCamera && camOk) {
            app.liveSession.startCamera()
        }
        if (micOk && (hasLiveKey || !pendingLiveWithCamera)) {
            app.liveSession.startVoiceSession(enableCamera = pendingLiveWithCamera && camOk)
        } else if (!camOk && pendingLiveWithCamera) {
            KrishnaRuntimeState.setError("Face preview ke liye Camera permission zaroori hai.")
        } else if (!micOk && !pendingLiveWithCamera) {
            KrishnaRuntimeState.setError("Live Mode ke liye Microphone permission zaroori hai.")
        }
    }

    private val screenCaptureLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        if (result.resultCode == RESULT_OK && data != null) {
            KrishnaScreenShareService.start(this, result.resultCode, data)
        } else {
            KrishnaRuntimeState.setError("Screen sharing permission cancel kar di gayi.")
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

    private val contactsPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchContactPicker()
        } else {
            KrishnaRuntimeState.setError("Contacts permission deny hui — aap phone number direct daal kar dial screen khol sakte hain.")
        }
    }

    private val contactPickerLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val contactUri = result.data?.data ?: return@registerForActivityResult
        runCatching {
            contentResolver.query(
                contactUri,
                arrayOf(
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER
                ),
                null, null, null
            )?.use { c ->
                if (c.moveToFirst()) {
                    val name = c.getString(0).orEmpty()
                    val num = c.getString(1).orEmpty()
                    app.orchestrator.openDialScreen(num)
                    KrishnaRuntimeState.addLog("DIAL", "Opened dial screen for $name", LogLevel.OK)
                }
            }
        }.onFailure {
            KrishnaRuntimeState.setError("Contact read nahi ho paya: ${it.message}")
        }
    }

    private val imagePickerLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri == null) return@registerForActivityResult
        val encoded = encodeImageForVision(uri)
        if (encoded == null) {
            KrishnaRuntimeState.setError("Image load ya compress nahi ho payi. Chhoti JPG/PNG select kijiye.")
            return@registerForActivityResult
        }
        val (b64, mime) = encoded
        app.orchestrator.submitCommand(
            rawCommand = pendingVisionPrompt,
            source = "vision",
            imageBase64 = b64,
            imageMimeType = mime
        )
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
        if (app.settings.mummyModeEnabled) {
            MummyReminderWorker.schedule(this, app.settings.mummyReminderMinutes)
        }
        if (app.settings.overlayEnabled && com.krishna.ai.device.HyperOsHelper.canDrawOverlays(this)) {
            com.krishna.ai.services.KrishnaOverlayService.start(this)
        }

        app.authSync.session.value?.let { existing ->
            val greeting = "Hey ${existing.firstName}! Main ready hoon. Batao kya karna hai?"
            KrishnaRuntimeState.setReply(greeting)
            syncCloudMemory()
        }

        handleDeepLink(intent)

        setContent {
            KrishnaTheme {
                val session by app.authSync.session.collectAsState()
                if (session == null) {
                    GoogleSignInGate(
                        assistantName = app.settings.assistantName,
                        loading = authLoading,
                        errorText = authError,
                        configured = app.authSync.isConfigured,
                        onSignInClick = {
                            authError = null
                            runCatching { googleSignInLauncher.launch(app.authSync.getSignInIntent()) }
                                .onFailure { err -> authError = "Sign-in launch failed: ${err.message}" }
                        }
                    )
                } else {
                    KrishnaHudApp(
                        app = app,
                        onRequestMicAndStartVoice = { ensureMicAndListen() },
                        onRequestRuntimePermissions = { requestCorePermissions() },
                        onToggleWakeWord = { enabled -> toggleWakeWordService(enabled) },
                        onToggleMummyMode = { enabled -> toggleMummyMode(enabled) },
                        onToggleOverlay = { enabled -> toggleOverlayOrb(enabled) },
                        onOpenAiStudio = { app.orchestrator.openAiStudioKeyPage() },
                        onStartLiveVoice = { startLiveWithPermissions(withCamera = false) },
                        onStartLiveCamera = { startLiveWithPermissions(withCamera = true) },
                        onStartScreenShare = { requestScreenShareConsent() },
                        onStopScreenShare = { KrishnaScreenShareService.stop(this) },
                        onPickImageForVision = { prompt -> pickImageForVision(prompt) },
                        onPickContactToDial = { requestContactDialPicker() },
                        onExportDataJson = { shareExportedJson() },
                        onSignOut = {
                            app.voiceEngine.stopSpeaking()
                            app.authSync.signOut()
                        },
                        onSyncCloud = { syncCloudMemory() }
                    )
                }
            }
        }
    }

    private fun syncCloudMemory() {
        lifecycleScope.launch {
            app.authSync.syncAllWithCloud(app.localDb, profileId = FamilyMood.JARVIS.name)
                .onSuccess { app.refreshDbState() }
        }
    }

    private fun toggleOverlayOrb(enabled: Boolean) {
        if (!enabled) {
            app.settings.overlayEnabled = false
            com.krishna.ai.services.KrishnaOverlayService.stop(this)
            return
        }
        if (com.krishna.ai.device.HyperOsHelper.canDrawOverlays(this)) {
            app.settings.overlayEnabled = true
            com.krishna.ai.services.KrishnaOverlayService.start(this)
        } else {
            com.krishna.ai.device.HyperOsHelper.openOverlayPermission(this)
        }
    }

    private fun startLiveWithPermissions(withCamera: Boolean) {
        pendingLiveWithCamera = withCamera
        val need = buildList {
            if (ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                add(Manifest.permission.RECORD_AUDIO)
            }
            if (withCamera && ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                add(Manifest.permission.CAMERA)
            }
        }
        if (need.isEmpty()) {
            val hasLiveKey = app.settings.geminiApiKey.isNotBlank() || app.settings.backendUrl.isNotBlank()
            if (withCamera) app.liveSession.startCamera()
            if (hasLiveKey || !withCamera) {
                app.liveSession.startVoiceSession(enableCamera = withCamera)
            }
        } else {
            livePermissionLauncher.launch(need.toTypedArray())
        }
    }

    private fun requestScreenShareConsent() {
        val mpm = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        runCatching { screenCaptureLauncher.launch(mpm.createScreenCaptureIntent()) }
            .onFailure { KrishnaRuntimeState.setError("Screen capture unavailable: ${it.message}") }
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
            "live" -> startLiveWithPermissions(withCamera = false)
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

    private fun toggleMummyMode(enabled: Boolean) {
        app.settings.mummyModeEnabled = enabled
        app.voiceEngine.preferredVoiceGender = KrishnaRuntimeState.activeTrait.value.voicePref
        if (enabled) {
            MummyReminderWorker.schedule(this, app.settings.mummyReminderMinutes)
            KrishnaRuntimeState.addLog("CHECKIN", "Unified proactive check-ins ON", LogLevel.OK)
        } else {
            MummyReminderWorker.cancel(this)
            KrishnaRuntimeState.addLog("CHECKIN", "Unified proactive check-ins paused", LogLevel.INFO)
        }
    }

    private fun pickImageForVision(promptText: String) {
        pendingVisionPrompt = promptText.trim().ifEmpty {
            "Is image ya screenshot mein kya hai? Error ho to explain karo aur fix batao."
        }
        runCatching { imagePickerLauncher.launch("image/*") }
            .onFailure { KrishnaRuntimeState.setError("Image picker unavailable: ${it.message}") }
    }

    private fun encodeImageForVision(uri: Uri): Pair<String, String>? = runCatching {
        val rawBytes = contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
        val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size) ?: return null
        val maxSide = 1024
        val scale = minOf(maxSide.toFloat() / decoded.width, maxSide.toFloat() / decoded.height, 1f)
        val scaled = if (scale < 1f) {
            Bitmap.createScaledBitmap(
                decoded,
                (decoded.width * scale).toInt().coerceAtLeast(1),
                (decoded.height * scale).toInt().coerceAtLeast(1),
                true
            )
        } else decoded
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 78, out)
        val bytes = out.toByteArray()
        if (scaled !== decoded) scaled.recycle()
        decoded.recycle()
        if (bytes.size > 1_500_000) return null
        Base64.encodeToString(bytes, Base64.NO_WRAP) to "image/jpeg"
    }.getOrNull()

    private fun requestContactDialPicker() {
        val granted = ContextCompat.checkSelfPermission(
            this, Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) launchContactPicker()
        else contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
    }

    private fun launchContactPicker() {
        runCatching {
            val pickIntent = Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI)
            contactPickerLauncher.launch(pickIntent)
        }.onFailure {
            KrishnaRuntimeState.setError("Contacts app available nahi hai.")
        }
    }

    private fun shareExportedJson() {
        runCatching {
            val json = app.localDb.exportAllAsJson()
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "KRISHNA AI Data Export")
                putExtra(Intent.EXTRA_TEXT, json)
            }
            startActivity(Intent.createChooser(send, "Export KRISHNA AI Data"))
            KrishnaRuntimeState.addLog("EXPORT", "Data export chooser opened", LogLevel.OK)
        }.onFailure {
            KrishnaRuntimeState.setError("Export failed: ${it.message}")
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
                app.orchestrator.submitCommand(transcript, source = "voice")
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
