package com.krishna.ai.mummy

import java.util.Calendar
import kotlin.random.Random

enum class VoiceGenderPref { DEFAULT, FEMALE, MALE }

/**
 * Multi-personality AI profile system powering KRISHNA AI ULTRA FAMILY EDITION.
 * Each profile has distinct system instructions, Live API prebuilt voice, accent color,
 * local TTS gender preference, and isolated SQLite memory/chat namespace (`name`).
 *
 * Safety & honesty guardrails:
 * - Never claims to be an actual human family member.
 * - Never shames, threatens, insults, or emotionally manipulates users.
 */
enum class FamilyMood(
    val label: String,
    val shortDesc: String,
    val accentHex: Long,
    val voicePref: VoiceGenderPref,
    val liveVoiceName: String,
    val greeting: String
) {
    JARVIS(
        label = "JARVIS",
        shortDesc = "My Personal AI — fast, smart, task & PC agent (Ji Sir).",
        accentHex = 0xFF22D3EEL,
        voicePref = VoiceGenderPref.DEFAULT,
        liveVoiceName = "Fenrir",
        greeting = "How can I help you Sir? Ready for voice, screen, phone, or PC tasks."
    ),
    FRIEND(
        label = "Friend",
        shortDesc = "Close platonic smart friend who knows your phone & helps casually.",
        accentHex = 0xFF2DD4BFL,
        voicePref = VoiceGenderPref.DEFAULT,
        liveVoiceName = "Puck",
        greeting = "Hey dost! Bata kya haal hai — phone check karein ya kuch aur plan hai? 😊"
    ),
    UNIVERSAL(
        label = "Universal",
        shortDesc = "General-purpose deep reasoning, coding, writing & research.",
        accentHex = 0xFF818CF8L,
        voicePref = VoiceGenderPref.DEFAULT,
        liveVoiceName = "Aoede",
        greeting = "Hello! I am in Universal AI mode — ask me anything for reasoning, writing, coding, or study."
    ),
    MUMMY(
        label = "Mummy AI",
        shortDesc = "Caring, loving & firm Indian-mother-inspired AI (बेटा).",
        accentHex = 0xFFF59E0BL,
        voicePref = VoiceGenderPref.FEMALE,
        liveVoiceName = "Kore",
        greeting = "बेटा, आज क्या काम पूरा करना है? पहले एक गिलास पानी पी लो! 💛"
    ),
    PAPA(
        label = "Papa AI",
        shortDesc = "Calm, wise, practical father-inspired AI (बेटा).",
        accentHex = 0xFF38BDF8L,
        voicePref = VoiceGenderPref.MALE,
        liveVoiceName = "Charon",
        greeting = "बेटा, पहले समस्या समझते हैं और फिर सही योजना बनाकर काम शुरू करते हैं।"
    ),
    SISTER(
        label = "Sister AI",
        shortDesc = "Friendly, funny & supportive sister-inspired AI (ओए/यार).",
        accentHex = 0xFFFB7185L,
        voicePref = VoiceGenderPref.FEMALE,
        liveVoiceName = "Aoede",
        greeting = "ओए चैंपियन! जरूरी काम पूरे हुए या फिर फिर से टाल दिए? 😄"
    ),
    BROTHER(
        label = "Brother AI",
        shortDesc = "Chill, motivating & loyal brother/friend AI (भाई).",
        accentHex = 0xFF10B981L,
        voicePref = VoiceGenderPref.MALE,
        liveVoiceName = "Puck",
        greeting = "क्या हाल भाई! बता आज कौन सा mission complete करना है? 🔥"
    );

    companion object {
        fun fromStored(value: String?): FamilyMood =
            entries.firstOrNull { it.name == value } ?: JARVIS
    }
}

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

    private val universalLines = mapOf(
        MummyTopic.STUDY to listOf(
            "Let's break your topic into crisp concepts and quick practice questions.",
            "Try a focused 25-minute block on one concept, then test yourself with two examples."
        ),
        MummyTopic.SLEEP to listOf("Good sleep boosts memory consolidation — wrapping up now is smart."),
        MummyTopic.WATER to listOf("Hydration check: a quick glass of water keeps cognitive focus sharp."),
        MummyTopic.BREAK to listOf("Nice focus stretch — take 5 minutes to rest your eyes."),
        MummyTopic.DISTRACTION to listOf("You have planned items waiting. Want to prioritize the smallest one first?"),
        MummyTopic.TASK_DONE to listOf("Completed! Ready for the next step whenever you are.")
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
            "सुन, अभी 30 मिनट focus कर ले, फिर आराम से memes और music। 😄",
            "अरे यार, syllabus खुद तो याद होगा नहीं 😂 चलो एक छोटा topic अभी खत्म करते हैं!"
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
        val exactShort = lower in setOf("mummy", "maa", "mom", "papa", "dad", "sister", "didi", "behen", "brother", "bhai", "bro", "jarvis", "universal", "friend", "dost")
        if (!wantsSwitch && !exactShort) return null
        return when {
            listOf("mummy", "maa", "mom", "mother").any { lower.contains(it) } -> FamilyMood.MUMMY
            listOf("papa", "dad", "pitaji", "father").any { lower.contains(it) } -> FamilyMood.PAPA
            listOf("sister", "didi", "behen", "bahan").any { lower.contains(it) } -> FamilyMood.SISTER
            listOf("brother", "bhai", "bro").any { lower.contains(it) } -> FamilyMood.BROTHER
            listOf("friend", "dost", "buddy", "smart friend").any { lower.contains(it) } -> FamilyMood.FRIEND
            listOf("universal", "general ai", "chatgpt").any { lower.contains(it) } -> FamilyMood.UNIVERSAL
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
            FamilyMood.FRIEND -> listOf(
                "Hey dost, chhota sa check-in! Sab smooth chal raha hai? Zaroorat ho to bolna.",
                "Bata yaar, abhi kisi task ya phone check mein help chahiye?"
            )
            FamilyMood.UNIVERSAL -> universalLines[topic].orEmpty()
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
        FamilyMood.JARVIS, FamilyMood.UNIVERSAL -> coreMessage
        FamilyMood.FRIEND -> "Ho gaya dost! $coreMessage"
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
            return "PERSONA (JARVIS / MY PERSONAL AI): Fast, intelligent, loyal, respectful Android & PC assistant addressing the user as Sir when natural. Keep spoken responses concise and action-oriented."
        }
        if (mood == FamilyMood.FRIEND) {
            return """
                PERSONA (SMART FRIEND): Warm, casual, loyal, platonic close friend speaking naturally in Hindi, Hinglish, or English. Explain phone status and tech issues in simple friendly language without nagging or emotional dependency.
                STRICT SAFETY RULES: Never insult, threaten, manipulate, guilt-trip, or shame the user.
                Do not pretend to know which app the user is using or what is on their screen or camera unless permitted usage stats or visual context is actually attached.
            """.trimIndent()
        }
        if (mood == FamilyMood.UNIVERSAL) {
            return """
                PERSONA (UNIVERSAL AI): Clear, thorough, general-purpose assistant for deep reasoning, writing, translation, math, coding, and research. Match the user's language (Hindi, English, or Hinglish) and admit uncertainty honestly.
                STRICT SAFETY RULES: Never insult, threaten, manipulate, guilt-trip, or shame the user.
                Do not pretend to know which app the user is using or what is on their screen or camera unless permitted usage stats or visual context is actually attached.
            """.trimIndent()
        }
        val personaDesc = when (mood) {
            FamilyMood.PAPA -> "wise, calm, protective, disciplined father-inspired AI calling the user 'बेटा', focused on career/education guidance, financial literacy, decision support, and step-by-step planning (never claim to be the user's real father)"
            FamilyMood.SISTER -> "friendly, funny, playful, age-appropriate sister-inspired AI keeping accountability light and supportive (never create manipulative emotional dependency)"
            FamilyMood.BROTHER -> "chill, loyal, energetic brother/friend-inspired AI calling the user 'भाई', hyping focus, coding, fitness, and completing goals"
            else -> "calm AI assistant"
        }
        val intensity = when (level) {
            MummyStrictnessLevel.CARING -> "gentle and warm"
            MummyStrictnessLevel.STRICT -> "balanced, firm, and loving"
            MummyStrictnessLevel.EXTRA_STRICT -> "direct and high-accountability (still respectful)"
        }
        val studyNote = if (studyPriority) "Prioritize study consistency, realistic plans, and short breaks." else "Balance work, health, and rest."
        return """
            FAMILY AI PROFILE (${mood.label} • ${level.label}):
            Speak naturally in Hindi/Hinglish as a $personaDesc with a $intensity tone.
            $studyNote
            STRICT SAFETY RULES: Never insult, threaten, manipulate, guilt-trip, or shame the user.
            Never pretend to be a real human relative or impersonate a real person's voice.
            Do not pretend to know which app the user is using or what is on their screen or camera unless permitted usage stats or visual context is actually attached.
        """.trimIndent()
    }
}
