package com.krishna.ai.firebase

import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInClient
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import com.krishna.ai.R
import com.krishna.ai.core.KrishnaRuntimeState
import com.krishna.ai.core.LogLevel
import com.krishna.ai.core.SecurityPolicy
import com.krishna.ai.data.KrishnaLocalDb
import com.krishna.ai.data.SecureSettingsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class AuthUserSession(
    val uid: String,
    val email: String,
    val displayName: String,
    val photoUrl: String,
    val idToken: String,
    val refreshToken: String,
    val expiresAtMs: Long
) {
    val firstName: String
        get() = displayName.trim().substringBefore(" ").ifBlank { "Krishna" }

    val isExpired: Boolean
        get() = System.currentTimeMillis() >= expiresAtMs - 60_000L
}

/**
 * Official Google Sign-In (`play-services-auth`) + Firebase Auth REST token exchange
 * + owner-only Firestore Enterprise REST sync (`krishna-ai-db`).
 *
 * Avoids bundling heavy native gRPC Firestore binaries (keeping APK small & 16 KB page aligned)
 * while strictly enforcing Firebase Auth ID tokens (`Authorization: Bearer <idToken>`) and
 * Firestore Security Rules.
 */
class FirebaseAuthSyncManager(
    private val context: Context,
    private val settings: SecureSettingsStore
) {
    private val projectId: String = context.getString(R.string.firebase_project_id)
    private val databaseId: String = context.getString(R.string.firebase_database_id)
    private val webApiKey: String = context.getString(R.string.firebase_api_key)
    private val webClientId: String = context.getString(R.string.google_web_client_id)

    private val _session = MutableStateFlow<AuthUserSession?>(loadSavedSession())
    val session: StateFlow<AuthUserSession?> = _session.asStateFlow()

    private val _syncStatus = MutableStateFlow("Cloud Sync: Ready")
    val syncStatus: StateFlow<String> = _syncStatus.asStateFlow()

    val isConfigured: Boolean
        get() = projectId.isNotBlank() && webApiKey.isNotBlank() && webClientId.isNotBlank()

    fun getGoogleSignInClient(): GoogleSignInClient {
        val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestEmail()
            .requestProfile()
            .apply {
                if (webClientId.isNotBlank()) requestIdToken(webClientId)
            }
            .build()
        return GoogleSignIn.getClient(context, gso)
    }

    fun getSignInIntent(): Intent = getGoogleSignInClient().signInIntent

    suspend fun handleGoogleSignInResult(data: Intent?): Result<AuthUserSession> = withContext(Dispatchers.IO) {
        runCatching {
            val task = GoogleSignIn.getSignedInAccountFromIntent(data)
            val account = task.getResult(ApiException::class.java)
            val googleIdToken = account.idToken
                ?: error("Google ID token nahi mila. Firebase SHA-1 aur Web Client ID check karein.")
            if (!isConfigured) {
                error("Firebase config missing hai iss build mein.")
            }
            val session = exchangeGoogleTokenForFirebase(
                googleIdToken = googleIdToken,
                fallbackEmail = account.email.orEmpty(),
                fallbackName = account.displayName.orEmpty(),
                fallbackPhoto = account.photoUrl?.toString().orEmpty()
            )
            saveSession(session)
            _session.value = session
            upsertUserProfile(session)
            KrishnaRuntimeState.addLog("AUTH", "Signed in as ${session.email}", LogLevel.OK)
            session
        }
    }

    suspend fun ensureFreshSession(): AuthUserSession? = withContext(Dispatchers.IO) {
        val current = _session.value ?: return@withContext null
        if (!current.isExpired) return@withContext current
        if (current.refreshToken.isBlank() || webApiKey.isBlank()) return@withContext current
        runCatching {
            val refreshed = refreshFirebaseToken(current)
            saveSession(refreshed)
            _session.value = refreshed
            refreshed
        }.getOrElse { current }
    }

    fun signOut() {
        runCatching { getGoogleSignInClient().signOut() }
        settings.clearAuthSession()
        _session.value = null
        _syncStatus.value = "Signed out"
        KrishnaRuntimeState.addLog("AUTH", "Signed out from Google", LogLevel.INFO)
    }

    suspend fun syncAllWithCloud(localDb: KrishnaLocalDb, profileId: String = "JARVIS"): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val active = ensureFreshSession() ?: error("Please sign in with Google first.")
                _syncStatus.value = "Syncing..."
                upsertUserProfile(active)

                var pushed = 0
                val safeProfileId = profileId.trim().ifBlank { "JARVIS" }.take(40)
                localDb.getMemories(profileId = profileId).take(60).forEach { mem ->
                    val cleanKey = mem.key.trim()
                    val cleanVal = mem.value.trim()
                    val cleanCat = mem.category.trim().ifBlank { "personal" }
                    if (cleanKey.isNotEmpty() && cleanVal.isNotEmpty() &&
                        !SecurityPolicy.containsSensitiveSecret(cleanVal) &&
                        !SecurityPolicy.containsSensitiveSecret(cleanKey)
                    ) {
                        val docId = "mem_${mem.id}"
                        val fields = JSONObject()
                            .put("ownerId", strVal(active.uid))
                            .put("category", strVal(cleanCat.take(60)))
                            .put("key", strVal(cleanKey.take(120)))
                            .put("value", strVal(cleanVal.take(2000)))
                            .put("profileId", strVal(safeProfileId))
                            .put("updatedAt", tsVal(mem.updatedAtMs))
                        if (patchFirestoreDoc("users/${active.uid}/memories/$docId", fields, active.idToken)) pushed++
                    }
                }
                localDb.getNotes(profileId = profileId).take(60).forEach { note ->
                    val cleanTitle = note.title.trim()
                    if (cleanTitle.isNotEmpty() &&
                        !SecurityPolicy.containsSensitiveSecret(cleanTitle) &&
                        !SecurityPolicy.containsSensitiveSecret(note.body)
                    ) {
                        val docId = "note_${note.id}"
                        val fields = JSONObject()
                            .put("ownerId", strVal(active.uid))
                            .put("title", strVal(cleanTitle.take(200)))
                            .put("body", strVal(note.body.take(8000)))
                            .put("profileId", strVal(safeProfileId))
                            .put("updatedAt", tsVal(note.createdAtMs))
                        if (patchFirestoreDoc("users/${active.uid}/notes/$docId", fields, active.idToken)) pushed++
                    }
                }

                // Pull cloud records that are missing locally (non-destructive merge by key/title)
                var pulled = 0
                val existingMemKeys = localDb.getMemories(profileId = profileId).map { it.key.lowercase() }.toSet()
                listFirestoreDocs("users/${active.uid}/memories", active.idToken).forEach { fields ->
                    val key = fields.optJSONObject("key")?.optString("stringValue").orEmpty()
                    val value = fields.optJSONObject("value")?.optString("stringValue").orEmpty()
                    val cat = fields.optJSONObject("category")?.optString("stringValue").orEmpty().ifBlank { "personal" }
                    if (key.isNotBlank() && value.isNotBlank() && key.lowercase() !in existingMemKeys) {
                        if (localDb.saveMemory(cat, key, value, profileId = profileId) > 0L) {
                            pulled++
                        }
                    }
                }
                val existingTitles = localDb.getNotes(profileId = profileId).map { it.title.lowercase() }.toSet()
                listFirestoreDocs("users/${active.uid}/notes", active.idToken).forEach { fields ->
                    val title = fields.optJSONObject("title")?.optString("stringValue").orEmpty()
                    val body = fields.optJSONObject("body")?.optString("stringValue").orEmpty()
                    if (title.isNotBlank() && title.lowercase() !in existingTitles) {
                        localDb.addNote(title, body, profileId = profileId)
                        pulled++
                    }
                }

                val summary = "Cloud synced ($pushed pushed, $pulled pulled)"
                _syncStatus.value = summary
                KrishnaRuntimeState.addLog("SYNC", summary, LogLevel.OK)
                summary
            }.onFailure { err ->
                val msg = "Sync failed: ${err.message}"
                _syncStatus.value = msg
                KrishnaRuntimeState.addLog("SYNC", msg, LogLevel.WARN)
            }
        }

    private fun upsertUserProfile(session: AuthUserSession) {
        val fields = JSONObject()
            .put("uid", strVal(session.uid))
            .put("displayName", strVal(session.displayName.trim().take(120).ifBlank { "Krishna" }))
            .put("assistantName", strVal(settings.assistantName.trim().take(60).ifBlank { "KRISHNA AI" }))
            .put("updatedAt", tsVal(System.currentTimeMillis()))
        val cleanEmail = session.email.trim()
        if (cleanEmail.isNotEmpty() && cleanEmail.length <= 320) {
            fields.put("email", strVal(cleanEmail))
        }
        val cleanPhoto = session.photoUrl.trim()
        if ((cleanPhoto.startsWith("https://") || cleanPhoto.startsWith("http://")) &&
            cleanPhoto.none { it.isWhitespace() } &&
            cleanPhoto.length <= 2048
        ) {
            fields.put("photoUrl", strVal(cleanPhoto))
        }
        runCatching { patchFirestoreDoc("users/${session.uid}", fields, session.idToken) }
    }

    private fun exchangeGoogleTokenForFirebase(
        googleIdToken: String,
        fallbackEmail: String,
        fallbackName: String,
        fallbackPhoto: String
    ): AuthUserSession {
        val url = "https://identitytoolkit.googleapis.com/v1/accounts:signInWithIdp?key=$webApiKey"
        val encodedToken = java.net.URLEncoder.encode(googleIdToken, "UTF-8")
        val body = JSONObject()
            .put("postBody", "id_token=$encodedToken&providerId=google.com")
            .put("requestUri", "http://localhost")
            .put("returnSecureToken", true)
            .toString()
        val obj = postJson(url, body)
        val expiresSec = obj.optString("expiresIn", "3600").toLongOrNull() ?: 3600L
        return AuthUserSession(
            uid = obj.getString("localId"),
            email = obj.optString("email", fallbackEmail),
            displayName = obj.optString("displayName", fallbackName).ifBlank { fallbackEmail.substringBefore("@") },
            photoUrl = obj.optString("photoUrl", fallbackPhoto),
            idToken = obj.getString("idToken"),
            refreshToken = obj.optString("refreshToken", ""),
            expiresAtMs = System.currentTimeMillis() + expiresSec * 1000L
        )
    }

    private fun refreshFirebaseToken(old: AuthUserSession): AuthUserSession {
        val url = "https://securetoken.googleapis.com/v1/token?key=$webApiKey"
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 8_000
            readTimeout = 10_000
            setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
        }
        try {
            val encodedRefresh = java.net.URLEncoder.encode(old.refreshToken, "UTF-8")
            val form = "grant_type=refresh_token&refresh_token=$encodedRefresh"
            conn.outputStream.use { it.write(form.toByteArray(Charsets.UTF_8)) }
            val raw = readResponse(conn)
            val obj = JSONObject(raw)
            val expiresSec = obj.optString("expires_in", "3600").toLongOrNull() ?: 3600L
            return old.copy(
                idToken = obj.getString("id_token"),
                refreshToken = obj.optString("refresh_token", old.refreshToken),
                expiresAtMs = System.currentTimeMillis() + expiresSec * 1000L
            )
        } finally {
            conn.disconnect()
        }
    }

    private fun patchFirestoreDoc(path: String, fields: JSONObject, idToken: String): Boolean {
        val url = "https://firestore.googleapis.com/v1/projects/$projectId/databases/$databaseId/documents/$path"
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "PATCH"
            doOutput = true
            connectTimeout = 8_000
            readTimeout = 12_000
            setRequestProperty("Authorization", "Bearer $idToken")
            setRequestProperty("Content-Type", "application/json")
        }
        try {
            val payload = JSONObject().put("fields", fields).toString()
            conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            if (code !in 200..299) {
                val errBody = conn.errorStream?.let { BufferedReader(InputStreamReader(it)).use { r -> r.readText() } }.orEmpty()
                throw RuntimeException("{\"operationType\":\"write\",\"path\":\"$path\",\"httpCode\":$code,\"error\":\"${errBody.take(180).replace("\"", "'")}\"}")
            }
            return true
        } finally {
            conn.disconnect()
        }
    }

    private fun listFirestoreDocs(collectionPath: String, idToken: String): List<JSONObject> {
        val url = "https://firestore.googleapis.com/v1/projects/$projectId/databases/$databaseId/documents/$collectionPath?pageSize=50"
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8_000
            readTimeout = 12_000
            setRequestProperty("Authorization", "Bearer $idToken")
        }
        try {
            val code = conn.responseCode
            if (code == 404) return emptyList()
            val raw = readResponse(conn)
            val arr = JSONObject(raw).optJSONArray("documents") ?: return emptyList()
            return buildList {
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.optJSONObject("fields")?.let { add(it) }
                }
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun postJson(url: String, body: String): JSONObject {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 8_000
            readTimeout = 12_000
            setRequestProperty("Content-Type", "application/json")
        }
        try {
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            return JSONObject(readResponse(conn))
        } finally {
            conn.disconnect()
        }
    }

    private fun readResponse(conn: HttpURLConnection): String {
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val text = stream?.let { BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { r -> r.readText() } }.orEmpty()
        if (code !in 200..299) error("HTTP $code: ${text.take(200)}")
        return text
    }

    private fun loadSavedSession(): AuthUserSession? {
        val uid = settings.authUid
        val tok = settings.authIdToken
        if (uid.isBlank() || tok.isBlank()) return null
        return AuthUserSession(
            uid = uid,
            email = settings.authEmail,
            displayName = settings.authDisplayName,
            photoUrl = settings.authPhotoUrl,
            idToken = tok,
            refreshToken = settings.authRefreshToken,
            expiresAtMs = settings.authExpiresAtMs
        )
    }

    private fun saveSession(s: AuthUserSession) {
        settings.authUid = s.uid
        settings.authEmail = s.email
        settings.authDisplayName = s.displayName
        settings.authPhotoUrl = s.photoUrl
        settings.authIdToken = s.idToken
        settings.authRefreshToken = s.refreshToken
        settings.authExpiresAtMs = s.expiresAtMs
    }

    private fun strVal(v: String) = JSONObject().put("stringValue", v)
    private fun tsVal(ms: Long) = JSONObject().put("timestampValue", formatRfc3339(ms))

    private fun formatRfc3339(ms: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date(ms))
    }
}
