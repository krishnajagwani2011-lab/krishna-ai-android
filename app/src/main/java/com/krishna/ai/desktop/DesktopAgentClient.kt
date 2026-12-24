package com.krishna.ai.desktop

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

data class PairingConfig(
    val url: String,
    val token: String,
    val deviceName: String = "KRISHNA-PC"
)

data class PcStatus(
    val os: String,
    val deviceName: String,
    val version: String,
    val approvedRootName: String,
    val activeTasks: Int,
    val allowedApps: List<String>,
    val allowedChecks: List<String>
)

data class PcTaskInfo(
    val id: String,
    val check: String,
    val status: String,
    val progress: Int,
    val output: String,
    val exitCode: Int?
)

data class PcFileEntry(
    val name: String,
    val relPath: String,
    val isDir: Boolean,
    val sizeBytes: Long
)

/**
 * Authenticated HTTP client for the companion Windows/Cross-Platform Desktop Agent (`desktop-agent/agent.py`).
 * Enforces HTTPS (or loopback http://127.0.0.1 / localhost over adb reverse) and Bearer pairing token auth.
 */
class DesktopAgentClient {

    fun parsePairingJson(raw: String): PairingConfig? = runCatching {
        val obj = JSONObject(raw.trim())
        val url = obj.optString("url").trim().trimEnd('/')
        val token = obj.optString("token").trim()
        val device = obj.optString("deviceName").trim().ifBlank { "KRISHNA-PC" }
        if (!isSafeAgentUrl(url) || token.length < 12) return null
        PairingConfig(url, token, device)
    }.getOrNull()

    fun isSafeAgentUrl(rawUrl: String): Boolean {
        val clean = rawUrl.trim().trimEnd('/').lowercase()
        return clean.startsWith("https://") ||
            clean.startsWith("http://127.0.0.1") ||
            clean.startsWith("http://localhost")
    }

    suspend fun fetchStatus(baseUrl: String, token: String): Result<PcStatus> =
        requestJson("GET", baseUrl, token, "/status", null).mapCatching { obj ->
            PcStatus(
                os = obj.optString("os", "Unknown"),
                deviceName = obj.optString("deviceName", "PC"),
                version = obj.optString("version", ""),
                approvedRootName = obj.optString("approvedRootName", ""),
                activeTasks = obj.optInt("activeTasks", 0),
                allowedApps = obj.optJSONArray("allowedApps").toStringList(),
                allowedChecks = obj.optJSONArray("allowedChecks").toStringList()
            )
        }

    suspend fun openApp(baseUrl: String, token: String, appKey: String): Result<String> =
        requestJson("POST", baseUrl, token, "/open-app", JSONObject().put("app", appKey))
            .mapCatching { it.optString("app", appKey) }

    suspend fun openUrl(baseUrl: String, token: String, url: String): Result<String> =
        requestJson("POST", baseUrl, token, "/open-url", JSONObject().put("url", url))
            .mapCatching { it.optString("url", url) }

    suspend fun listFiles(baseUrl: String, token: String, dir: String = ""): Result<List<PcFileEntry>> =
        requestJson("POST", baseUrl, token, "/list-files", JSONObject().put("dir", dir)).mapCatching { obj ->
            val arr = obj.optJSONArray("entries") ?: JSONArray()
            buildList {
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    add(
                        PcFileEntry(
                            name = item.optString("name"),
                            relPath = item.optString("relPath", item.optString("name")),
                            isDir = item.optBoolean("isDir", false),
                            sizeBytes = item.optLong("sizeBytes", 0L)
                        )
                    )
                }
            }
        }

    suspend fun readFile(baseUrl: String, token: String, relPath: String): Result<String> =
        requestJson("POST", baseUrl, token, "/read-file", JSONObject().put("path", relPath))
            .mapCatching { it.optString("content", "") }

    suspend fun startTask(baseUrl: String, token: String, checkName: String): Result<PcTaskInfo> =
        requestJson("POST", baseUrl, token, "/tasks/start", JSONObject().put("check", checkName))
            .mapCatching { parseTask(it.getJSONObject("task")) }

    suspend fun listTasks(baseUrl: String, token: String): Result<List<PcTaskInfo>> =
        requestJson("GET", baseUrl, token, "/tasks", null).mapCatching { obj ->
            val arr = obj.optJSONArray("tasks") ?: JSONArray()
            buildList {
                for (i in 0 until arr.length()) {
                    val t = arr.optJSONObject(i) ?: continue
                    add(parseTask(t))
                }
            }
        }

    suspend fun cancelTask(baseUrl: String, token: String, taskId: String): Result<PcTaskInfo> =
        requestJson("POST", baseUrl, token, "/tasks/$taskId/cancel", JSONObject())
            .mapCatching { parseTask(it.getJSONObject("task")) }

    suspend fun disconnect(baseUrl: String, token: String): Result<Boolean> =
        requestJson("POST", baseUrl, token, "/disconnect", JSONObject())
            .mapCatching { it.optBoolean("disconnected", true) }

    private fun parseTask(obj: JSONObject): PcTaskInfo = PcTaskInfo(
        id = obj.optString("id"),
        check = obj.optString("check"),
        status = obj.optString("status"),
        progress = obj.optInt("progress", 0),
        output = obj.optString("output", ""),
        exitCode = if (obj.has("exitCode") && !obj.isNull("exitCode")) obj.optInt("exitCode") else null
    )

    private fun JSONArray?.toStringList(): List<String> {
        if (this == null) return emptyList()
        return buildList {
            for (i in 0 until length()) {
                add(optString(i))
            }
        }
    }

    private suspend fun requestJson(
        method: String,
        baseUrl: String,
        token: String,
        path: String,
        body: JSONObject?
    ): Result<JSONObject> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = baseUrl.trim().trimEnd('/')
            require(isSafeAgentUrl(clean)) {
                "Use https:// or adb-reversed http://127.0.0.1:8787"
            }
            require(token.trim().isNotEmpty()) { "Pairing token required." }

            val conn = (URL("$clean$path").openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = 6_000
                readTimeout = 10_000
                setRequestProperty("Authorization", "Bearer ${token.trim()}")
                setRequestProperty("Accept", "application/json")
                if (body != null) {
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                }
            }
            try {
                if (body != null) {
                    conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                }
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val raw = stream?.let { BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { r -> r.readText() } }.orEmpty()
                if (code !in 200..299) {
                    val err = runCatching { JSONObject(raw).optString("error") }.getOrNull().orEmpty()
                    error(err.ifBlank { "PC Agent HTTP $code" })
                }
                JSONObject(raw.ifBlank { "{}" })
            } finally {
                conn.disconnect()
            }
        }
    }
}
