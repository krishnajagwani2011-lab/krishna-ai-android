package com.krishna.ai.ai

import com.krishna.ai.core.AgentActionType
import com.krishna.ai.core.AgentStep
import com.krishna.ai.core.AiMode
import com.krishna.ai.core.ChatMessage
import com.krishna.ai.core.DeviceHealthSnapshot
import com.krishna.ai.core.GeminiPlanResponse
import com.krishna.ai.core.NotificationEntry
import com.krishna.ai.core.WebSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

class GeminiAgentException(message: String, val httpCode: Int = -1) : Exception(message)

/**
 * Direct Gemini Interactions API provider (BYOK — key stored strictly in user's EncryptedSharedPreferences).
 * Supports multi-turn context, 7 AI modes, Mummy Mode personality injection, user-approved memory context,
 * structured tool selection, and optional user-selected image vision.
 */
class GeminiAgentClient(
    private val apiKeyProvider: () -> String = { "" },
    private val modelProvider: () -> String = { "gemini-3.6-flash" }
) : AiProvider {

    override val providerName: String = "Gemini Direct (BYOK)"

    override suspend fun planOrRespond(
        mode: AiMode,
        assistantName: String,
        personalityHint: String,
        userCommand: String,
        activePackage: String,
        screenSummary: String,
        health: DeviceHealthSnapshot,
        recentNotifications: List<NotificationEntry>,
        memoriesSummary: String,
        chatHistory: List<ChatMessage>,
        installedAppsSummary: String,
        stepHistory: List<String>,
        imageBase64: String?,
        imageMimeType: String?
    ): GeminiPlanResponse = planNextStep(
        apiKey = apiKeyProvider(),
        model = modelProvider(),
        mode = mode,
        assistantName = assistantName,
        personalityHint = personalityHint,
        userCommand = userCommand,
        activePackage = activePackage,
        screenSummary = screenSummary,
        health = health,
        recentNotifications = recentNotifications,
        memoriesSummary = memoriesSummary,
        chatHistory = chatHistory,
        installedAppsSummary = installedAppsSummary,
        history = stepHistory,
        imageBase64 = imageBase64,
        imageMimeType = imageMimeType
    )

    override suspend fun testConnection(): Pair<Boolean, String> =
        testConnection(apiKeyProvider(), modelProvider())

    suspend fun planNextStep(
        apiKey: String,
        model: String,
        assistantName: String,
        userCommand: String,
        activePackage: String,
        screenSummary: String,
        health: DeviceHealthSnapshot,
        recentNotifications: List<NotificationEntry>,
        installedAppsSummary: String,
        history: List<String>,
        mode: AiMode = AiMode.ASSISTANT,
        personalityHint: String = "",
        memoriesSummary: String = "",
        chatHistory: List<ChatMessage> = emptyList(),
        imageBase64: String? = null,
        imageMimeType: String? = null
    ): GeminiPlanResponse = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            throw GeminiAgentException("Sir, pehle Settings mein Gemini API key ya Backend Gateway URL enter kijiye.")
        }

        val requestJson = buildRequestBody(
            model = model,
            mode = mode,
            assistantName = assistantName,
            personalityHint = personalityHint,
            userCommand = userCommand,
            activePackage = activePackage,
            screenSummary = screenSummary,
            health = health,
            recentNotifications = recentNotifications,
            memoriesSummary = memoriesSummary,
            chatHistory = chatHistory,
            installedAppsSummary = installedAppsSummary,
            history = history,
            imageBase64 = imageBase64,
            imageMimeType = imageMimeType
        )

        val conn = (URL(INTERACTIONS_ENDPOINT).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = 30_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("x-goog-api-key", apiKey.trim())
        }

        try {
            conn.outputStream.use { it.write(requestJson.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.let {
                BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { r -> r.readText() }
            }.orEmpty()
            if (code !in 200..299) throw GeminiAgentException(mapHttpError(code), code)
            parsePlanFromResponseJson(body)
        } finally {
            conn.disconnect()
        }
    }

    suspend fun testConnection(apiKey: String, model: String): Pair<Boolean, String> =
        withContext(Dispatchers.IO) {
            if (apiKey.isBlank()) return@withContext false to "Pehle Gemini API key enter kijiye."
            val payload = JSONObject().apply {
                put("model", model.ifBlank { "gemini-3.6-flash" })
                put("input", "Reply with OK only.")
            }
            val conn = (URL(INTERACTIONS_ENDPOINT).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 10_000
                readTimeout = 15_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("x-goog-api-key", apiKey.trim())
            }
            try {
                conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                if (code in 200..299) true to "Connected! Gemini (${model.ifBlank { "gemini-3.6-flash" }}) ready."
                else false to mapHttpError(code)
            } catch (e: Exception) {
                false to "Network error: ${e.message ?: "Internet check kijiye."}"
            } finally {
                conn.disconnect()
            }
        }

    internal fun buildRequestBody(
        model: String,
        mode: AiMode,
        assistantName: String,
        personalityHint: String,
        userCommand: String,
        activePackage: String,
        screenSummary: String,
        health: DeviceHealthSnapshot,
        recentNotifications: List<NotificationEntry>,
        memoriesSummary: String,
        chatHistory: List<ChatMessage>,
        installedAppsSummary: String,
        history: List<String>,
        imageBase64: String? = null,
        imageMimeType: String? = null
    ): JSONObject {
        val notificationsText = if (recentNotifications.isEmpty()) "None" else {
            recentNotifications.take(5).joinToString("\n") { "- [${it.appLabel}] ${it.title}: ${it.text}" }
        }
        val chatText = if (chatHistory.isEmpty()) "None" else {
            chatHistory.takeLast(8).joinToString("\n") { "${it.role.uppercase()}: ${it.content}" }
        }
        val historyText = if (history.isEmpty()) "None (first step)" else {
            history.takeLast(8).joinToString("\n") { "- $it" }
        }
        val prompt = """
            ACTIVE MODE: ${mode.label}
            USER COMMAND: "$userCommand"
            ACTIVE APP PACKAGE: $activePackage
            LIVE HEALTH: ${health.toPromptSummary()}
            USER-APPROVED MEMORIES:
            ${memoriesSummary.ifBlank { "None" }}
            RECENT CONVERSATION:
            $chatText
            RECENT NOTIFICATIONS (OTPs redacted):
            $notificationsText
            AVAILABLE APPS:
            $installedAppsSummary
            PREVIOUS STEPS THIS RUN:
            $historyText
            CURRENT SCREEN UI NODES:
            $screenSummary

            Respond in JSON with the best reply and/or single NEXT safe action.
        """.trimIndent()

        val schema = JSONObject().apply {
            put("type", "object")
            put("required", JSONArray(listOf("thought", "status", "spoken_reply_hinglish", "next_action")))
            put("properties", JSONObject().apply {
                put("thought", JSONObject().put("type", "string"))
                put("status", JSONObject().apply {
                    put("type", "string")
                    put("enum", JSONArray(listOf("continue", "done", "need_user", "blocked")))
                })
                put("spoken_reply_hinglish", JSONObject().put("type", "string"))
                put("sources", JSONObject().apply {
                    put("type", "array")
                    put("items", JSONObject().apply {
                        put("type", "object")
                        put("properties", JSONObject().apply {
                            put("title", JSONObject().put("type", "string"))
                            put("url", JSONObject().put("type", "string"))
                        })
                    })
                })
                put("next_action", JSONObject().apply {
                    put("type", "object")
                    put("required", JSONArray(listOf("type", "reason")))
                    put("properties", JSONObject().apply {
                        put("type", JSONObject().apply {
                            put("type", "string")
                            put("enum", JSONArray(AgentActionType.entries.map { it.name }))
                        })
                        put("target_app", JSONObject().put("type", "string"))
                        put("target_text", JSONObject().put("type", "string"))
                        put("text_input", JSONObject().put("type", "string"))
                        put("direction", JSONObject().put("type", "string"))
                        put("reason", JSONObject().put("type", "string"))
                        put("is_irreversible", JSONObject().put("type", "boolean"))
                    })
                })
            })
        }

        val instruction = """
            You are $assistantName, a loyal, intelligent Android personal AI assistant replying in Hindi, English, or Hinglish matching the user.
            MODE GUIDANCE (${mode.label}): ${mode.systemInstruction}
            ${if (personalityHint.isNotBlank()) "PERSONALITY:\n$personalityHint" else ""}

            Available action types:
            - OPEN_APP (target_app = package/name), OPEN_PLAY_STORE (target_text = query/pkg)
            - OPEN_WEBSITE (target_text = https:// URL), WEB_SEARCH (target_text = query)
            - OPEN_YOUTUBE_SEARCH (target_text = query), OPEN_MAPS_SEARCH (target_text = place)
            - OPEN_CALCULATOR, OPEN_SETTINGS (target_text = wifi|sound|display|battery|main)
            - OPEN_DIAL_SCREEN (target_text = phone number), PREPARE_EMAIL_DRAFT (target_text = to, text_input = subject|body)
            - CREATE_NOTE (target_text = title, text_input = body)
            - CREATE_REMINDER (target_text = title, text_input = minutes from now as integer)
            - SAVE_MEMORY (target_text = key, text_input = non-secret value)
            - CLEAN_BACKGROUND_APPS, CLOSE_ACTIVE_APP
            - PC_OPEN_APP (target_app = android_studio|vscode|chrome|explorer|notepad|terminal|calculator)
            - PC_OPEN_URL (target_text = https:// URL on paired PC)
            - PC_RUN_CHECK (target_text = git_status|git_diff_stat|gradle_test_debug|gradle_assemble_debug|npm_test|python_unittest)
            - CLICK_TEXT (target_text = label), TYPE_TEXT (target_text = hint, text_input = text), SCROLL, GLOBAL_BACK, GLOBAL_HOME
            - OPEN_CAMERA_VIDEO, OPEN_SHARE_VIDEO, SEND_SMS_INTENT
            - HEALTH_CHECK, READ_NOTIFICATIONS, WAIT, COMPLETE, REQUEST_USER_HELP, SECURITY_BLOCK

            Use COMPLETE for pure conversational answers, coding help, study explanations, and summaries (putting your full helpful answer inside spoken_reply_hinglish).
            Never store or request passwords, OTPs, tokens, or UPI PINs. Mark is_irreversible=true for sending messages/posting/uploading/deleting.
        """.trimIndent()

        val inputValue: Any = if (!imageBase64.isNullOrBlank()) {
            JSONArray().apply {
                put(JSONObject().put("type", "text").put("text", prompt))
                put(
                    JSONObject()
                        .put("type", "image")
                        .put("mime_type", imageMimeType ?: "image/jpeg")
                        .put("data", imageBase64)
                )
            }
        } else {
            prompt
        }

        return JSONObject().apply {
            put("model", model.ifBlank { "gemini-3.6-flash" })
            put("system_instruction", instruction)
            put("input", inputValue)
            put("response_format", JSONObject().apply {
                put("type", "text")
                put("mime_type", "application/json")
                put("schema", schema)
            })
        }
    }

    fun parsePlanFromResponseJson(rawResponse: String): GeminiPlanResponse {
        val root = try {
            JSONObject(rawResponse)
        } catch (_: Exception) {
            throw GeminiAgentException("Gemini ne invalid response diya. Dobara try kijiye.")
        }
        val extractedText = extractModelText(root)
            ?: throw GeminiAgentException("Gemini response mein text output nahi mila.")
        val planJson = try {
            JSONObject(cleanJsonFences(extractedText))
        } catch (_: Exception) {
            throw GeminiAgentException("Gemini ka action JSON parse nahi ho paya.")
        }

        val actionObj = planJson.optJSONObject("next_action") ?: JSONObject()
        val step = AgentStep(
            type = AgentActionType.fromWire(actionObj.optString("type", "COMPLETE")),
            targetApp = actionObj.optString("target_app", ""),
            targetText = actionObj.optString("target_text", ""),
            textInput = actionObj.optString("text_input", ""),
            direction = actionObj.optString("direction", "down").ifBlank { "down" },
            reason = actionObj.optString("reason", ""),
            isIrreversible = actionObj.optBoolean("is_irreversible", false)
        )
        val sources = mutableListOf<WebSource>()
        planJson.optJSONArray("sources")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val url = o.optString("url")
                if (url.startsWith("https://") || url.startsWith("http://")) {
                    sources += WebSource(o.optString("title", url), url)
                }
            }
        }
        return GeminiPlanResponse(
            thought = planJson.optString("thought", ""),
            status = planJson.optString("status", "continue").lowercase(),
            spokenReplyHinglish = planJson.optString("spoken_reply_hinglish", "Ji Sir, kaam ho gaya hai!"),
            nextAction = step,
            sources = sources
        )
    }

    private fun extractModelText(root: JSONObject): String? {
        root.optJSONArray("steps")?.let { steps ->
            for (i in steps.length() - 1 downTo 0) {
                val step = steps.optJSONObject(i) ?: continue
                if (step.optString("type") == "model_output") {
                    val content = step.optJSONArray("content") ?: continue
                    val sb = StringBuilder()
                    for (j in 0 until content.length()) {
                        val part = content.optJSONObject(j) ?: continue
                        if (part.optString("type") == "text") sb.append(part.optString("text"))
                    }
                    if (sb.isNotEmpty()) return sb.toString()
                }
            }
        }
        root.optJSONArray("outputs")?.let { outputs ->
            for (i in outputs.length() - 1 downTo 0) {
                val txt = outputs.optJSONObject(i)?.optString("text").orEmpty()
                if (txt.isNotBlank()) return txt
            }
        }
        return null
    }

    private fun cleanJsonFences(text: String): String {
        val trimmed = text.trim()
        return if (trimmed.startsWith("```")) {
            trimmed.removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
        } else trimmed
    }

    private fun mapHttpError(code: Int): String = when (code) {
        400 -> "Gemini request format invalid hai (HTTP 400). Model check kijiye."
        401, 403 -> "API key galat hai ya permission nahi hai (HTTP $code)."
        429 -> "Rate limit hit hui hai (HTTP 429). Thodi der baad try kijiye."
        in 500..599 -> "AI server abhi busy hai (HTTP $code). Dobara try kijiye."
        else -> "AI API error (HTTP $code). Internet aur key check kijiye."
    }

    companion object {
        private const val INTERACTIONS_ENDPOINT =
            "https://generativelanguage.googleapis.com/v1beta/interactions"
    }
}
