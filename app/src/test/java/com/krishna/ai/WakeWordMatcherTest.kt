package com.krishna.ai

import com.krishna.ai.voice.WakeResult
import com.krishna.ai.voice.WakeWordMatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WakeWordMatcherTest {

    @Test
    fun detectsKrishnaAndHindiAndCustomWakeWord() {
        assertEquals(WakeResult.WakeOnly, WakeWordMatcher.match("Hey Krishna"))
        assertEquals(WakeResult.WakeOnly, WakeWordMatcher.match("कृष्णा"))
        assertEquals(WakeResult.WakeOnly, WakeWordMatcher.match("Hey Nova", customWakeWord = "nova"))
        assertEquals(WakeResult.WakeOnly, WakeWordMatcher.match("Hey Jarvis"))
    }

    @Test
    fun extractsOneBreathCommand() {
        val res = WakeWordMatcher.match("Hey Krishna Play Store par Telegram search karo")
        assertTrue(res is WakeResult.WakeWithCommand)
        assertEquals("Play Store par Telegram search karo", (res as WakeResult.WakeWithCommand).command)
    }

    @Test
    fun detectsSleepCommand() {
        assertEquals(WakeResult.SleepCommand, WakeWordMatcher.match("Hey Krishna band ho jao"))
        assertEquals(WakeResult.SleepCommand, WakeWordMatcher.match("Krishna sleep"))
    }

    @Test
    fun ignoresUnrelatedSpeech() {
        assertEquals(WakeResult.NoMatch, WakeWordMatcher.match("kya hal hai bhai"))
    }
}
