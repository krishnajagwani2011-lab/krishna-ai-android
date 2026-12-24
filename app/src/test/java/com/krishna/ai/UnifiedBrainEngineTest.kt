package com.krishna.ai

import com.krishna.ai.mummy.UnifiedBrainEngine
import com.krishna.ai.mummy.UnifiedTrait
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class UnifiedBrainEngineTest {

    @Test
    fun detectsTraitsAutomaticallyFromIntentAndTime() {
        assertEquals(UnifiedTrait.MUMMY, UnifiedBrainEngine.detectTrait("Aaj khana nahi khaya", hour24 = 14))
        assertEquals(UnifiedTrait.MUMMY, UnifiedBrainEngine.detectTrait("kuch random baat", hour24 = 23, sleepHour = 23))
        assertEquals(UnifiedTrait.PAPA, UnifiedBrainEngine.detectTrait("Mera budget aur savings plan banao", hour24 = 14))
        assertEquals(UnifiedTrait.SISTER, UnifiedBrainEngine.detectTrait("Yaar bore ho raha hoon joke sunao", hour24 = 14))
        assertEquals(UnifiedTrait.DOST, UnifiedBrainEngine.detectTrait("Chrome kholo aur battery check karo", hour24 = 23))
        assertEquals(UnifiedTrait.DOST, UnifiedBrainEngine.detectTrait("Hey kya haal hai", hour24 = 14))
    }

    @Test
    fun buildsRespectfulUnifiedSystemPromptWithSnoozeFirmness() {
        val calm = UnifiedBrainEngine.buildUnifiedSystemInstruction("MAX-JARVIS", UnifiedTrait.DOST, ignoredCheckIns = 0, studyPriority = true, hour24 = 14)
        val firm = UnifiedBrainEngine.buildUnifiedSystemInstruction("MAX-JARVIS", UnifiedTrait.MUMMY, ignoredCheckIns = 2, studyPriority = true, hour24 = 23)
        assertTrue(calm.contains("Never insult"))
        assertTrue(calm.contains("Do not pretend to know which app"))
        assertTrue(calm.contains("no mode buttons") || calm.contains("DO NOT mention mode buttons"))
        assertTrue(firm.contains("slightly firmer"))
        assertTrue(firm.contains("2 snoozed"))
    }

    @Test
    fun proactiveCheckInsVaryAndEscalateOnSnooze() {
        val (lateTrait, lateMsg) = UnifiedBrainEngine.pickProactiveMessage(hour24 = 23, sleepHour = 23, ignoredCheckIns = 1, random = Random(1))
        assertEquals(UnifiedTrait.MUMMY, lateTrait)
        assertTrue(lateMsg.contains("snooze"))

        val (mealTrait, mealMsg1) = UnifiedBrainEngine.pickProactiveMessage(hour24 = 13, ignoredCheckIns = 0, random = Random(1))
        val (_, mealMsg2) = UnifiedBrainEngine.pickProactiveMessage(hour24 = 13, ignoredCheckIns = 0, lastMessage = mealMsg1, random = Random(2))
        assertEquals(UnifiedTrait.MUMMY, mealTrait)
        assertNotEquals(mealMsg1, mealMsg2)

        val (papaTrait, papaMsg) = UnifiedBrainEngine.pickProactiveMessage(hour24 = 18, unfinishedTaskCount = 2, random = Random(1))
        assertEquals(UnifiedTrait.PAPA, papaTrait)
        assertTrue(papaMsg.contains("2 pending"))
    }
}
