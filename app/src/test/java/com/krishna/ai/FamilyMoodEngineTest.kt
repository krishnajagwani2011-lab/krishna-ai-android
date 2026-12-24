package com.krishna.ai

import com.krishna.ai.mummy.FamilyMood
import com.krishna.ai.mummy.FamilyMoodEngine
import com.krishna.ai.mummy.MummyStrictnessLevel
import com.krishna.ai.mummy.MummyTopic
import com.krishna.ai.mummy.VoiceGenderPref
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class FamilyMoodEngineTest {

    @Test
    fun detectsMoodSwitchesFromNaturalVoiceCommands() {
        assertEquals(FamilyMood.MUMMY, FamilyMoodEngine.detectMoodSwitch("Mummy mode on karo"))
        assertEquals(FamilyMood.PAPA, FamilyMoodEngine.detectMoodSwitch("Papa ban jao"))
        assertEquals(FamilyMood.SISTER, FamilyMoodEngine.detectMoodSwitch("Didi mode"))
        assertEquals(FamilyMood.SISTER, FamilyMoodEngine.detectMoodSwitch("sister mood chalu karo"))
        assertEquals(FamilyMood.BROTHER, FamilyMoodEngine.detectMoodSwitch("bhai mode"))
        assertEquals(FamilyMood.FRIEND, FamilyMoodEngine.detectMoodSwitch("smart friend mode"))
        assertEquals(FamilyMood.UNIVERSAL, FamilyMoodEngine.detectMoodSwitch("universal mode"))
        assertEquals(FamilyMood.JARVIS, FamilyMoodEngine.detectMoodSwitch("Jarvis mode"))
        assertNull(FamilyMoodEngine.detectMoodSwitch("Chrome kholo"))
        assertNull(FamilyMoodEngine.detectMoodSwitch("YouTube search Android"))
    }

    @Test
    fun assignsAppropriateVoiceGenderAndAccentForEachMood() {
        assertEquals(VoiceGenderPref.FEMALE, FamilyMood.MUMMY.voicePref)
        assertEquals(VoiceGenderPref.FEMALE, FamilyMood.SISTER.voicePref)
        assertEquals(VoiceGenderPref.MALE, FamilyMood.PAPA.voicePref)
        assertEquals(VoiceGenderPref.MALE, FamilyMood.BROTHER.voicePref)
        assertEquals(VoiceGenderPref.DEFAULT, FamilyMood.JARVIS.voicePref)
        assertEquals("Kore", FamilyMood.MUMMY.liveVoiceName)
        assertEquals("Charon", FamilyMood.PAPA.liveVoiceName)
    }

    @Test
    fun generatesVariedRespectfulMessagesForAllFamilyMoods() {
        FamilyMood.entries.forEach { mood ->
            val first = FamilyMoodEngine.pickMessage(mood, MummyTopic.STUDY, MummyStrictnessLevel.STRICT, 2, "", Random(10))
            val second = FamilyMoodEngine.pickMessage(mood, MummyTopic.STUDY, MummyStrictnessLevel.STRICT, 2, first, Random(11))
            assertTrue(first.isNotBlank())
            assertNotEquals(first, second)

            val prompt = FamilyMoodEngine.buildSystemPersonalityInstruction(mood, MummyStrictnessLevel.EXTRA_STRICT, studyPriority = true)
            if (mood != FamilyMood.JARVIS) {
                assertTrue(prompt.contains("Never insult"))
                assertTrue(prompt.contains("Do not pretend to know which app"))
            }
        }
    }

    @Test
    fun stylesOfflineRepliesAndGreetingsByMood() {
        assertTrue(FamilyMoodEngine.styleOfflineReply(FamilyMood.PAPA, "RAM clean done").contains("बेटा"))
        assertTrue(FamilyMoodEngine.styleOfflineReply(FamilyMood.BROTHER, "RAM clean done").contains("भाई"))
        assertTrue(FamilyMoodEngine.styleOfflineReply(FamilyMood.SISTER, "RAM clean done").contains("हो गया"))
        assertEquals("RAM clean done", FamilyMoodEngine.styleOfflineReply(FamilyMood.JARVIS, "RAM clean done"))
    }
}
