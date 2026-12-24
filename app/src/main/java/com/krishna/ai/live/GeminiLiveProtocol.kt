package com.krishna.ai.live

import org.json.JSONArray
import org.json.JSONObject
import java.util.Base64

sealed class LiveServerEvent {
    data object SetupComplete : LiveServerEvent()
    data class AudioChunk(val pcm24kBytes: ByteArray) : LiveServerEvent()
    data class UserTranscript(val text: String) : LiveServerEvent()
    data class ModelTranscript(val text: String) : LiveServerEvent()
    data object Interrupted : LiveServerEvent()
    data object TurnComplete : LiveServerEvent()
    data class GoAway(val timeLeft: String) : LiveServerEvent()
    data class Error(val message: String) : LiveServerEvent()
}

/**
 * Pure Kotlin builder/parser for the official 2026 Gemini Live API (`models/gemini-3.8-live`)
 * BidiGenerateContent JSON WebSocket protocol. Zero Android dependencies for easy JUnit testing.
 */
object GeminiLiveProtocol {
    const val DEFAULT_LIVE_MODEL = "gemini-3.8-live"

    fun buildDirectWsUrl(apiKey: String): String =
        "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent?key=${apiKey.trim()}"

    fun buildEphemeralWsUrl(ephemeralToken: String): String =
        "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContentConstrained?access_token=${ephemeralToken.trim()}"

    fun buildSetupMessage(
        model: String = DEFAULT_LIVE_MODEL,
        voiceName: String = "Fenrir",
        systemInstruction: String
    ): String {
        val modelPath = if (model.startsWith("models/")) model else "models/$model"
        return JSONObject().put(
            "setup",
            JSONObject().apply {
                put("model", modelPath)
                put("generationConfig", JSONObject().apply {
                    put("responseModalities", JSONArray().put("AUDIO"))
                    put(
                        "speechConfig",
                        JSONObject().put(
                            "voiceConfig",
                            JSONObject().put(
                                "prebuiltVoiceConfig",
                                JSONObject().put("voiceName", voiceName)
                            )
                        )
                    )
                })
                put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemInstruction))))
                put("inputAudioTranscription", JSONObject())
                put("outputAudioTranscription", JSONObject())
            }
        ).toString()
    }

    fun buildAudioInputMessage(pcm16kBytes: ByteArray): String {
        val b64 = Base64.getEncoder().encodeToString(pcm16kBytes)
        return JSONObject().put(
            "realtimeInput",
            JSONObject().put(
                "audio",
                JSONObject()
                    .put("data", b64)
                    .put("mimeType", "audio/pcm;rate=16000")
            )
        ).toString()
    }

    fun buildVideoFrameMessage(jpegBytes: ByteArray): String {
        val b64 = Base64.getEncoder().encodeToString(jpegBytes)
        return JSONObject().put(
            "realtimeInput",
            JSONObject().put(
                "video",
                JSONObject()
                    .put("data", b64)
                    .put("mimeType", "image/jpeg")
            )
        ).toString()
    }

    fun buildTextInputMessage(text: String): String =
        JSONObject().put("realtimeInput", JSONObject().put("text", text)).toString()

    fun buildAudioStreamEndMessage(): String =
        JSONObject().put("realtimeInput", JSONObject().put("audioStreamEnd", true)).toString()

    fun parseServerMessage(rawJson: String): List<LiveServerEvent> = runCatching {
        val root = JSONObject(rawJson)
        val events = mutableListOf<LiveServerEvent>()

        if (root.has("setupComplete")) events += LiveServerEvent.SetupComplete
        if (root.has("goAway")) {
            val tl = root.optJSONObject("goAway")?.optString("timeLeft").orEmpty()
            events += LiveServerEvent.GoAway(tl)
        }
        root.optJSONObject("error")?.let { err ->
            events += LiveServerEvent.Error(err.optString("message", "Live API error"))
        }
        root.optJSONObject("serverContent")?.let { sc ->
            if (sc.optBoolean("interrupted", false)) {
                events += LiveServerEvent.Interrupted
            }
            sc.optJSONObject("inputTranscription")?.optString("text")?.takeIf { it.isNotBlank() }?.let {
                events += LiveServerEvent.UserTranscript(it)
            }
            sc.optJSONObject("outputTranscription")?.optString("text")?.takeIf { it.isNotBlank() }?.let {
                events += LiveServerEvent.ModelTranscript(it)
            }
            sc.optJSONObject("modelTurn")?.optJSONArray("parts")?.let { parts ->
                for (i in 0 until parts.length()) {
                    val part = parts.optJSONObject(i) ?: continue
                    val inline = part.optJSONObject("inlineData") ?: continue
                    val mime = inline.optString("mimeType", "")
                    val b64 = inline.optString("data", "")
                    if (b64.isNotEmpty() && (mime.isEmpty() || mime.startsWith("audio/"))) {
                        val bytes = Base64.getDecoder().decode(b64)
                        events += LiveServerEvent.AudioChunk(bytes)
                    }
                }
            }
            if (sc.optBoolean("turnComplete", false)) {
                events += LiveServerEvent.TurnComplete
            }
        }
        events
    }.getOrElse { listOf(LiveServerEvent.Error("Invalid Live JSON: ${it.message}")) }
}
