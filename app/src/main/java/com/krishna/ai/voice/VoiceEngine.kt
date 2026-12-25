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
    var speechRate: Float = 0.96f

    @Volatile
    var preferredVoiceName: String = ""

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
            engine.setPitch(pitchForCurrentMood())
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

    private fun pitchForCurrentMood(): Float = when (preferredVoiceGender) {
        com.krishna.ai.mummy.VoiceGenderPref.FEMALE -> 1.04f
        com.krishna.ai.mummy.VoiceGenderPref.MALE -> 0.96f
        com.krishna.ai.mummy.VoiceGenderPref.DEFAULT -> 1.00f
    }

    fun getAvailableIndianVoices(): List<Pair<String, String>> {
        val voices = runCatching { tts?.voices }.getOrNull().orEmpty()
        return voices
            .filter { v ->
                val loc = v.locale
                loc.language == "hi" || (loc.language == "en" && loc.country.equals("IN", ignoreCase = true))
            }
            .sortedByDescending { scoreVoice(it, preferredVoiceGender) }
            .take(8)
            .map { v ->
                val langLabel = if (v.locale.language == "hi") "Hindi" else "Indian EN"
                val netLabel = if (v.isNetworkConnectionRequired) "HD" else "Local"
                val tag = v.name.substringAfterLast("-").take(8)
                v.name to "$langLabel • $netLabel ($tag)"
            }
    }

    private fun scoreVoice(v: android.speech.tts.Voice, pref: com.krishna.ai.mummy.VoiceGenderPref): Int {
        val nm = v.name.lowercase()
        var score = 0
        if (v.locale.language == "hi" && v.locale.country.equals("IN", ignoreCase = true)) score += 40
        else if (v.locale.language == "hi") score += 30
        else if (v.locale.language == "en" && v.locale.country.equals("IN", ignoreCase = true)) score += 28
        if (v.quality >= android.speech.tts.Voice.QUALITY_VERY_HIGH) score += 25
        else if (v.quality >= android.speech.tts.Voice.QUALITY_HIGH) score += 16
        else if (v.quality >= android.speech.tts.Voice.QUALITY_NORMAL) score += 6
        if (nm.contains("network") || nm.contains("neural") || nm.contains("wavenet")) score += 12
        val isFemaleHint = listOf("female", "hic", "hie", "hia", "ene", "ena", "enc", "sfg").any { nm.contains(it) }
        val isMaleHint = (nm.contains("male") && !nm.contains("female")) || listOf("hid", "hif", "hib", "end", "enf").any { nm.contains(it) }
        when (pref) {
            com.krishna.ai.mummy.VoiceGenderPref.FEMALE -> if (isFemaleHint) score += 20
            com.krishna.ai.mummy.VoiceGenderPref.MALE -> if (isMaleHint) score += 20
            com.krishna.ai.mummy.VoiceGenderPref.DEFAULT -> if (isFemaleHint) score += 8
        }
        if (v.features?.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) == true) score -= 100
        return score
    }

    private fun selectPreferredVoice(engine: TextToSpeech) {
        val voices = runCatching { engine.voices }.getOrNull().orEmpty()
        if (preferredVoiceName.isNotBlank()) {
            voices.firstOrNull { it.name == preferredVoiceName }?.let { chosen ->
                engine.voice = chosen
                return
            }
        }
        val best = voices
            .filter { it.locale.language == "hi" || (it.locale.language == "en" && it.locale.country.equals("IN", ignoreCase = true)) }
            .maxByOrNull { scoreVoice(it, preferredVoiceGender) }
        if (best != null && scoreVoice(best, preferredVoiceGender) > 0) {
            engine.voice = best
            return
        }
        val hiIn = Locale("hi", "IN")
        val enIn = Locale("en", "IN")
        val res = engine.setLanguage(hiIn)
        if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
            engine.setLanguage(enIn)
        }
    }

    fun speak(text: String) {
        KrishnaRuntimeState.setReply(text)
        if (!ttsReady || KrishnaRuntimeState.isMuted.value) return
        val spoken = cleanTextForSpeech(text)
        if (spoken.isBlank()) return
        runCatching {
            val engine = tts ?: return
            selectPreferredVoice(engine)
            engine.setSpeechRate(speechRate.coerceIn(0.8f, 1.4f))
            engine.setPitch(pitchForCurrentMood())
            isSpeaking = true
            engine.speak(spoken, TextToSpeech.QUEUE_FLUSH, null, "krishna_${System.currentTimeMillis()}")
        }.onFailure {
            isSpeaking = false
        }
    }

    fun previewVoice(sampleText: String = "Hey Krishna! Awaaz ab pehle se kaafi smooth aur natural hai. Batao kya karna hai?") {
        if (!ttsReady) return
        runCatching {
            val engine = tts ?: return
            selectPreferredVoice(engine)
            engine.setSpeechRate(speechRate.coerceIn(0.8f, 1.4f))
            engine.setPitch(pitchForCurrentMood())
            engine.speak(cleanTextForSpeech(sampleText), TextToSpeech.QUEUE_FLUSH, null, "krishna_preview_${System.currentTimeMillis()}")
        }
    }

    fun stopSpeaking() {
        isSpeaking = false
        runCatching { tts?.stop() }
        if (KrishnaRuntimeState.agentStatus.value == AgentStatus.SPEAKING) {
            KrishnaRuntimeState.setStatus(AgentStatus.IDLE)
        }
    }

    companion object {
        fun cleanTextForSpeech(raw: String): String {
            return raw
                .replace(Regex("https?://\\S+"), "link")
                .replace(Regex("[`*_#~>•|]+"), " ")
                .replace(Regex("[\\uD83C-\\uDBFF\\uDC00-\\uDFFF]+"), " ")
                .replace(Regex("[\\u2600-\\u27BF]+"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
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
