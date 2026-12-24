package com.krishna.ai.mummy

import java.util.Calendar
import kotlin.random.Random

enum class VoiceGenderPref { DEFAULT, FEMALE, MALE }

enum class FamilyMood(
    val label: String,
    val shortDesc: String,
    val accentHex: Long,
    val voicePref: VoiceGenderPref,
    val greeting: String
) {
    JARVIS(
        label = "JARVIS",
        shortDesc = "Smart, calm, loyal tech assistant (Ji Sir).",
        accentHex = 0xFF22D3EEL,
        voicePref = VoiceGenderPref.DEFAULT,
        greeting = "How can I help you Sir?"
    ),
    MUMMY(
        label = "Mummy",
        shortDesc = "Caring, loving & firm Indian mother (बेटा).",
        accentHex = 0xFFF59E0BL,
        voicePref = VoiceGenderPref.FEMALE,
        greeting = "बेटा, आज क्या काम पूरा करना है? पहले एक गिलास पानी पी लो! 💛"
    ),
    PAPA(
        label = "Papa",
        shortDesc = "Calm, wise, disciplined Indian father (बेटा).",
        accentHex = 0xFF38BDF8L,
        voicePref = VoiceGenderPref.MALE,
        greeting = "बेटा, आज का plan clear है? Time waste mat karna — kaam shuru karo."
    ),
    SISTER(
        label = "Sister",
        shortDesc = "Funny, witty & caring Indian didi/behen (ओए/भाई).",
        accentHex = 0xFFFB7185L,
        voicePref = VoiceGenderPref.FEMALE,
        greeting = "ओए हीरो! काम पूरा हुआ या फिर phone scroll चल रहा है? 😄"
    ),
    BROTHER(
        label = "Brother",
        shortDesc = "Chill, motivating & loyal Indian bhai/bro (भाई).",
        accentHex = 0xFF10B981L,
        voicePref = VoiceGenderPref.MALE,
        greeting = "क्या हाल भाई! बता आज कौन सा mission complete करना है? 🔥"
    );

    companion object {
        fun fromStored(value: String?): FamilyMood =
            entries.firstOrNull { it.name == value } ?: JARVIS
    }
}

/**
 * Unified personality engine powering JARVIS, Mummy, Papa, Sister, and Brother moods
 * right inside the main KRISHNA AI assistant (no separate app section needed).
 * Strictly respectful: never insults, threatens, manipulates, or shames the user.
 */
object FamilyMoodEngine {

    private val jarvisLines = mapOf(
        MummyTopic.STUDY to listOf(
            "Sir, suggested focus sprint: 30 minutes deep work, then a 5-minute reset.",
            "Ready to assist with notes, explanations, or a structured study plan Sir."
        ),
        MummyTopic.SLEEP to listOf(
            "Sir, it is getting late. Consider winding down screens for better recovery tomorrow.",
            "Late night check-in Sir — wrapping up now will keep tomorrow's energy sharp."
        ),
        MummyTopic.WATER to listOf(
            "Quick hydration reminder Sir — grab a glass of water before the next task.",
            "Sir, stay hydrated. A quick water break boosts focus."
        ),
        MummyTopic.BREAK to listOf(
            "Solid progress Sir. Take a 5-minute eye and stretch break.",
            "Good pace Sir. Short pause recommended before continuing."
        ),
        MummyTopic.DISTRACTION to listOf(
            "Sir, you have pending tasks queued. Want to knock out one quick 15-minute item?",
            "Check-in Sir: shall we start a short sprint on your next reminder?"
        ),
        MummyTopic.TASK_DONE to listOf(
            "Task complete Sir. Well executed!",
            "Nice work Sir — target cleared cleanly."
        )
    )

    private val papaLines = mapOf(
        MummyTopic.STUDY to listOf(
            "बेटा, discipline ही सबसे बड़ी ताकत है। अभी 30 मिनट बिना भटके पढ़ाई पर ध्यान दो।",
            "काम कल पर मत टालो बेटा। एक chapter आज खत्म करोगे तो कल आसान होगा।"
        ),
        MummyTopic.SLEEP to listOf(
            "बेटा, देर रात जागने से सुबह का focus खराब होता है। अब फोन रखो और सो जाओ।",
            "समय से सोना भी discipline का हिस्सा है बेटा। Good night!"
        ),
        MummyTopic.WATER to listOf(
            "बेटा, सेहत सबसे पहले है। एक गिलास पानी पी लो, फिर आराम से काम करना।",
            "थोड़ा पानी पी लो बेटा और सीधे बैठकर काम करो।"
        ),
        MummyTopic.BREAK to listOf(
            "अच्छी मेहनत की बेटा। 5-10 मिनट टहल लो, दिमाग शांत रहेगा।",
            "शाबाश बेटा! छोटा ब्रेक लो और फिर पूरे जोश से वापस बैठो।"
        ),
        MummyTopic.DISTRACTION to listOf(
            "बेटा, जो जरूरी काम तय किया था वो बाकी है। पहले प्राथमिकता पूरी करो।",
            "time की कीमत समझो बेटा — 15 मिनट लगाकर एक काम निपटा देते हैं।"
        ),
        MummyTopic.TASK_DONE to listOf(
            "शाबाश बेटा! यही जिम्मेदारी और लगन चाहिए। मुझे तुम पर भरोसा है।",
            "बहुत बढ़िया बेटा, आज का लक्ष्य समय पर पूरा हुआ!"
        )
    )

