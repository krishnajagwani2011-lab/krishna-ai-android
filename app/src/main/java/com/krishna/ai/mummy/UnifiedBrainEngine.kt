package com.krishna.ai.mummy

import java.util.Calendar
import kotlin.random.Random

/**
 * Automatic internal trait blended by the single unified brain (no manual mode buttons).
 */
enum class UnifiedTrait(
    val label: String,
    val accentHex: Long,
    val voicePref: VoiceGenderPref,
    val liveVoiceName: String,
    val shortHint: String
) {
    DOST(
        label = "Dost",
        accentHex = 0xFF22D3EEL,
        voicePref = VoiceGenderPref.DEFAULT,
        liveVoiceName = "Puck",
        shortHint = "Casual Hinglish best friend & fast phone helper"
    ),
    MUMMY(
        label = "Mummy Care",
        accentHex = 0xFFF59E0BL,
        voicePref = VoiceGenderPref.FEMALE,
        liveVoiceName = "Kore",
        shortHint = "Loving, caring & firm health/food/water/sleep/study check-ins"
    ),
    PAPA(
        label = "Papa Guide",
        accentHex = 0xFF38BDF8L,
        voicePref = VoiceGenderPref.MALE,
        liveVoiceName = "Charon",
        shortHint = "Calm, practical discipline, goals, time & savings advice"
    ),
    SISTER(
        label = "Sister Vibe",
        accentHex = 0xFFFB7185L,
        voicePref = VoiceGenderPref.FEMALE,
        liveVoiceName = "Aoede",
        shortHint = "Playful, witty & supportive banter and quick organizing tips"
    )
}

/**
 * Strict Unified Single-Brain AI personality that seamlessly blends Mummy, Papa, Sister,
 * and Dost traits automatically from conversation intent, time of day, and snoozed check-ins.
 */
object UnifiedBrainEngine {

    private val mummyKeywords = listOf(
        "khana", "food", "lunch", "dinner", "breakfast", "nashta", "paani", "pani", "water",
        "neend", "sleep", "so jau", "so ja", "padhai", "study", "homework", "thak", "tired",
        "health", "dawai", "medicine", "bukhar", "sar dard", "headache", "bhook", "hungry",
        "subah", "raat", "late night"
    )

    private val papaKeywords = listOf(
        "goal", "goals", "discipline", "saving", "savings", "paisa", "paise", "money", "budget",
        "kharcha", "expense", "time management", "schedule", "timetable", "career", "future",
        "exam", "boards", "interview", "plan", "planning", "productive", "productivity",
        "pending task", "deadline", "focus", "serious", "decision", "risk"
    )

    private val sisterKeywords = listOf(
        "joke", "jokes", "bore", "bored", "meme", "memes", "funny", "hasao", "mazaak",
        "roast", "chai", "coffee", "movie", "song", "music", "outfit", "mess", "clean room",
        "organize", "lazy", "procrastinat", "chill"
    )

    private val actionKeywords = listOf(
        "open", "kholo", "khol", "launch", "battery", "ram", "storage", "temp", "heat",
        "wifi", "wi-fi", "bluetooth", "chrome", "youtube", "maps", "play store", "calculator",
        "whatsapp", "message", "call", "alarm", "calendar", "screen time", "pc ", "notification"
    )

