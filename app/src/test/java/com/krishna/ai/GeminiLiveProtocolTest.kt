package com.krishna.ai

import com.krishna.ai.live.GeminiLiveProtocol
import com.krishna.ai.live.LiveServerEvent
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class GeminiLiveProtocolTest {

    @Test
    fun buildsValidSetupAudioVideoAndTextMessages() {
        val setup = JSONObject(GeminiLiveProtocol.buildSetupMessage(voiceName = "Kore", systemInstruction = "Be caring"))
        val inner = setup.getJSONObject("setup")
        assertEquals("models/gemini-3.8-live", inner.getString("model"))
        val gc = inner.getJSONObject("generationConfig")
        assertEquals("AUDIO", gc.getJSONArray("responseModalities").getString(0))
        assertEquals(
            "Kore",
            gc.getJSONObject("speechConfig").getJSONObject("voiceConfig").getJSONObject("prebuiltVoiceConfig").getString("voiceName")
        )
        assertTrue(inner.has("inputAudioTranscription"))
        assertTrue(inner.has("outputAudioTranscription"))

        val pcm = byteArrayOf(1, 2, 3, 4)
        val audioJson = JSONObject(GeminiLiveProtocol.buildAudioInputMessage(pcm))
        assertEquals("audio/pcm;rate=16000", audioJson.getJSONObject("realtimeInput").getJSONObject("audio").getString("mimeType"))

        val jpg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte())
        val videoJson = JSONObject(GeminiLiveProtocol.buildVideoFrameMessage(jpg))
        assertEquals("image/jpeg", videoJson.getJSONObject("realtimeInput").getJSONObject("video").getString("mimeType"))

        val endJson = JSONObject(GeminiLiveProtocol.buildAudioStreamEndMessage())
        assertTrue(endJson.getJSONObject("realtimeInput").getBoolean("audioStreamEnd"))
    }

    @Test
    fun parsesAudioChunksTranscriptsInterruptionAndTurnComplete() {
        val pcm = byteArrayOf(10, 20, 30, 40)
        val b64 = Base64.getEncoder().encodeToString(pcm)
        val serverJson = """
            {
              "serverContent": {
                "interrupted": true,
                "inputTranscription": { "text": "Meri screen dekho" },
                "outputTranscription": { "text": "Main dekh raha hoon" },
                "modelTurn": {
                  "parts": [
                    { "inlineData": { "mimeType": "audio/pcm;rate=24000", "data": "$b64" } }
                  ]
                },
                "turnComplete": true
              }
            }
        """.trimIndent()
        val events = GeminiLiveProtocol.parseServerMessage(serverJson)
        assertTrue(events.any { it is LiveServerEvent.Interrupted })
        assertTrue(events.any { it is LiveServerEvent.UserTranscript && it.text == "Meri screen dekho" })
        assertTrue(events.any { it is LiveServerEvent.ModelTranscript && it.text == "Main dekh raha hoon" })
        val audio = events.filterIsInstance<LiveServerEvent.AudioChunk>().first()
        assertArrayEquals(pcm, audio.pcm24kBytes)
        assertTrue(events.any { it is LiveServerEvent.TurnComplete })
    }

    @Test
    fun buildsDirectAndConstrainedEphemeralUrls() {
        assertTrue(GeminiLiveProtocol.buildDirectWsUrl("abc").contains("BidiGenerateContent?key=abc"))
        assertTrue(GeminiLiveProtocol.buildEphemeralWsUrl("tok").contains("BidiGenerateContentConstrained?access_token=tok"))
    }
}
