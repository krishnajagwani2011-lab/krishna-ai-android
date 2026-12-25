package com.krishna.ai.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

data class MaxBrainReply(
    val reply: String,
    val engine: String
)

/**
 * Lightweight client for the optional `max-jarvis-api` FastAPI `/ask` endpoint
 * (Gemini primary + Groq automatic backup). Strictly HTTPS (loopback allowed for local testing).
 */
class MaxBrainClient(
    private val baseUrlProvider: () -> String,
    private val bearerTokenProvider: () -> String = { "" }
) {
    suspend fun ask(
        message: String,
        battery: Int,
        hour: Int,
        userName: String = "Krishna",
        memories: List<String> = emptyList()
    ): Result<MaxBrainReply> =
        withContext(Dispatchers.IO) {
            runCatching {
                val base = baseUrlProvider().trim().trimEnd('/')
                require(base.startsWith("https://") || base.startsWith("http://127.0.0.1") || base.startsWith("http://localhost")) {
                    "Backend URL must use https://"
                }
                val conn = (URL("$base/ask").openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    doOutput = true
                    connectTimeout = 8_000
                    readTimeout = 20_000
                    setRequestProperty("Content-Type", "application/json")
                    val tok = bearerTokenProvider().trim()
                    if (tok.isNotEmpty()) setRequestProperty("Authorization", "Bearer $tok")
                }
                try {
                    val memArray = org.json.JSONArray().apply {
                        memories.take(15).forEach { put(it.take(240)) }
                    }
                    val payload = JSONObject()
                        .put("message", message)
                        .put("battery", battery.coerceIn(0, 100))
                        .put("hour", hour.coerceIn(0, 23))
                        .put("user_name", userName.ifBlank { "Krishna" })
                        .put("memories", memArray)
                    conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
                    val code = conn.responseCode
                    val raw = (if (code in 200..299) conn.inputStream else conn.errorStream)
                        ?.let { BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { r -> r.readText() } }
                        .orEmpty()
                    if (code !in 200..299) error("MAX API HTTP $code: ${raw.take(160)}")
                    val obj = JSONObject(raw)
                    MaxBrainReply(
                        reply = obj.optString("reply", "").ifBlank { "Koi reply nahi mila." },
                        engine = obj.optString("engine", "unknown")
                    )
                } finally {
                    conn.disconnect()
                }
            }
        }
}
