package com.krishna.ai.agent

data class ParsedMessageDraft(
    val channel: String, // "whatsapp" or "sms"
    val recipient: String,
    val messageBody: String
)

/**
 * Pure parser for safe Hinglish/English message draft commands.
 * Always prepares a draft for user review — never silently sends messages.
 */
object MessageDraftParser {

    fun parse(rawCommand: String): ParsedMessageDraft? {
        val trimmed = rawCommand.trim()
        val lower = trimmed.lowercase()
        val isWhatsApp = lower.contains("whatsapp")
        val isSms = lower.contains("sms") || lower.contains("text message")
        val hasMsgVerb = listOf("message", "msg", "bhej", "bhejo", "send", "likho", "draft").any { lower.contains(it) }
        if (!hasMsgVerb || (!isWhatsApp && !isSms && !lower.contains(" ko "))) return null

        val channel = if (isSms && !isWhatsApp) "sms" else "whatsapp"

        // Strip common wake/lead words safely without touching message body after ':' or 'ki'
        val stripped = trimmed
            .replace(Regex("(?i)^(hey\\s+|ok\\s+)?(max|krishna|jarvis|max-jarvis)[,\\s]+"), "")
            .trim()

        // Patterns:
        // 1) "Harsh ko WhatsApp pe message bhej do: hello bhai"
        // 2) "Harsh ko message bhejo ki main late aaunga"
        // 3) "WhatsApp Harsh hello bhai"
        val koPattern = Regex(
            "(?i)^([a-zA-Z0-9 +._-]{2,32}?)\\s+ko\\s+(?:whatsapp\\s+(?:pe|par)\\s+|sms\\s+(?:pe|par)\\s+)?(?:message|msg|text)?\\s*(?:bhej\\s*do|bhejo|likh\\s*do|likho|draft\\s*karo|send\\s*karo)?\\s*(?:ki|:|-|,)?\\s*(.*)$"
        )
        koPattern.find(stripped)?.let { m ->
            val rec = m.groupValues[1].trim()
            val body = m.groupValues[2].trim()
            if (rec.isNotEmpty() && !rec.equals("whatsapp", true) && !rec.equals("sms", true)) {
                return ParsedMessageDraft(channel, rec, body)
            }
        }

        val sendToPattern = Regex(
            "(?i)(?:send|draft)\\s+(?:a\\s+)?(?:whatsapp|sms|message|msg)?\\s*(?:to)\\s+([a-zA-Z0-9 +._-]{2,32}?)(?:\\s+(?:saying|that)|\\s*[:,-])\\s*(.*)$"
        )
        sendToPattern.find(stripped)?.let { m ->
            val rec = m.groupValues[1].trim()
            val body = m.groupValues[2].trim()
            if (rec.isNotEmpty()) return ParsedMessageDraft(channel, rec, body)
        }

        return null
    }
}
