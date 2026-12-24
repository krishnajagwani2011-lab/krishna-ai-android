package com.krishna.ai.ai

import com.krishna.ai.core.AiMode
import com.krishna.ai.core.ChatMessage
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

/**
 * Connects to the self-hosted Cloud Run / Node.js Backend Gateway (`backend/server.js`).
 * Keeps Gemini API keys strictly on the server — NEVER inside the Android APK.
 */
class BackendGatewayProvider(
    private val baseUrlProvider: () -> String,
    private val authTokenProvider: () -> String,
    private val modelProvider: () -> String,
    private val parser: GeminiAgentClient
) : AiProvider {

    override val providerName: String = "Secure Backend Gateway"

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
    ): GeminiPlanResponse = withContext(Dispatchers.IO) {
        val baseUrl = baseUrlProvider().trim().trimEnd('/')
        if (!baseUrl.startsWith("https://") && !baseUrl.startsWith("http://")) {
            throw GeminiAgentException("Settings mein valid Backend Gateway URL enter kijiye.")
        }

        val body = JSONObject().apply {
            put("mode", mode.name)
            put("model", modelProvider())
            put("assistantName", assistantName)
            put("personalityHint", personalityHint)
            put("userCommand", userCommand)
            put("activePackage", activePackage)
            put("screenSummary", screenSummary)
            put("healthSummary", health.toPromptSummary())
            put("memoriesSummary", memoriesSummary)
            put("installedAppsSummary", installedAppsSummary)
            put("chatHistory", JSONArray().apply {
                chatHistory.takeLast(8).forEach {
                    put(JSONObject().put("role", it.role).put("content", it.content))
                }
            })
            put("stepHistory", JSONArray(stepHistory.takeLast(8)))
            if (!imageBase64.isNullOrBlank()) {
                put("imageBase64", imageBase64)
                put("imageMimeType", imageMimeType ?: "image/jpeg")
            }
        }

        val conn = (URL("$baseUrl/v1/chat").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 12_000
            readTimeout = 30_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            val token = authTokenProvider().trim()
            if (token.isNotEmpty()) setRequestProperty("Authorization", "Bearer $token")
        }
        try {
            conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val raw = stream?.let { BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { r -> r.readText() } }.orEmpty()
            if (code !in 200..299) throw GeminiAgentException("Backend error (HTTP $code): ${raw.take(120)}", code)
            val wrapper = JSONObject(raw)
            val planObj = wrapper.optJSONObject("plan")
            if (planObj != null) {
                parser.parsePlanFromResponseJson(
                    JSONObject().put("outputs", JSONArray().put(JSONObject().put("text", planObj.toString()))).toString()
                )
            } else {
                parser.parsePlanFromResponseJson(raw)
            }
        } finally {
            conn.disconnect()
        }
    }

    override suspend fun testConnection(): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val baseUrl = baseUrlProvider().trim().trimEnd('/')
        if (!baseUrl.startsWith("https://") && !baseUrl.startsWith("http://")) {
            return@withContext false to "Valid Backend URL enter kijiye (https://...)."
        }
        runCatching {
            val conn = (URL("$baseUrl/health").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8_000
                readTimeout = 8_000
            }
            try {
                val code = conn.responseCode
                if (code in 200..299) true to "Backend Gateway online & healthy!"
                else false to "Backend HTTP $code"
            } finally {
                conn.disconnect()
            }
        }.getOrElse {
            false to "Backend unreachable: ${it.message ?: "URL check kijiye."}"
        }
    }
}
