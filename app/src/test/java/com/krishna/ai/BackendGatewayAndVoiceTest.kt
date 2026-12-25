package com.krishna.ai

import com.krishna.ai.ai.BackendGatewayProvider
import com.krishna.ai.automation.StealthCommandParser
import com.krishna.ai.voice.VoiceEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackendGatewayAndVoiceTest {

    @Test
    fun stealthParserIgnoresConversationalPhoneLockPhrases() {
        assertNull(StealthCommandParser.parse("agar me tumre bat na mana karu to open lock kar diya karo"))
        assertNull(StealthCommandParser.parse("bat na manu to phone lock kar diya karo"))
        assertNull(StealthCommandParser.parse("phone lock kar do"))
        assertNotNull(StealthCommandParser.parse("Instagram aur Free Fire hide kar do 2 baje tak"))
    }

    @Test
    fun voiceEngineStripsMarkdownUrlsAndEmojis() {
        val cleaned = VoiceEngine.cleanTextForSpeech("Hello **Krishna** `gemini-3.8-live` 🚀 https://example.com/a • done!")
        assertTrue(cleaned.contains("Hello Krishna"))
        assertTrue(cleaned.contains("gemini") && cleaned.contains("3.8") && cleaned.contains("live"))
        assertTrue(cleaned.contains("link done!"))
        assertTrue(!cleaned.contains("*") && !cleaned.contains("`") && !cleaned.contains("https://") && !cleaned.contains("•"))
    }

    @Test
    fun backendGatewayValidatesHttpsAndLoopbackOnly() {
        assertEquals("https://api.example.com", BackendGatewayProvider.validateBaseUrl("https://api.example.com/"))
        assertEquals("http://127.0.0.1:8080", BackendGatewayProvider.validateBaseUrl("http://127.0.0.1:8080/"))
        assertEquals("http://10.0.2.2:8080", BackendGatewayProvider.validateBaseUrl("http://10.0.2.2:8080"))
        assertNull(BackendGatewayProvider.validateBaseUrl("http://evil.example.com"))
        assertNull(BackendGatewayProvider.validateBaseUrl("ftp://example.com"))
        assertTrue(BackendGatewayProvider.formatHttpError(401, "").contains("Bearer Token"))
        assertTrue(BackendGatewayProvider.formatHttpError(429, "").contains("Rate limit"))
    }
}
