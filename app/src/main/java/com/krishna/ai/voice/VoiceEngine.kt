package com.krishna.ai.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.krishna.ai.core.AgentStatus
import com.krishna.ai.core.KrishnaRuntimeState
import com.krishna.ai.core.LogLevel
import java.util.Locale

class VoiceEngine(private val context: Context) : TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var speechRecognizer: SpeechRecognizer? = null

    @Volatile
    var speechRate: Float = 1.02f

    @Volatile
    var preferredVoiceGender: com.krishna.ai.mummy.VoiceGenderPref = com.krishna.ai.mummy.VoiceGenderPref.DEFAULT

    var preferFemaleIndianVoice: Boolean
        get() = preferredVoiceGender == com.krishna.ai.mummy.VoiceGenderPref.FEMALE
        set(value) {
            preferredVoiceGender = if (value) com.krishna.ai.mummy.VoiceGenderPref.FEMALE else com.krishna.ai.mummy.VoiceGenderPref.DEFAULT
        }

    @Volatile
    var isSpeaking: Boolean = false
        private set

    init {
        runCatching {
            tts = TextToSpeech(context.applicationContext, this)
        }.onFailure {
            ttsReady = false
            KrishnaRuntimeState.addLog("TTS", "Voice engine unavailable on this ROM", LogLevel.WARN)
        }
    }

    override fun onInit(status: Int) {
        if (status != TextToSpeech.SUCCESS) {
            ttsReady = false
            return
        }
        runCatching {
            val engine = tts ?: return
            selectPreferredVoice(engine)
            engine.setSpeechRate(speechRate.coerceIn(0.8f, 1.4f))
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    isSpeaking = true
                    if (KrishnaRuntimeState.agentStatus.value == AgentStatus.IDLE) {
                        KrishnaRuntimeState.setStatus(AgentStatus.SPEAKING)
                    }
                }
                override fun onDone(utteranceId: String?) {
                    isSpeaking = false
                    if (KrishnaRuntimeState.agentStatus.value == AgentStatus.SPEAKING) {
                        KrishnaRuntimeState.setStatus(AgentStatus.IDLE)
                    }
                }
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    isSpeaking = false
                    if (KrishnaRuntimeState.agentStatus.value == AgentStatus.SPEAKING) {
                        KrishnaRuntimeState.setStatus(AgentStatus.IDLE)
                    }
                }
            })
            ttsReady = true
        }.onFailure {
            ttsReady = false
        }
    }

    private fun selectPreferredVoice(engine: TextToSpeech) {
        val hiIn = Locale("hi", "IN")
        val enIn = Locale("en", "IN")
        val voices = runCatching { engine.voices }.getOrNull().orEmpty()
        when (preferredVoiceGender) {
            com.krishna.ai.mummy.VoiceGenderPref.FEMALE -> {
                val femaleHi = voices.firstOrNull { v ->
                    val nm = v.name.lowercase()
                    v.locale.language == "hi" && (nm.contains("female") || nm.contains("hic") || nm.contains("hie") || nm.contains("hia"))
                }
                if (femaleHi != null) {
                    engine.voice = femaleHi
                    return
                }
            }
            com.krishna.ai.mummy.VoiceGenderPref.MALE -> {
                val maleHi = voices.firstOrNull { v ->
                    val nm = v.name.lowercase()
                    v.locale.language == "hi" && (nm.contains("male") && !nm.contains("female") || nm.contains("hid") || nm.contains("hif") || nm.contains("hib"))
                }
                if (maleHi != null) {
                    engine.voice = maleHi
                    return
                }
            }
            com.krishna.ai.mummy.VoiceGenderPref.DEFAULT -> Unit
        }
        val res = engine.setLanguage(hiIn)
        if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
            engine.setLanguage(enIn)
        }
    }

    fun speak(text: String) {
        KrishnaRuntimeState.setReply(text)
        if (!ttsReady || KrishnaRuntimeState.isMuted.value) return
        runCatching {
            val engine = tts ?: return
            selectPreferredVoice(engine)
            engine.setSpeechRate(speechRate.coerceIn(0.8f, 1.4f))
            isSpeaking = true
            engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "krishna_${System.currentTimeMillis()}")
        }.onFailure {
            isSpeaking = false
        }
    }

    fun stopSpeaking() {
        isSpeaking = false
        runCatching { tts?.stop() }
        if (KrishnaRuntimeState.agentStatus.value == AgentStatus.SPEAKING) {
            KrishnaRuntimeState.setStatus(AgentStatus.IDLE)
        }
    }

    fun startListening(
        onResult: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        val available = runCatching { SpeechRecognizer.isRecognitionAvailable(context) }.getOrDefault(false)
        if (!available) {
            onError("Is phone par Speech Recognition available nahi hai. Kripya type kijiye.")
            return
        }

        stopSpeaking()
        stopListening()
        runCatching {
            val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
            speechRecognizer = recognizer

            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    KrishnaRuntimeState.addLog("MIC", "Sun raha hoon Sir...", LogLevel.INFO)
                }
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onError(error: Int) {
                    val msg = when (error) {
                        SpeechRecognizer.ERROR_AUDIO -> "Audio recording error."
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Mic permission dijiye Sir."
                        SpeechRecognizer.ERROR_NO_MATCH -> "Awaaz samajh nahi aayi. Dobara boliye."
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Koi awaaz nahi mili."
                        SpeechRecognizer.ERROR_NETWORK -> "Voice recognition ke liye internet chahiye."
                        else -> "Voice input error ($error)."
                    }
                    onError(msg)
                }
                override fun onResults(results: Bundle?) {
                    val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim().orEmpty()
                    if (text.isNotEmpty()) onResult(text) else onError("Command sunai nahi diya.")
                }
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
            }
            recognizer.startListening(intent)
        }.onFailure {
            onError("Mic start nahi ho paya: ${it.message ?: "Retry kijiye."}")
        }
    }

    fun stopListening() {
        runCatching {
            speechRecognizer?.stopListening()
            speechRecognizer?.destroy()
        }
        speechRecognizer = null
    }

    fun shutdown() {
        stopListening()
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
        ttsReady = false
    }
}