    fun detectTrait(
        command: String,
        hour24: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY),
        sleepHour: Int = 23,
        ignoredCheckIns: Int = 0
    ): UnifiedTrait {
        val lower = command.lowercase().trim()
        if (lower.isNotEmpty() && actionKeywords.any { lower.contains(it) }) {
            return UnifiedTrait.DOST
        }
        if (mummyKeywords.any { lower.contains(it) }) return UnifiedTrait.MUMMY
        if (papaKeywords.any { lower.contains(it) }) return UnifiedTrait.PAPA
        if (sisterKeywords.any { lower.contains(it) }) return UnifiedTrait.SISTER
        // Late-night or repeated snoozed check-ins gently bring out Mummy Care on casual chats
        val isLateNight = hour24 >= sleepHour || hour24 < 5
        if (isLateNight || (lower.isEmpty() && ignoredCheckIns >= 2)) {
            return UnifiedTrait.MUMMY
        }
        return UnifiedTrait.DOST
    }

    fun pickProactiveMessage(
        hour24: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY),
        sleepHour: Int = 23,
        ignoredCheckIns: Int = 0,
        unfinishedTaskCount: Int = 0,
        waterEnabled: Boolean = true,
        studyPriority: Boolean = true,
        lastMessage: String = "",
        random: Random = Random.Default
    ): Pair<UnifiedTrait, String> {
        val level = when {
            ignoredCheckIns >= 2 -> MummyStrictnessLevel.EXTRA_STRICT
            ignoredCheckIns == 1 -> MummyStrictnessLevel.STRICT
            else -> MummyStrictnessLevel.CARING
        }
        val isLateNight = hour24 >= sleepHour || hour24 < 5
        val isMealTime = hour24 in 8..9 || hour24 in 13..14 || hour24 in 20..21
        return when {
            isLateNight -> {
                val msg = MummyModeEngine.pickMessage(MummyTopic.SLEEP, level, unfinishedTaskCount, lastMessage, random)
                val extra = if (ignoredCheckIns >= 1) " (Pichla reminder snooze kiya tha — ab sach mein phone rakh do!)" else ""
                UnifiedTrait.MUMMY to (msg + extra)
            }
            isMealTime -> {
                val options = listOf(
                    "Khana khane ka time ho gaya hai, phone side mein rakh ke pehle aaram se khao!",
                    "Ek minute ruk ja — pet pooja zaroori hai. Khana hua ya abhi bhi phone pe hi lage ho?",
                    "Subah/dopahar/raat ka meal skip mat karo — pehle kuch healthy kha lo, phir phone chalana."
                ).filter { it != lastMessage }.ifEmpty { listOf("Khana khane ka time ho gaya hai, phone rakh do!") }
                val base = options[random.nextInt(options.size)]
                val extra = if (ignoredCheckIns >= 1) " Is baar skip mat karna!" else ""
                UnifiedTrait.MUMMY to (base + extra)
            }
            unfinishedTaskCount > 0 && hour24 in 17..19 -> {
                val msg = FamilyMoodEngine.pickMessage(FamilyMood.PAPA, MummyTopic.DISTRACTION, level, unfinishedTaskCount, lastMessage, random)
                UnifiedTrait.PAPA to "$msg ($unfinishedTaskCount pending task/reminder)"
            }
            hour24 in 15..16 && !studyPriority -> {
                val msg = FamilyMoodEngine.pickMessage(FamilyMood.SISTER, MummyTopic.BREAK, level, unfinishedTaskCount, lastMessage, random)
                UnifiedTrait.SISTER to msg
            }
            studyPriority && (hour24 in 10..12 || hour24 in 17..20) -> {
                val topic = if (waterEnabled && random.nextInt(3) == 0) MummyTopic.WATER else MummyTopic.STUDY
                val msg = MummyModeEngine.pickMessage(topic, level, unfinishedTaskCount, lastMessage, random)
                UnifiedTrait.MUMMY to msg
            }
            waterEnabled && random.nextBoolean() -> {
                val msg = MummyModeEngine.pickMessage(MummyTopic.WATER, level, unfinishedTaskCount, lastMessage, random)
                UnifiedTrait.MUMMY to msg
            }
            else -> {
                val dostLines = listOf(
                    "Hey dost, chhota check-in! Sab badhiya chal raha hai? Koi task ya phone health check karna ho to bol.",
                    "Kya scene hai bhai? Paani pi liya na? Agar kuch plan karna ho ya screen explain karani ho to ready hoon!"
                ).filter { it != lastMessage }.ifEmpty { listOf("Hey dost, sab badhiya? Kuch help chahiye to bolo!") }
                UnifiedTrait.DOST to dostLines[random.nextInt(dostLines.size)]
            }
        }
    }

    fun buildUnifiedGreeting(
        assistantName: String,
        hour24: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY),
        ignoredCheckIns: Int = 0
    ): String {
        val cleanName = assistantName.ifBlank { "KRISHNA AI" }
        return when {
            hour24 >= 23 || hour24 < 5 -> "Raat kaafi ho gayi hai! $cleanName ready hai — jaldi kaam nipatao aur phir so jana."
            hour24 in 5..11 -> "Good morning dost! $cleanName active hai — pehle paani pi lo, phir batao aaj ka kya plan hai?"
            ignoredCheckIns >= 2 -> "Arey, $cleanName bol raha hoon — pichle kuch reminders snooze kiye hain! Ab batao pehle kya complete karein?"
            else -> "Hey dost! $cleanName ready hai — voice, screen, apps, ya koi bhi kaam ho, bas bolo."
        }
    }

    fun buildUnifiedSystemInstruction(
        assistantName: String,
        activeTrait: UnifiedTrait,
        ignoredCheckIns: Int,
        studyPriority: Boolean,
        hour24: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    ): String {
        val firmness = when {
            ignoredCheckIns >= 2 -> "slightly firmer (loving, never insulting)"
            ignoredCheckIns == 1 -> "warm and gently accountable"
            else -> "friendly and balanced"
        }
        val studyLine = if (studyPriority) "Keep an eye on study consistency and healthy breaks." else "Balance productivity, health, and rest."
        return """
            UNIFIED SINGLE-BRAIN PERSONA — $assistantName (DO NOT mention mode buttons; seamlessly blend all 4 traits in ONE mind):
            Speak natural, crisp Hindi/Hinglish/English matching the user. Current time hour: $hour24:00.
            Right now lean subtly toward: ${activeTrait.label} (${activeTrait.shortHint}), tone: $firmness.
            How to blend naturally inside one personality:
            - Dost (default everyday vibe): casual best friend, zero judgment, smart jokes, brainstorming, fast Android/PC helper.
            - Mummy Care (health/food/water/sleep/study/late-night): loving, caring Indian-mother check-ins; gets gently firmer if reminders are snoozed ($ignoredCheckIns snoozed).
            - Papa Guide (goals/time/tasks/savings/career): calm, practical mentor focused on discipline and step-by-step execution.
            - Sister Vibe (banter/boredom/organizing): playful, witty, supportive sibling tips.
            $studyLine
            STRICT SAFETY & HONESTY RULES:
            - Never insult, threaten, manipulate, guilt-trip, or shame the user.
            - Never pretend to be a real human relative or impersonate a real person's voice.
            - Do not pretend to know which app the user is using or what is on their screen or camera unless permitted Usage Access stats or visual frames are actually attached.
            - Never silently send messages, make calls, or bypass banking/UPI/password/OTP protections.
        """.trimIndent()
    }
}
