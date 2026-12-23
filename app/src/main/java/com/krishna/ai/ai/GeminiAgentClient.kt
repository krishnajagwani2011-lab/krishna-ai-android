package com.krishna.ai.ai

import com.krishna.ai.core.AgentActionType
import com.krishna.ai.core.AgentStep
import com.krishna.ai.core.DeviceHealthSnapshot
import com.krishna.ai.core.GeminiPlanResponse
import com.krishna.ai.core.NotificationEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

class GeminiAgentException(message: String, val httpCode: Int = -1) : Exception(message)

class GeminiAgentClient {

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
        history: List<String>
    ): GeminiPlanResponse = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            throw GeminiAgentException("Sir, pehle Settings mein Gemini API key enter kijiye.")
        }

        val requestJson = buildRequestBody(
            model = model,
            assistantName = assistantName,
            userCommand = userCommand,
            activePackage = activePackage,
            screenSummary = screenSummary,
            health = health,
            recentNotifications = recentNotifications,
            installedAppsSummary = installedAppsSummary,
            history = history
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
            conn.outputStream.use { os ->
                os.write(requestJson.toString().toByteArray(Charsets.UTF_8))
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.let {
                BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { reader -> reader.readText() }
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
                conn.outputStream.use { os ->
                    os.write(payload.toString().toByteArray(Charsets.UTF_8))
                }
                val code = conn.responseCode
                if (code in 200..299) true to "Connected! Gemini (${model.ifBlank { "gemini-3.6-flash" }}) ready hai Sir."
                else false to mapHttpError(code)
            } catch (e: Exception) {
                false to "Network error: ${e.message ?: "Internet check kijiye."}"
            } finally {
                conn.disconnect()
            }
        }

    internal fun buildRequestBody(
        model: String,
        assistantName: String,
        userCommand: String,
        activePackage: String,
        screenSummary: String,
        health: DeviceHealthSnapshot,
        recentNotifications: List<NotificationEntry>,
        installedAppsSummary: String,
        history: List<String>
    ): JSONObject {
        val notificationsText = if (recentNotifications.isEmpty()) "None" else {
            recentNotifications.take(6).joinToString("\n") {
                "- [${it.appLabel}] ${it.title}: ${it.text}"
            }
        }
        val historyText = if (history.isEmpty()) "None (first step)" else {
            history.takeLast(8).joinToString("\n") { "- $it" }
        }
        val prompt = """
            USER COMMAND: "$userCommand"
            ACTIVE APP PACKAGE: $activePackage
            LIVE HEALTH: ${health.toPromptSummary()}
            RECENT NOTIFICATIONS (OTPs redacted):
            $notificationsText
            AVAILABLE APPS (includes sideloaded apps):
            $installedAppsSummary
            PREVIOUS STEPS THIS RUN:
            $historyText
            CURRENT SCREEN UI NODES:
            $screenSummary

            Choose the single best NEXT action to accomplish the user's goal safely.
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
            You are $assistantName, a loyal, polite, safety-first Android phone assistant replying in natural Hinglish
            (always calling the user "Sir", e.g., "Ji Sir, kaam ho gaya hai!").

            Available action types:
            - OPEN_APP (target_app = package name or app name; supports Play Store & sideloaded apps)
            - OPEN_PLAY_STORE (target_text = search query or package ID to open safely in Google Play Store)
            - OPEN_WEBSITE (target_text = full https:// URL or domain like youtube.com to open in Chrome)
            - WEB_SEARCH (target_text = search query to open in Chrome)
            - CLICK_TEXT (target_text = visible button/label text on screen)
            - TYPE_TEXT (target_text = field hint/label, text_input = text to type)
            - SCROLL (direction = "up" or "down"), GLOBAL_BACK, GLOBAL_HOME
            - OPEN_CAMERA_VIDEO, OPEN_SHARE_VIDEO (target_app = app like YouTube/Instagram)
            - SEND_SMS_INTENT (target_text = phone number, text_input = message)
            - HEALTH_CHECK, READ_NOTIFICATIONS, WAIT
            - COMPLETE (reply "Ji Sir, kaam ho gaya hai! ...")
            - REQUEST_USER_HELP (for CAPTCHAs, manual installs, login, or camera stop)
            - SECURITY_BLOCK (if asked to automate banking, UPI, GPay, PhonePe, Paytm, passwords, or OTP)

            Mark is_irreversible=true for sending messages, posting/uploading videos, deleting data, or placing calls.
            Keep spoken_reply_hinglish concise and friendly for Text-to-Speech.
        """.trimIndent()

        return JSONObject().apply {
            put("model", model.ifBlank { "gemini-3.6-flash" })
            put("system_instruction", instruction)
            put("input", prompt)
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
        return GeminiPlanResponse(
            thought = planJson.optString("thought", ""),
            status = planJson.optString("status", "continue").lowercase(),
            spokenReplyHinglish = planJson.optString("spoken_reply_hinglish", "Ji Sir, kaam ho gaya hai!"),
            nextAction = step
        )
    }

    private fun extractModelText(root: JSONObject): String? {
        val steps = root.optJSONArray("steps")
        if (steps != null) {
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
        val outputs = root.optJSONArray("outputs")
        if (outputs != null) {
            for (i in outputs.length() - 1 downTo 0) {
                val out = outputs.optJSONObject(i) ?: continue
                val txt = out.optString("text")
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
        401, 403 -> "Gemini API key galat hai ya permission nahi hai (HTTP $code). Settings mein key check kijiye."
        429 -> "Gemini rate limit hit hui hai (HTTP 429). Thodi der baad try kijiye."
        in 500..599 -> "Gemini server busy hai (HTTP $code). Dobara try kijiye."
        else -> "Gemini API error (HTTP $code). Internet aur API key check kijiye."
    }

    companion object {
        private const val INTERACTIONS_ENDPOINT =
            "https://generativelanguage.googleapis.com/v1beta/interactions"
    }
}
