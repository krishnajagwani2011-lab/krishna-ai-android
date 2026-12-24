package com.krishna.ai.smarthome

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

data class SmartDeviceState(
    val entityId: String,
    val friendlyName: String,
    val state: String,
    val domain: String
)

/**
 * Optional real Home Assistant REST API client.
 * Only operates when the user explicitly configures a server URL and Long-Lived Access Token.
 */
class HomeAssistantClient {

    suspend fun fetchDevices(baseUrl: String, token: String): Result<List<SmartDeviceState>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val cleanUrl = baseUrl.trim().trimEnd('/')
                require(cleanUrl.startsWith("https://") || cleanUrl.startsWith("http://")) {
                    "Valid Home Assistant URL enter kijiye (https://...)."
                }
                require(token.isNotBlank()) { "Home Assistant access token enter kijiye." }

                val conn = (URL("$cleanUrl/api/states").openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 8_000
                    readTimeout = 10_000
                    setRequestProperty("Authorization", "Bearer ${token.trim()}")
                }
                try {
                    val code = conn.responseCode
                    if (code !in 200..299) error("Home Assistant HTTP $code")
                    val raw = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { it.readText() }
                    val arr = JSONArray(raw)
                    val out = mutableListOf<SmartDeviceState>()
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val entityId = obj.optString("entity_id")
                        val domain = entityId.substringBefore('.')
                        if (domain !in setOf("light", "switch", "media_player", "climate", "sensor")) continue
                        val name = obj.optJSONObject("attributes")?.optString("friendly_name").orEmpty().ifBlank { entityId }
                        out += SmartDeviceState(entityId, name, obj.optString("state"), domain)
                    }
                    out.take(30)
                } finally {
                    conn.disconnect()
                }
            }
        }

    suspend fun callService(
        baseUrl: String,
        token: String,
        domain: String,
        service: String,
        entityId: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanUrl = baseUrl.trim().trimEnd('/')
            require(cleanUrl.startsWith("https://") || cleanUrl.startsWith("http://")) {
                "Invalid Home Assistant URL."
            }
            require(token.isNotBlank()) { "Access token missing." }
            val body = JSONObject().put("entity_id", entityId).toString()
            val conn = (URL("$cleanUrl/api/services/$domain/$service").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 8_000
                readTimeout = 10_000
                setRequestProperty("Authorization", "Bearer ${token.trim()}")
                setRequestProperty("Content-Type", "application/json")
            }
            try {
                conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                if (code !in 200..299) error("Home Assistant HTTP $code")
                "OK:$domain.$service($entityId)"
            } finally {
                conn.disconnect()
            }
        }
    }
}
