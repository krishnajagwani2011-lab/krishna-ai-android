package com.krishna.ai

import com.krishna.ai.desktop.DesktopAgentClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopAgentClientTest {

    private val client = DesktopAgentClient()

    @Test
    fun parsesValidPairingJsonAndRejectsUnsafeUrlsOrShortTokens() {
        val valid = """{"url":"http://127.0.0.1:8787/","token":"secret-token-12345","deviceName":"WIN11-PC"}"""
        val cfg = client.parsePairingJson(valid)
        assertNotNull(cfg)
        assertEquals("http://127.0.0.1:8787", cfg?.url)
        assertEquals("WIN11-PC", cfg?.deviceName)

        assertNull(client.parsePairingJson("""{"url":"http://192.168.1.5:8787","token":"secret-token-12345"}"""))
        assertNull(client.parsePairingJson("""{"url":"https://pc.example.com","token":"short"}"""))
        assertNull(client.parsePairingJson("not-json"))
    }

    @Test
    fun enforcesHttpsOrLoopbackUrlsOnly() {
        assertTrue(client.isSafeAgentUrl("https://my-pc.tailnet.ts.net"))
        assertTrue(client.isSafeAgentUrl("http://127.0.0.1:8787"))
        assertTrue(client.isSafeAgentUrl("http://localhost:8787"))
        assertFalse(client.isSafeAgentUrl("http://example.com:8787"))
        assertFalse(client.isSafeAgentUrl("javascript:alert(1)"))
    }
}
