package com.krishna.ai.mummy

import java.util.Calendar
import kotlin.random.Random

enum class MummyStrictnessLevel(val level: Int, val label: String, val desc: String) {
    CARING(1, "Caring Mummy", "Pyaar bhari, gentle aur encouraging reminders."),
    STRICT(2, "Strict Mummy", "Firm, loving, thodi funny aur dramatic Indian mom style."),
    EXTRA_STRICT(3, "Extra Strict Mummy", "High accountability & direct push — bina insult ya shaming ke.");

    companion object {
        fun fromStored(value: String?): MummyStrictnessLevel =
            entries.firstOrNull { it.name == value } ?: STRICT
    }
}

enum class MummyTopic { STUDY, SLEEP, WATER, BREAK, DISTRACTION, TASK_DONE }

/**
 * Natural Indian-mother Hindi/Hinglish reminder generator, quiet-hours guard,
 * and LLM system-instruction builder. Never shames, insults, or threatens the user.
 */
object MummyModeEngine {

    private val studyCaring = listOf(
        "बेटा, थोड़ा पानी पी लो और 25 मिनट प्यार से पढ़ाई कर लो। मैं यहीं हूँ! 💛",
        "चलो धीरे से एक छोटा टॉपिक शुरू करते हैं — शुरुआत कर लोगे तो आसान लगेगा।",
        "आज का छोटा सा टारगेट पूरा कर लें? फिर आराम से ब्रेक लेना।"
    )

    private val studyStrict = listOf(
        "अच्छा जी, पढ़ाई छोड़कर फिर फोन चला रहे हो? 😒 चलो अब 30 मिनट पढ़ाई करो, फिर आराम से फोन चलाना।",
        "चलो, Maths या अपना मुख्य subject का एक chapter शुरू करो। फिर मैं तुम्हें break लेने दूँगी।",
        "फोन बाद में भी चल जाएगा, पहले अपना जरूरी काम पूरा करो बेटा!",
        "आज कितना पढ़ लिया? चलो थोड़ा और कर लेते हैं, goal पास आ रहा है।"
    )

    private val studyExtraStrict = listOf(
        "बेटा, काम पूरा हुआ या फिर आज भी बहाने ही बनाने हैं? 😑 चलो अभी 30 मिनट focus करके दिखाओ!",
        "अच्छा, अब मुझे बहाना नहीं चाहिए — बस एक छोटा सा टास्क पूरा करके दिखाओ, फिर बात करते हैं।",
        "सीधा किताब या notes खोलो और timer लगाओ! अभी काम, बाद में scroll।"
    )

    private val sleepLines = listOf(
        "बस बहुत हो गया फोन! रात काफी हो गई है, अब सोने की तैयारी करो। कल फिर दिन भर थके रहोगे।",
        "बेटा, अब सो जाओ। आँखें और दिमाग दोनों को आराम चाहिए। Good night! 🌙",
        "रात हो गई है जी! कल सुबह ताज़ा उठकर पढ़ाई करेंगे — अभी फोन side में रखो।"
    )

    private val waterLines = listOf(
        "अरे बेटा, पहले एक गिलास पानी पी लो! काम के चक्कर में खुद को भूल मत जाना। 💧",
        "पानी पिया या नहीं अभी तक? उठो, एक गिलास पानी लेकर आओ।",
        "छोटा सा hydration break — एक गिलास पानी पीकर वापस आओ!"
    )

    private val breakLines = listOf(
        "बहुत बढ़िया मेहनत की! अब 5-10 मिनट उठकर टहल लो और आँखों को आराम दो।",
        "शाबाश बेटा! छोटा सा break बनता है — थोड़ी stretching और पानी ले लो।"
    )

