package com.krishna.ai

import com.krishna.ai.mummy.MummyModeEngine
import com.krishna.ai.mummy.MummyStrictnessLevel
import com.krishna.ai.mummy.MummyTopic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class MummyModeEngineTest {

    @Test
    fun handlesQuietHoursWraparoundAndSameDay() {
        assertTrue(MummyModeEngine.isWithinQuietHours(hour24 = 23, startHour = 23, endHour = 7))
        assertTrue(MummyModeEngine.isWithinQuietHours(hour24 = 2, startHour = 23, endHour = 7))
        assertFalse(MummyModeEngine.isWithinQuietHours(hour24 = 7, startHour = 23, endHour = 7))
        assertFalse(MummyModeEngine.isWithinQuietHours(hour24 = 15, startHour = 23, endHour = 7))
        assertTrue(MummyModeEngine.isWithinQuietHours(hour24 = 14, startHour = 13, endHour = 15))
        assertFalse(MummyModeEngine.isWithinQuietHours(hour24 = 10, startHour = 10, endHour = 10))
    }

    @Test
    fun suggestsTopicsBasedOnTimeAndPendingTasks() {
        assertEquals(
            MummyTopic.SLEEP,
            MummyModeEngine.suggestTopicForCurrentTime(hour24 = 23, sleepHour = 23, waterEnabled = true, studyPriority = true, unfinishedTaskCount = 0)
        )
        assertEquals(
            MummyTopic.DISTRACTION,
            MummyModeEngine.suggestTopicForCurrentTime(hour24 = 16, sleepHour = 23, waterEnabled = true, studyPriority = true, unfinishedTaskCount = 3)
        )
        assertEquals(
            MummyTopic.WATER,
            MummyModeEngine.suggestTopicForCurrentTime(hour24 = 14, sleepHour = 23, waterEnabled = true, studyPriority = true, unfinishedTaskCount = 0)
        )
        assertEquals(
            MummyTopic.STUDY,
            MummyModeEngine.suggestTopicForCurrentTime(hour24 = 15, sleepHour = 23, waterEnabled = true, studyPriority = true, unfinishedTaskCount = 1)
        )
    }

    @Test
    fun picksVariedNonRepeatingMessagesAndIncludesPendingCount() {
        val first = MummyModeEngine.pickMessage(MummyTopic.STUDY, MummyStrictnessLevel.STRICT, 0, "", Random(1))
        val second = MummyModeEngine.pickMessage(MummyTopic.STUDY, MummyStrictnessLevel.STRICT, 0, first, Random(2))
        assertNotEquals(first, second)

        val withCount = MummyModeEngine.pickMessage(MummyTopic.STUDY, MummyStrictnessLevel.CARING, 2, "", Random(3))
        assertTrue(withCount.contains("2"))
    }

    @Test
    fun buildsRespectfulNonShamingSystemInstructionsForAllLevels() {
        MummyStrictnessLevel.entries.forEach { lvl ->
            val instruction = MummyModeEngine.buildSystemPersonalityInstruction(lvl, studyPriority = true)
            assertTrue(instruction.contains(lvl.label))
            assertTrue(instruction.contains("Never insult"))
            assertTrue(instruction.contains("Do not pretend to know which app"))
        }
    }
}
