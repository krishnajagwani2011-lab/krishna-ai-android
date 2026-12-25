package com.krishna.ai.ai

import com.krishna.ai.core.AgentActionType
import com.krishna.ai.core.AgentStep
import com.krishna.ai.core.AiMode
import com.krishna.ai.core.ChatMessage
import com.krishna.ai.core.DeviceHealthSnapshot
import com.krishna.ai.core.GeminiPlanResponse
import com.krishna.ai.core.KrishnaRuntimeState
import com.krishna.ai.core.NotificationEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.util.Calendar

/**
 * Connects to either:
 *  - Node.js Gateway (`backend/server.js`: `GET /health`, `POST /v1/chat`)
 *  - Personal FastAPI Server (`max-jarvis-api/main.py`: `GET /health` or `GET /`, `POST /v1/chat` or fallback `POST /ask`)
 *
 * Includes HTTPS enforcement (loopback allowed for local testing), Bearer token auth,
 * transient timeout/5xx retry, readable Hinglish errors, and honest live server status reporting.
 * Keeps all AI API keys strictly on the server — NEVER inside the Android APK.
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
        val baseUrl = validateBaseUrl(baseUrlProvider())
            ?: throw GeminiAgentException("Settings mein valid Backend URL enter kijiye (https://... ya localhost).")

        val gatewayBody = JSONObject().apply {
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

        val chatResult = postWithRetry("$baseUrl/v1/chat", gatewayBody.toString())
        if (chatResult.code == 404) {
            // Backward compatibility: older personal FastAPI servers that only implement POST /ask
            val memoriesList = memoriesSummary.lines()
                .map { it.removePrefix("- ").trim() }
                .filter { it.isNotBlank() }
                .take(15)
            val askBody = JSONObject().apply {
                put("message", userCommand)
                put("battery", health.batteryPercent.coerceIn(0, 100))
                put("hour", Calendar.getInstance().get(Calendar.HOUR_OF_DAY))
                put("user_name", "Krishna")
                put("memories", JSONArray(memoriesList))
            }
            val askRes = postWithRetry("$baseUrl/ask", askBody.toString())
            if (askRes.code !in 200..299) {
                throw GeminiAgentException(formatHttpError(askRes.code, askRes.body), askRes.code)
            }
            val obj = JSONObject(askRes.body)
            val reply = obj.optString("reply", "").ifBlank { "Server se empty reply mila." }
            val engine = obj.optString("engine", "server")
            KrishnaRuntimeState.setBackendStatus("Server OK ($engine)")
            return@withContext GeminiPlanResponse(
                thought = "Personal server /ask ($engine)",
                status = "done",
                spokenReplyHinglish = reply,
                nextAction = AgentStep(AgentActionType.COMPLETE, reason = "Answered via /ask ($engine)")
            )
        }

        if (chatResult.code !in 200..299) {
            KrishnaRuntimeState.setBackendStatus("Server HTTP ${chatResult.code}")
            throw GeminiAgentException(formatHttpError(chatResult.code, chatResult.body), chatResult.code)
        }

        val wrapper = JSONObject(chatResult.body)
        val engine = wrapper.optString("engine", "").ifBlank { "gateway" }
        KrishnaRuntimeState.setBackendStatus("Server OK ($engine)")
        val planObj = wrapper.optJSONObject("plan")
        if (planObj != null) {
            parser.parsePlanFromResponseJson(
                JSONObject().put("outputs", JSONArray().put(JSONObject().put("text", planObj.toString()))).toString()
            )
        } else {
            parser.parsePlanFromResponseJson(chatResult.body)
        }
    }

    override suspend fun testConnection(): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val baseUrl = validateBaseUrl(baseUrlProvider())
            ?: return@withContext false to "Valid Backend URL enter kijiye (https://... ya http://127.0.0.1:8080)."
        runCatching {
            var res = httpGet("$baseUrl/health")
            if (res.code == 404) {
                res = httpGet("$baseUrl/")
            }
            if (res.code !in 200..299) {
                val msg = formatHttpError(res.code, res.body)
                KrishnaRuntimeState.setBackendStatus("Server Error (${res.code})")
                return@runCatching false to msg
            }
            val obj = runCatching { JSONObject(res.body) }.getOrNull()
            val activeEngines = buildList {
                if (obj?.optBoolean("gemini_configured", false) == true) add("Gemini")
                if (obj?.optBoolean("groq_backup_configured", false) == true) add("Groq")
                if (obj?.optBoolean("openrouter_backup_configured", false) == true) add("OpenRouter")
            }
            val authState = if (obj?.optBoolean("auth_enabled", false) == true) "Bearer ON" else "Bearer OFF"
            val summary = if (activeEngines.isNotEmpty()) {
                "Server LIVE (${activeEngines.joinToString(" → ")} | $authState)"
            } else {
                "Backend Gateway LIVE! ($authState)"
            }
            KrishnaRuntimeState.setBackendStatus("Online ✓")
            true to summary
        }.getOrElse { err ->
            val readable = formatNetworkError(err)
            KrishnaRuntimeState.setBackendStatus("Offline")
            false to readable
        }
    }

    private suspend fun postWithRetry(url: String, jsonBody: String): HttpResult {
        var lastError: Throwable? = null
        for (attempt in 1..2) {
            try {
                val res = httpPost(url, jsonBody)
                if (res.code in 500..599 && attempt < 2) {
                    delay(600L)
                    continue
                }
                return res
            } catch (e: SocketTimeoutException) {
                lastError = e
                if (attempt < 2) delay(600L)
            } catch (e: Exception) {
                lastError = e
                break
            }
        }
        throw GeminiAgentException(formatNetworkError(lastError ?: RuntimeException("Network error")))
    }

    private fun httpGet(url: String): HttpResult {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = HEALTH_TIMEOUT_MS
            val token = authTokenProvider().trim()
            if (token.isNotEmpty()) setRequestProperty("Authorization", "Bearer $token")
        }
        return try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.let { BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { r -> r.readText() } }.orEmpty()
            HttpResult(code, body)
        } finally {
            conn.disconnect()
        }
    }

    private fun httpPost(url: String, jsonBody: String): HttpResult {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = CHAT_TIMEOUT_MS
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            val token = authTokenProvider().trim()
            if (token.isNotEmpty()) setRequestProperty("Authorization", "Bearer $token")
        }
        return try {
            conn.outputStream.use { it.write(jsonBody.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.let { BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { r -> r.readText() } }.orEmpty()
            HttpResult(code, body)
        } finally {
            conn.disconnect()
        }
    }

    private data class HttpResult(val code: Int, val body: String)

    companion object {
        private const val CONNECT_TIMEOUT_MS = 10_000
        private const val HEALTH_TIMEOUT_MS = 8_000
        private const val CHAT_TIMEOUT_MS = 28_000

        fun validateBaseUrl(raw: String): String? {
            val clean = raw.trim().trimEnd('/')
            if (clean.isEmpty() || clean.contains(' ')) return null
            val lower = clean.lowercase()
            return if (
                lower.startsWith("https://") ||
                lower.startsWith("http://127.0.0.1") ||
                lower.startsWith("http://localhost") ||
                lower.startsWith("http://10.0.2.2")
            ) clean else null
        }

        fun formatHttpError(code: Int, rawBody: String): String = when (code) {
            401, 403 -> "Server Auth fail (HTTP $code): Settings mein Bearer Token (MAX_API_TOKEN) check kijiye."
            404 -> "Endpoint nahi mila (HTTP 404): Backend URL check karein (/health, /v1/chat ya /ask)."
            429 -> "Rate limit hit (HTTP 429): Thodi der baad retry karein ya Groq/OpenRouter backup key server par add karein."
            502, 503 -> "Server provider fail (HTTP $code): Server env keys/quota check kijiye. ${rawBody.take(90)}"
            else -> "Server HTTP $code: ${rawBody.take(120)}"
        }

        fun formatNetworkError(err: Throwable): String = when (err) {
            is SocketTimeoutException -> "Server timeout — network slow hai ya server cold-start ho raha hai. Dobara try karein."
            is UnknownHostException -> "Server host nahi mila — Backend URL ki spelling aur internet check karein."
            else -> "Server unreachable: ${err.message ?: "URL check kijiye."}"
        }
    }
}