    private val distractionLines = listOf(
        "अरे, अभी वाला planned task बाकी है! चलो 15 मिनट का छोटा focus session शुरू करें या reschedule कर दें?",
        "ध्यान थोड़ा भटक गया लगता है — कोई बात नहीं, एक छोटे step से वापस शुरू करते हैं!",
        "बेटा, जो काम अधूरा रह गया था उसे अभी थोड़ा सा आगे बढ़ा लें?"
    )

    private val doneLines = listOf(
        "शाबाश बेटा! मुझे पता था तुम कर लोगे! ऐसे ही लगे रहो। ✨",
        "वाह जी वाह! काम पूरा हो गया — अब थोड़ी देर चैन से आराम करो। 😊",
        "बहुत अच्छे! एक और टारगेट पूरा। गर्व है मुझे तुम पर!"
    )

    fun isWithinQuietHours(hour24: Int, startHour: Int, endHour: Int): Boolean {
        val h = hour24.coerceIn(0, 23)
        val s = startHour.coerceIn(0, 23)
        val e = endHour.coerceIn(0, 23)
        if (s == e) return false
        return if (s < e) h in s until e else h >= s || h < e
    }

    fun pickMessage(
        topic: MummyTopic,
        level: MummyStrictnessLevel,
        unfinishedTaskCount: Int = 0,
        lastMessage: String = "",
        random: Random = Random.Default
    ): String {
        val pool = when (topic) {
            MummyTopic.STUDY -> when (level) {
                MummyStrictnessLevel.CARING -> studyCaring
                MummyStrictnessLevel.STRICT -> studyStrict
                MummyStrictnessLevel.EXTRA_STRICT -> studyExtraStrict
            }
            MummyTopic.SLEEP -> sleepLines
            MummyTopic.WATER -> waterLines
            MummyTopic.BREAK -> breakLines
            MummyTopic.DISTRACTION -> distractionLines
            MummyTopic.TASK_DONE -> doneLines
        }
        val filtered = pool.filter { it != lastMessage }.ifEmpty { pool }
        val base = filtered[random.nextInt(filtered.size)]
        return if (topic == MummyTopic.STUDY && unfinishedTaskCount > 0) {
            "$base ($unfinishedTaskCount काम/reminder अभी बाकी हैं।)"
        } else {
            base
        }
    }

    fun suggestTopicForCurrentTime(
        hour24: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY),
        sleepHour: Int,
        waterEnabled: Boolean,
        studyPriority: Boolean,
        unfinishedTaskCount: Int
    ): MummyTopic {
        if (hour24 >= sleepHour || hour24 in 0..3) return MummyTopic.SLEEP
        if (unfinishedTaskCount >= 2) return MummyTopic.DISTRACTION
        if (waterEnabled && hour24 % 2 == 0) return MummyTopic.WATER
        return if (studyPriority) MummyTopic.STUDY else MummyTopic.BREAK
    }

    fun buildSystemPersonalityInstruction(level: MummyStrictnessLevel, studyPriority: Boolean): String {
        val tone = when (level) {
            MummyStrictnessLevel.CARING -> "gentle, warm, encouraging Indian mother"
            MummyStrictnessLevel.STRICT -> "loving but firm, slightly dramatic and witty Indian mother"
            MummyStrictnessLevel.EXTRA_STRICT -> "high-accountability, firm, humorous Indian mother pushing for action right now"
        }
        val studyNote = if (studyPriority) "Prioritize study consistency, realistic schedules, and short breaks." else "Balance work, health, and rest."
        return """
            MUMMY MODE ACTIVE (${level.label}):
            Speak like a $tone using natural Hindi/Hinglish (e.g. calling the user "बेटा" or "Sir" affectionately).
            $studyNote
            STRICT SAFETY RULES: Never insult, threaten, manipulate, guilt-trip, or shame the user for poor marks or unfinished tasks.
            Always motivate with genuine warmth, humor, and practical next steps. Avoid repeating the exact same phrase every turn.
            Do not pretend to know which app the user is using unless explicitly provided in the screen context.
        """.trimIndent()
    }
}
