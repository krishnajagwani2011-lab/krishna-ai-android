package com.krishna.ai.live

import android.content.Context
import android.graphics.SurfaceTexture
import com.krishna.ai.core.AiProviderType
import com.krishna.ai.core.KrishnaRuntimeState
import com.krishna.ai.core.LogLevel
import com.krishna.ai.data.KrishnaLocalDb
import com.krishna.ai.data.SecureSettingsStore
import com.krishna.ai.mummy.FamilyMoodEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

enum class LiveConnState(val label: String) {
    IDLE("Ready"),
    CONNECTING("Connecting..."),
    LIVE("LIVE"),
    SPEAKING("AI Speaking"),
    ERROR("Error")
}

data class LiveTranscriptItem(val role: String, val text: String, val tsMs: Long = System.currentTimeMillis())

/**
 * Coordinates Gemini Live (`gemini-3.8-live`) bidirectional WebSocket audio + visual frame streaming,
 * ephemeral token provisioning via Backend Gateway (or local BYOK fallback), profile-isolated memory,
 * Camera2 preview, MediaProjection screen frames, live session timer, and instant barge-in interruption.
 */
class LiveSessionManager(
    private val context: Context,
    private val settings: SecureSettingsStore,
    private val localDb: KrishnaLocalDb
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var wsClient: SimpleWebSocketClient? = null
    private var audioEngine: LiveAudioEngine? = null
    private val cameraController = LiveCameraController(
        context = context,
        onJpegFrame = { bytes -> sendVisualFrame(bytes, "camera") },
        onError = { err -> _errorText.value = err }
    )
    private var timerJob: Job? = null
    private var activeSurfaceTexture: SurfaceTexture? = null

    private val _connState = MutableStateFlow(LiveConnState.IDLE)
    val connState: StateFlow<LiveConnState> = _connState.asStateFlow()

    private val _micMuted = MutableStateFlow(false)
    val micMuted: StateFlow<Boolean> = _micMuted.asStateFlow()

    private val _cameraActive = MutableStateFlow(false)
    val cameraActive: StateFlow<Boolean> = _cameraActive.asStateFlow()

    val isFrontCamera: StateFlow<Boolean> = cameraController.isFrontFacing

    private val _screenActive = MutableStateFlow(false)
    val screenActive: StateFlow<Boolean> = _screenActive.asStateFlow()

    private val _micLevel = MutableStateFlow(0f)
    val micLevel: StateFlow<Float> = _micLevel.asStateFlow()

    private val _elapsedSec = MutableStateFlow(0L)
    val elapsedSec: StateFlow<Long> = _elapsedSec.asStateFlow()

    private val _framesSent = MutableStateFlow(0)
    val framesSent: StateFlow<Int> = _framesSent.asStateFlow()

    private val _errorText = MutableStateFlow<String?>(null)
    val errorText: StateFlow<String?> = _errorText.asStateFlow()

    private val _transcripts = MutableStateFlow<List<LiveTranscriptItem>>(emptyList())
    val transcripts: StateFlow<List<LiveTranscriptItem>> = _transcripts.asStateFlow()

    fun startVoiceSession(enableCamera: Boolean = false) {
        _errorText.value = null
        if (_connState.value == LiveConnState.LIVE || _connState.value == LiveConnState.CONNECTING) {
            if (enableCamera && !_cameraActive.value) activeSurfaceTexture?.let { startCamera(it) }
            return
        }
        _connState.value = LiveConnState.CONNECTING
        _transcripts.value = emptyList()
        _framesSent.value = 0

        scope.launch {
            val wsUrl = resolveWebSocketUrl().getOrElse { err ->
                _connState.value = LiveConnState.ERROR
                _errorText.value = err.message
                return@launch
            }

            val activeTrait = com.krishna.ai.mummy.UnifiedBrainEngine.detectTrait(
                command = "",
                sleepHour = if (settings.mummySleepReminders) settings.mummySleepHour else 99,
                ignoredCheckIns = settings.ignoredCheckIns
            )
            KrishnaRuntimeState.setActiveTrait(activeTrait)
            val memories = localDb.getMemories(profileId = com.krishna.ai.mummy.FamilyMood.JARVIS.name).take(10)
                .joinToString("\n") { "- ${it.key}: ${it.value}" }
            val systemText = buildString {
                append(
                    com.krishna.ai.mummy.UnifiedBrainEngine.buildUnifiedSystemInstruction(
                        assistantName = settings.assistantName,
                        activeTrait = activeTrait,
                        ignoredCheckIns = settings.ignoredCheckIns,
                        studyPriority = settings.mummyStudyPriority
                    )
                )
                append("\nLIVE MULTIMODAL MODE: Speak naturally and concisely in Hindi, English, or Hinglish matching the user.")
                append("\nVisual frames (camera or screen) arrive at <= 1 FPS as JPEG images. Never invent details you cannot actually see.")
                if (memories.isNotBlank()) append("\nUSER-APPROVED MEMORIES:\n$memories")
            }

            val engine = LiveAudioEngine(
                onMicChunk = { pcm ->
                    wsClient?.sendText(GeminiLiveProtocol.buildAudioInputMessage(pcm))
                },
                onMicLevel = { lvl -> _micLevel.value = lvl },
                onLocalBargeIn = { interruptAi() }
            )
            audioEngine = engine

            val client = SimpleWebSocketClient(
                onOpen = {
                    val setup = GeminiLiveProtocol.buildSetupMessage(
                        model = GeminiLiveProtocol.DEFAULT_LIVE_MODEL,
                        voiceName = activeTrait.liveVoiceName,
                        systemInstruction = systemText
                    )
                    wsClient?.sendText(setup)
                },
                onTextMessage = { raw -> handleServerPayload(raw) },
                onClosed = { _, reason ->
                    if (_connState.value != LiveConnState.IDLE) {
                        stopSessionInternal(clearTranscript = false)
                        KrishnaRuntimeState.addLog("LIVE", "Session closed ($reason)", LogLevel.INFO)
                    }
                },
                onError = { err ->
                    _errorText.value = "Live connection error: ${err.message ?: "check internet/API key"}"
                    _connState.value = LiveConnState.ERROR
                }
            )
            wsClient = client

            runCatching {
                client.connect(wsUrl)
                engine.start().getOrThrow()
                _micMuted.value = false
                _connState.value = LiveConnState.LIVE
                startTimer()
                if (enableCamera) activeSurfaceTexture?.let { startCamera(it) }
                KrishnaRuntimeState.addLog("LIVE", "Gemini Live (${activeTrait.label} • ${activeTrait.liveVoiceName}) active", LogLevel.OK)
            }.onFailure { err ->
                _errorText.value = err.message ?: "Could not start Live session."
                stopSessionInternal(clearTranscript = false)
                _connState.value = LiveConnState.ERROR
            }
        }
    }

    private fun handleServerPayload(raw: String) {
        GeminiLiveProtocol.parseServerMessage(raw).forEach { ev ->
            when (ev) {
                LiveServerEvent.SetupComplete -> {
                    _connState.value = LiveConnState.LIVE
                }
                is LiveServerEvent.AudioChunk -> {
                    _connState.value = LiveConnState.SPEAKING
                    audioEngine?.setAiSpeaking(true)
                    audioEngine?.playPcm24k(ev.pcm24kBytes)
                }
                is LiveServerEvent.UserTranscript -> {
                    _transcripts.update { (it + LiveTranscriptItem("You", ev.text)).takeLast(40) }
                }
                is LiveServerEvent.ModelTranscript -> {
                    _transcripts.update { (it + LiveTranscriptItem(settings.assistantName, ev.text)).takeLast(40) }
                }
                LiveServerEvent.Interrupted -> {
                    audioEngine?.flushPlayback()
                    _connState.value = LiveConnState.LIVE
                }
                LiveServerEvent.TurnComplete -> {
                    audioEngine?.setAiSpeaking(false)
                    if (_connState.value == LiveConnState.SPEAKING) _connState.value = LiveConnState.LIVE
                }
                is LiveServerEvent.GoAway -> {
                    KrishnaRuntimeState.addLog("LIVE", "Server rotating session (${ev.timeLeft})", LogLevel.WARN)
                }
                is LiveServerEvent.Error -> {
                    _errorText.value = ev.message
                    KrishnaRuntimeState.addLog("LIVE", ev.message, LogLevel.WARN)
                }
            }
        }
    }

    fun sendVisualFrame(jpegBytes: ByteArray, source: String) {
        val ws = wsClient ?: return
        if (!ws.isOpen || jpegBytes.isEmpty()) return
        scope.launch {
            val ok = ws.sendText(GeminiLiveProtocol.buildVideoFrameMessage(jpegBytes))
            if (ok) _framesSent.update { it + 1 }
        }
    }

    fun sendLiveText(text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        _transcripts.update { (it + LiveTranscriptItem("You", clean)).takeLast(40) }
        scope.launch {
            val ok = wsClient?.sendText(GeminiLiveProtocol.buildTextInputMessage(clean)) == true
            if (!ok) _errorText.value = "Start a Live session first to send text."
        }
    }

    fun toggleMicMute() {
        val next = !_micMuted.value
        _micMuted.value = next
        audioEngine?.setMuted(next)
        if (next) scope.launch { wsClient?.sendText(GeminiLiveProtocol.buildAudioStreamEndMessage()) }
    }

    fun interruptAi() {
        audioEngine?.flushPlayback()
        if (_connState.value == LiveConnState.SPEAKING) _connState.value = LiveConnState.LIVE
    }

    fun attachCameraTexture(texture: SurfaceTexture?) {
        activeSurfaceTexture = texture
        if (texture != null && _cameraActive.value) {
            cameraController.start(texture)
        }
    }

    fun startCamera(texture: SurfaceTexture? = activeSurfaceTexture) {
        activeSurfaceTexture = texture
        if (texture == null) {
            _cameraActive.value = true
            return
        }
        cameraController.start(texture)
        _cameraActive.value = true
    }

    fun stopCamera() {
        cameraController.stop()
        _cameraActive.value = false
    }

    fun flipCamera() {
        cameraController.flipCamera(activeSurfaceTexture)
    }

    fun setScreenSharingActive(active: Boolean) {
        _screenActive.value = active
        if (active && _connState.value != LiveConnState.LIVE && _connState.value != LiveConnState.SPEAKING) {
            _errorText.value = "Screen capture ON hai — AI ko frame bhejne ke liye pehle LIVE VOICE dabao."
        }
    }

    fun endSession() {
        stopSessionInternal(clearTranscript = false)
        _connState.value = LiveConnState.IDLE
        _errorText.value = null
    }

    private fun stopSessionInternal(clearTranscript: Boolean) {
        timerJob?.cancel()
        timerJob = null
        cameraController.stop()
        _cameraActive.value = false
        KrishnaScreenShareService.stop(context)
        _screenActive.value = false
        audioEngine?.stop()
        audioEngine = null
        wsClient?.close(1000, "ended")
        wsClient = null
        _micLevel.value = 0f
        _elapsedSec.value = 0L
        if (clearTranscript) _transcripts.value = emptyList()
    }

    private fun startTimer() {
        timerJob?.cancel()
        _elapsedSec.value = 0L
        timerJob = scope.launch {
            while (wsClient?.isOpen == true) {
                delay(1000)
                _elapsedSec.update { it + 1 }
            }
        }
    }

    private fun resolveWebSocketUrl(): Result<String> = runCatching {
        if (settings.aiProviderType == AiProviderType.BACKEND_GATEWAY && settings.backendUrl.isNotBlank()) {
            val base = settings.backendUrl.trim().trimEnd('/')
            val conn = (URL("$base/v1/live-token").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 8_000
                readTimeout = 10_000
                setRequestProperty("Content-Type", "application/json")
                if (settings.backendToken.isNotBlank()) {
                    setRequestProperty("Authorization", "Bearer ${settings.backendToken.trim()}")
                }
            }
            try {
                conn.outputStream.use { it.write("{}".toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                val raw = (if (code in 200..299) conn.inputStream else conn.errorStream)
                    ?.let { BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { r -> r.readText() } }.orEmpty()
                if (code !in 200..299) error("Backend live token HTTP $code: ${raw.take(120)}")
                val tok = JSONObject(raw).getString("token")
                return@runCatching GeminiLiveProtocol.buildEphemeralWsUrl(tok)
            } finally {
                conn.disconnect()
            }
        }
        if (settings.geminiApiKey.isNotBlank()) {
            return@runCatching GeminiLiveProtocol.buildDirectWsUrl(settings.geminiApiKey)
        }
        error("Live Mode ke liye More → Settings mein Gemini API Key ya Backend Gateway URL daalein.")
    }
}