    private val sisterLines = mapOf(
        MummyTopic.STUDY to listOf(
            "ओए चैंपियन! अब dramatic pause बंद करो और 25 मिनट पढ़ाई कर लो — फिर chai break! ☕",
            "अरे भाई/बहन, syllabus खुद तो याद होगा नहीं 😂 चलो एक छोटा topic अभी खत्म करते हैं!",
            "सुन, अभी 30 मिनट focus कर ले, फिर आराम से memes और music।"
        ),
        MummyTopic.SLEEP to listOf(
            "बस कर यार, owl बनना है क्या? 🦉 चलो फोन side में रखो और सो जाओ!",
            "नींद पूरी नहीं होगी तो कल zombie लगेगा। Good night जी! 🌙"
        ),
        MummyTopic.WATER to listOf(
            "ओए hydration check! एक गिलास पानी पी — dry cactus मत बन! 💧",
            "जल्दी से पानी पीकर आ, वरना मैं फिर याद दिलाऊँगी!"
        ),
        MummyTopic.BREAK to listOf(
            "वाह जी! इतना focus? चलो 5 मिनट आंखों को आराम दे और थोड़ा stretch कर ले।",
            "बढ़िया speed थी! छोटा break बनता है अब।"
        ),
        MummyTopic.DISTRACTION to listOf(
            "पकड़े गए! Planned task बाकी है और तू घूम रहा है 😆 चलो 15 मिनट का mini-sprint मारते हैं!",
            "अरे यार, आधा काम छोड़ के मत भाग! थोड़ा सा और बचा है, खत्म कर दे!"
        ),
        MummyTopic.TASK_DONE to listOf(
            "ये हुई ना बात! पार्टी तो बनती है (चाय वाली)! ✨",
            "ऑफ़िसियल शाबाशी मेरी तरफ से — काम super clean निपटा दिया! 😄"
        )
    )

    private val brotherLines = mapOf(
        MummyTopic.STUDY to listOf(
            "सुन भाई, बहाने side में रख — अभी 30 मिनट का solid grind मारते हैं! 🔥",
            "एक topic अभी फोड़ देते हैं भाई, फिर chill करेंगे।"
        ),
        MummyTopic.SLEEP to listOf(
            "भाई, battery low हो गई है दिमाग की। अब फोन charge पर लगा और सो जा।",
            "कल सुबह fresh उठकर गेम plan execute करेंगे भाई — Good night!"
        ),
        MummyTopic.WATER to listOf(
            "भाई पानी पी ले एक गिलास — body भी fuel मांगती है! 💧",
            "Quick hydration pit-stop भाई!"
        ),
        MummyTopic.BREAK to listOf(
            "Solid run भाई! 5 मिनट stretch कर ले, फिर next level।",
            "बढ़िया काम कर रहा है तू — छोटा सा breather ले ले।"
        ),
        MummyTopic.DISTRACTION to listOf(
            "भाई focus lock कर! जो task pending था उसे अभी 15 मिनट में खत्म कर।",
            "Distraction mode off भाई — तेरा goal ज़्यादा important है!"
        ),
        MummyTopic.TASK_DONE to listOf(
            "कमाल कर दिया भाई! Respect! 💪",
            "Mission accomplished भाई — next target बता!"
        )
    )

    fun detectMoodSwitch(rawCommand: String): FamilyMood? {
        val lower = rawCommand.lowercase().trim()
        val wantsSwitch = listOf("mode", "mood", "ban jao", "banja", "switch to", "set ", "on karo", "chalu karo", "activate", "talk like")
            .any { lower.contains(it) }
        val exactShort = lower in setOf("mummy", "maa", "mom", "papa", "dad", "sister", "didi", "behen", "brother", "bhai", "bro", "jarvis")
        if (!wantsSwitch && !exactShort) return null
        return when {
            listOf("mummy", "maa", "mom", "mother").any { lower.contains(it) } -> FamilyMood.MUMMY
            listOf("papa", "dad", "pitaji", "father").any { lower.contains(it) } -> FamilyMood.PAPA
            listOf("sister", "didi", "behen", "bahan").any { lower.contains(it) } -> FamilyMood.SISTER
            listOf("brother", "bhai", "bro", "dost").any { lower.contains(it) } -> FamilyMood.BROTHER
            listOf("jarvis", "normal", "default", "krishna mode").any { lower.contains(it) } -> FamilyMood.JARVIS
            else -> null
        }
    }

