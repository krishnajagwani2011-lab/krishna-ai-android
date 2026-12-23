package com.krishna.ai.voice

sealed class WakeResult {
    data object NoMatch : WakeResult()
    data object WakeOnly : WakeResult()
    data object SleepCommand : WakeResult()
    data class WakeWithCommand(val command: String) : WakeResult()
}

/**
 * Pure Kotlin matcher for Hindi/Hinglish/English wake phrases for KRISHNA AI.
 * Supports custom wake word plus built-in Krishna/Jarvis aliases and one-breath commands.
 */
object WakeWordMatcher {

    private val DEFAULT_PHRASES = listOf(
        "hey krishna ai",
        "hey krishna",
        "hi krishna",
        "hello krishna",
        "ok krishna",
        "okay krishna",
        "sun krishna",
        "suno krishna",
        "krishna ai",
        "krishna on",
        "हे कृष्णा",
        "सुनो कृष्णा",
        "सुन कृष्णा",
        "कृष्णा एआई",
        "कृष्णा ऑन",
        "krishna",
        "कृष्णा",
        "hey jarvis",
        "jarvis"
    )

    private val SLEEP_WORDS = listOf(
        "sleep", "stop listening", "band ho jao", "chup", "quiet", "standby", "so jao", "बंद हो जाओ", "चुप"
    )

    fun match(rawTranscript: String, customWakeWord: String = "krishna"): WakeResult {
        val cleaned = rawTranscript
            .trim()
            .replace(Regex("[,.!?;:।]+"), " ")
            .replace(Regex("\\s+"), " ")
        if (cleaned.isEmpty()) return WakeResult.NoMatch

        val custom = customWakeWord.trim().lowercase()
        val phrases = buildList {
            if (custom.isNotEmpty()) {
                add("hey $custom")
                add("ok $custom")
                add("suno $custom")
                add(custom)
            }
            addAll(DEFAULT_PHRASES)
        }.distinct()

        val lower = cleaned.lowercase()
        val matched = phrases.firstOrNull { phrase ->
            val idx = lower.indexOf(phrase)
            if (idx < 0) return@firstOrNull false
            val end = idx + phrase.length
            val validStart = idx == 0 || lower[idx - 1].isWhitespace()
            val validEnd = end == lower.length || lower[end].isWhitespace()
            validStart && validEnd
        } ?: return WakeResult.NoMatch

        val afterIdx = lower.indexOf(matched) + matched.length
        val trailing = cleaned.substring(afterIdx).trim()

        if (trailing.isEmpty()) return WakeResult.WakeOnly
        val lowerTrailing = trailing.lowercase()
        if (SLEEP_WORDS.any { lowerTrailing == it || lowerTrailing.startsWith("$it ") }) {
            return WakeResult.SleepCommand
        }
        return WakeResult.WakeWithCommand(trailing)
    }
}