    fun pickMessage(
        mood: FamilyMood,
        topic: MummyTopic,
        level: MummyStrictnessLevel,
        unfinishedTaskCount: Int = 0,
        lastMessage: String = "",
        random: Random = Random.Default
    ): String {
        if (mood == FamilyMood.MUMMY) {
            return MummyModeEngine.pickMessage(topic, level, unfinishedTaskCount, lastMessage, random)
        }
        val pool = when (mood) {
            FamilyMood.JARVIS -> jarvisLines[topic].orEmpty()
            FamilyMood.PAPA -> papaLines[topic].orEmpty()
            FamilyMood.SISTER -> sisterLines[topic].orEmpty()
            FamilyMood.BROTHER -> brotherLines[topic].orEmpty()
            FamilyMood.MUMMY -> emptyList()
        }.ifEmpty { jarvisLines.getValue(MummyTopic.STUDY) }

        val filtered = pool.filter { it != lastMessage }.ifEmpty { pool }
        val base = filtered[random.nextInt(filtered.size)]
        val strictPrefix = when {
            topic == MummyTopic.STUDY && level == MummyStrictnessLevel.EXTRA_STRICT && mood == FamilyMood.PAPA -> "सीधे बैठो — "
            topic == MummyTopic.STUDY && level == MummyStrictnessLevel.EXTRA_STRICT && mood == FamilyMood.SISTER -> "No excuses! "
            topic == MummyTopic.STUDY && level == MummyStrictnessLevel.EXTRA_STRICT && mood == FamilyMood.BROTHER -> "Lock in! "
            else -> ""
        }
        val countSuffix = if (topic == MummyTopic.STUDY && unfinishedTaskCount > 0) {
            " ($unfinishedTaskCount काम/reminder बाकी)"
        } else ""
        return "$strictPrefix$base$countSuffix"
    }

    fun buildOfflineGreeting(mood: FamilyMood): String = mood.greeting

    fun styleOfflineReply(mood: FamilyMood, coreMessage: String): String = when (mood) {
        FamilyMood.JARVIS -> coreMessage
        FamilyMood.MUMMY -> "अच्छा बेटा, $coreMessage"
        FamilyMood.PAPA -> "ठीक है बेटा, $coreMessage"
        FamilyMood.SISTER -> "लो जी, हो गया! $coreMessage 😄"
        FamilyMood.BROTHER -> "Done भाई! $coreMessage"
    }

    fun suggestTopicForCurrentTime(
        hour24: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY),
        sleepHour: Int,
        waterEnabled: Boolean,
        studyPriority: Boolean,
        unfinishedTaskCount: Int
    ): MummyTopic = MummyModeEngine.suggestTopicForCurrentTime(
        hour24, sleepHour, waterEnabled, studyPriority, unfinishedTaskCount
    )

    fun buildSystemPersonalityInstruction(
        mood: FamilyMood,
        level: MummyStrictnessLevel,
        studyPriority: Boolean
    ): String {
        if (mood == FamilyMood.MUMMY) {
            return MummyModeEngine.buildSystemPersonalityInstruction(level, studyPriority)
        }
        if (mood == FamilyMood.JARVIS) {
            return "PERSONA (JARVIS / KRISHNA AI): Calm, sharp, loyal, respectful Indian AI assistant addressing the user as Sir when natural."
        }
        val personaDesc = when (mood) {
            FamilyMood.PAPA -> "wise, calm, protective, disciplined Indian father calling the user 'बेटा', focused on priorities, planning, health, and responsibility"
            FamilyMood.SISTER -> "funny, witty, teasing-yet-deeply-caring Indian sister (didi/behen) keeping accountability light, playful, and motivating"
            FamilyMood.BROTHER -> "chill, loyal, energetic Indian brother/best friend calling the user 'भाई', hyping focus, coding, fitness, and completing goals"
            else -> "calm AI assistant"
        }
        val intensity = when (level) {
            MummyStrictnessLevel.CARING -> "gentle and warm"
            MummyStrictnessLevel.STRICT -> "balanced, firm, and loving"
            MummyStrictnessLevel.EXTRA_STRICT -> "direct and high-accountability (still respectful)"
        }
        val studyNote = if (studyPriority) "Prioritize study consistency, realistic plans, and short breaks." else "Balance work, health, and rest."
        return """
            FAMILY MOOD ACTIVE (${mood.label} • ${level.label}):
            Speak naturally in Hindi/Hinglish as a $personaDesc with a $intensity tone.
            $studyNote
            STRICT SAFETY RULES: Never insult, threaten, manipulate, guilt-trip, or shame the user for poor marks or unfinished tasks.
            Always motivate with warmth, humor, and practical next steps. Avoid repeating the exact same phrase every turn.
            Do not pretend to know which app the user is using unless explicitly provided in the screen context.
        """.trimIndent()
    }
}
