package com.krishna.ai.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.krishna.ai.core.AiMode
import com.krishna.ai.core.ChatMessage
import com.krishna.ai.core.CommandHistoryEntry
import com.krishna.ai.core.MemoryEntry
import com.krishna.ai.core.NoteEntry
import com.krishna.ai.core.ReminderEntry
import com.krishna.ai.core.SecurityPolicy
import com.krishna.ai.core.VoiceAlias
import org.json.JSONArray
import org.json.JSONObject

/**
 * Persistent on-device SQLite storage (DB v2) with **strict per-profile isolation** (`profile_id`)
 * so Mummy AI, Papa AI, Sister AI, Brother AI, Universal AI, and My Personal JARVIS never mix
 * memories, chats, or notes unless explicitly switched.
 * Refuses to persist API keys, passwords, tokens, OTPs, or card numbers as conversational memory.
 */
class KrishnaLocalDb(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DB_NAME, null, DB_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE chat_messages (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                role TEXT NOT NULL,
                content TEXT NOT NULL,
                mode TEXT NOT NULL,
                timestamp_ms INTEGER NOT NULL,
                sources_json TEXT NOT NULL DEFAULT '',
                profile_id TEXT NOT NULL DEFAULT 'JARVIS'
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE memories (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                category TEXT NOT NULL,
                mem_key TEXT NOT NULL,
                mem_value TEXT NOT NULL,
                updated_at_ms INTEGER NOT NULL,
                profile_id TEXT NOT NULL DEFAULT 'JARVIS'
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE notes (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                title TEXT NOT NULL,
                body TEXT NOT NULL,
                created_at_ms INTEGER NOT NULL,
                profile_id TEXT NOT NULL DEFAULT 'JARVIS'
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE reminders (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                title TEXT NOT NULL,
                trigger_at_ms INTEGER NOT NULL,
                repeat_daily INTEGER NOT NULL DEFAULT 0,
                status TEXT NOT NULL DEFAULT 'SCHEDULED',
                work_request_id TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE voice_aliases (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                alias_phrase TEXT NOT NULL UNIQUE,
                target_package TEXT NOT NULL,
                target_label TEXT NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE command_history (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                command TEXT NOT NULL,
                source TEXT NOT NULL,
                status TEXT NOT NULL,
                result_summary TEXT NOT NULL,
                timestamp_ms INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS scheduled_actions (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                action_type TEXT NOT NULL,
                recipient_name TEXT NOT NULL,
                phone_number TEXT NOT NULL DEFAULT '',
                message_body TEXT NOT NULL DEFAULT '',
                trigger_at_ms INTEGER NOT NULL,
                status TEXT NOT NULL DEFAULT 'SCHEDULED'
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            runCatching { db.execSQL("ALTER TABLE chat_messages ADD COLUMN profile_id TEXT NOT NULL DEFAULT 'JARVIS'") }
            runCatching { db.execSQL("ALTER TABLE memories ADD COLUMN profile_id TEXT NOT NULL DEFAULT 'JARVIS'") }
            runCatching { db.execSQL("ALTER TABLE notes ADD COLUMN profile_id TEXT NOT NULL DEFAULT 'JARVIS'") }
        }
        if (oldVersion < 3) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS scheduled_actions (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    action_type TEXT NOT NULL,
                    recipient_name TEXT NOT NULL,
                    phone_number TEXT NOT NULL DEFAULT '',
                    message_body TEXT NOT NULL DEFAULT '',
                    trigger_at_ms INTEGER NOT NULL,
                    status TEXT NOT NULL DEFAULT 'SCHEDULED'
                )
                """.trimIndent()
            )
        }
    }

    // ---- Chat Messages (profile-isolated) ----
    fun addChatMessage(role: String, content: String, mode: AiMode, sourcesJson: String = "", profileId: String = "JARVIS"): Long {
        val safeContent = SecurityPolicy.redactOtpAndSecrets(content)
        val cv = ContentValues().apply {
            put("role", role)
            put("content", safeContent)
            put("mode", mode.name)
            put("timestamp_ms", System.currentTimeMillis())
            put("sources_json", sourcesJson)
            put("profile_id", profileId)
        }
        return writableDatabase.insert("chat_messages", null, cv)
    }

    fun getChatMessages(limit: Int = 80, profileId: String? = null): List<ChatMessage> {
        val list = mutableListOf<ChatMessage>()
        val cursor = if (profileId.isNullOrBlank()) {
            readableDatabase.rawQuery(
                "SELECT id, role, content, mode, timestamp_ms, sources_json FROM chat_messages ORDER BY id DESC LIMIT ?",
                arrayOf(limit.toString())
            )
        } else {
            readableDatabase.rawQuery(
                "SELECT id, role, content, mode, timestamp_ms, sources_json FROM chat_messages WHERE profile_id=? ORDER BY id DESC LIMIT ?",
                arrayOf(profileId, limit.toString())
            )
        }
        cursor.use { c ->
            while (c.moveToNext()) {
                list += ChatMessage(
                    id = c.getLong(0),
                    role = c.getString(1),
                    content = c.getString(2),
                    mode = AiMode.fromStored(c.getString(3)),
                    timestampMs = c.getLong(4),
                    sourcesJson = c.getString(5)
                )
            }
        }
        return list.reversed()
    }

    fun clearChatMessages(profileId: String? = null) {
        if (profileId.isNullOrBlank()) writableDatabase.delete("chat_messages", null, null)
        else writableDatabase.delete("chat_messages", "profile_id=?", arrayOf(profileId))
    }

    // ---- Memories (guarded against secrets + profile-isolated) ----
    fun saveMemory(category: String, key: String, value: String, profileId: String = "JARVIS"): Long {
        if (SecurityPolicy.containsSensitiveSecret(key) || SecurityPolicy.containsSensitiveSecret(value)) {
            return -1L
        }
        val cleanValue = SecurityPolicy.redactOtpAndSecrets(value.trim())
        val cv = ContentValues().apply {
            put("category", category.ifBlank { "preference" })
            put("mem_key", key.trim())
            put("mem_value", cleanValue)
            put("updated_at_ms", System.currentTimeMillis())
            put("profile_id", profileId)
        }
        return writableDatabase.insert("memories", null, cv)
    }

    fun getMemories(query: String = "", profileId: String? = null): List<MemoryEntry> {
        val list = mutableListOf<MemoryEntry>()
        val q = "%${query.trim()}%"
        val cursor = when {
            profileId.isNullOrBlank() && query.isBlank() ->
                readableDatabase.rawQuery("SELECT id, category, mem_key, mem_value, updated_at_ms FROM memories ORDER BY updated_at_ms DESC", null)
            profileId.isNullOrBlank() ->
                readableDatabase.rawQuery("SELECT id, category, mem_key, mem_value, updated_at_ms FROM memories WHERE mem_key LIKE ? OR mem_value LIKE ? ORDER BY updated_at_ms DESC", arrayOf(q, q))
            query.isBlank() ->
                readableDatabase.rawQuery("SELECT id, category, mem_key, mem_value, updated_at_ms FROM memories WHERE profile_id=? ORDER BY updated_at_ms DESC", arrayOf(profileId))
            else ->
                readableDatabase.rawQuery("SELECT id, category, mem_key, mem_value, updated_at_ms FROM memories WHERE profile_id=? AND (mem_key LIKE ? OR mem_value LIKE ?) ORDER BY updated_at_ms DESC", arrayOf(profileId, q, q))
        }
        cursor.use { c ->
            while (c.moveToNext()) {
                list += MemoryEntry(c.getLong(0), c.getString(1), c.getString(2), c.getString(3), c.getLong(4))
            }
        }
        return list
    }

    fun deleteMemory(id: Long) {
        writableDatabase.delete("memories", "id=?", arrayOf(id.toString()))
    }

    // ---- Notes (profile-isolated) ----
    fun addNote(title: String, body: String, profileId: String = "JARVIS"): Long {
        val cv = ContentValues().apply {
            put("title", title.trim().ifEmpty { "Quick Note" })
            put("body", SecurityPolicy.redactOtpAndSecrets(body.trim()))
            put("created_at_ms", System.currentTimeMillis())
            put("profile_id", profileId)
        }
        return writableDatabase.insert("notes", null, cv)
    }

    fun getNotes(profileId: String? = null): List<NoteEntry> {
        val list = mutableListOf<NoteEntry>()
        val cursor = if (profileId.isNullOrBlank()) {
            readableDatabase.rawQuery("SELECT id, title, body, created_at_ms FROM notes ORDER BY created_at_ms DESC", null)
        } else {
            readableDatabase.rawQuery("SELECT id, title, body, created_at_ms FROM notes WHERE profile_id=? ORDER BY created_at_ms DESC", arrayOf(profileId))
        }
        cursor.use { c ->
            while (c.moveToNext()) list += NoteEntry(c.getLong(0), c.getString(1), c.getString(2), c.getLong(3))
        }
        return list
    }

    fun deleteNote(id: Long) {
        writableDatabase.delete("notes", "id=?", arrayOf(id.toString()))
    }

    // ---- Reminders ----
    fun addReminder(title: String, triggerAtMs: Long, repeatDaily: Boolean, workId: String): Long {
        val cv = ContentValues().apply {
            put("title", title.trim())
            put("trigger_at_ms", triggerAtMs)
            put("repeat_daily", if (repeatDaily) 1 else 0)
            put("status", "SCHEDULED")
            put("work_request_id", workId)
        }
        return writableDatabase.insert("reminders", null, cv)
    }

    fun getReminders(): List<ReminderEntry> {
        val list = mutableListOf<ReminderEntry>()
        readableDatabase.rawQuery(
            "SELECT id, title, trigger_at_ms, repeat_daily, status, work_request_id FROM reminders ORDER BY trigger_at_ms ASC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                list += ReminderEntry(c.getLong(0), c.getString(1), c.getLong(2), c.getInt(3) == 1, c.getString(4), c.getString(5))
            }
        }
        return list
    }

    fun updateReminderStatus(id: Long, status: String) {
        val cv = ContentValues().apply { put("status", status) }
        writableDatabase.update("reminders", cv, "id=?", arrayOf(id.toString()))
    }

    fun deleteReminder(id: Long) {
        writableDatabase.delete("reminders", "id=?", arrayOf(id.toString()))
    }

    // ---- Voice Aliases ----
    fun saveVoiceAlias(aliasPhrase: String, targetPackage: String, targetLabel: String): Long {
        val cv = ContentValues().apply {
            put("alias_phrase", aliasPhrase.trim().lowercase())
            put("target_package", targetPackage.trim())
            put("target_label", targetLabel.trim())
        }
        return writableDatabase.insertWithOnConflict("voice_aliases", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun getVoiceAliases(): List<VoiceAlias> {
        val list = mutableListOf<VoiceAlias>()
        readableDatabase.rawQuery("SELECT id, alias_phrase, target_package, target_label FROM voice_aliases ORDER BY alias_phrase ASC", null).use { c ->
            while (c.moveToNext()) list += VoiceAlias(c.getLong(0), c.getString(1), c.getString(2), c.getString(3))
        }
        return list
    }

    fun deleteVoiceAlias(id: Long) {
        writableDatabase.delete("voice_aliases", "id=?", arrayOf(id.toString()))
    }

    // ---- Command History ----
    fun addCommandHistory(command: String, source: String, status: String, resultSummary: String): Long {
        val cv = ContentValues().apply {
            put("command", SecurityPolicy.redactOtpAndSecrets(command.take(300)))
            put("source", source)
            put("status", status)
            put("result_summary", resultSummary.take(300))
            put("timestamp_ms", System.currentTimeMillis())
        }
        return writableDatabase.insert("command_history", null, cv)
    }

    fun getCommandHistory(limit: Int = 50): List<CommandHistoryEntry> {
        val list = mutableListOf<CommandHistoryEntry>()
        readableDatabase.rawQuery(
            "SELECT id, command, source, status, result_summary, timestamp_ms FROM command_history ORDER BY id DESC LIMIT ?",
            arrayOf(limit.toString())
        ).use { c ->
            while (c.moveToNext()) {
                list += CommandHistoryEntry(c.getLong(0), c.getString(1), c.getString(2), c.getString(3), c.getString(4), c.getLong(5))
            }
        }
        return list
    }

    fun clearAllUserData() {
        writableDatabase.apply {
            delete("chat_messages", null, null)
            delete("memories", null, null)
            delete("notes", null, null)
            delete("reminders", null, null)
            delete("voice_aliases", null, null)
            delete("command_history", null, null)
            delete("scheduled_actions", null, null)
        }
    }

    // ---- Scheduled Hands-Free Actions (SMS, Call, WhatsApp) ----
    fun addScheduledAction(
        actionType: com.krishna.ai.automation.ScheduledActionType,
        recipientName: String,
        phoneNumber: String,
        messageBody: String,
        triggerAtMs: Long
    ): Long {
        val cv = ContentValues().apply {
            put("action_type", actionType.name)
            put("recipient_name", recipientName.take(64))
            put("phone_number", phoneNumber.filter { it.isDigit() || it == '+' }.take(20))
            put("message_body", SecurityPolicy.redactOtpAndSecrets(messageBody).take(500))
            put("trigger_at_ms", triggerAtMs)
            put("status", "SCHEDULED")
        }
        return writableDatabase.insert("scheduled_actions", null, cv)
    }

    fun getScheduledActions(limit: Int = 50): List<com.krishna.ai.automation.ScheduledActionEntry> {
        val list = mutableListOf<com.krishna.ai.automation.ScheduledActionEntry>()
        readableDatabase.rawQuery(
            "SELECT id, action_type, recipient_name, phone_number, message_body, trigger_at_ms, status FROM scheduled_actions ORDER BY trigger_at_ms ASC LIMIT ?",
            arrayOf(limit.toString())
        ).use { c ->
            while (c.moveToNext()) {
                val t = runCatching { com.krishna.ai.automation.ScheduledActionType.valueOf(c.getString(1)) }
                    .getOrDefault(com.krishna.ai.automation.ScheduledActionType.SMS)
                list += com.krishna.ai.automation.ScheduledActionEntry(
                    id = c.getLong(0),
                    actionType = t,
                    recipientName = c.getString(2),
                    phoneNumber = c.getString(3),
                    messageBody = c.getString(4),
                    triggerAtMs = c.getLong(5),
                    status = c.getString(6)
                )
            }
        }
        return list
    }

    fun updateScheduledActionStatus(id: Long, status: String) {
        val cv = ContentValues().apply { put("status", status) }
        writableDatabase.update("scheduled_actions", cv, "id=?", arrayOf(id.toString()))
    }

    fun deleteScheduledAction(id: Long) {
        writableDatabase.delete("scheduled_actions", "id=?", arrayOf(id.toString()))
    }

    fun exportAllAsJson(): String {
        val root = JSONObject()
        root.put("exported_at_ms", System.currentTimeMillis())
        root.put("memories", JSONArray().apply {
            getMemories().forEach {
                put(JSONObject().put("category", it.category).put("key", it.key).put("value", it.value))
            }
        })
        root.put("notes", JSONArray().apply {
            getNotes().forEach { put(JSONObject().put("title", it.title).put("body", it.body)) }
        })
        root.put("reminders", JSONArray().apply {
            getReminders().forEach {
                put(JSONObject().put("title", it.title).put("trigger_at_ms", it.triggerAtMs).put("repeat_daily", it.repeatDaily).put("status", it.status))
            }
        })
        root.put("voice_aliases", JSONArray().apply {
            getVoiceAliases().forEach {
                put(JSONObject().put("alias", it.aliasPhrase).put("package", it.targetPackage).put("label", it.targetLabel))
            }
        })
        root.put("chat_messages", JSONArray().apply {
            getChatMessages(200).forEach {
                put(JSONObject().put("role", it.role).put("mode", it.mode.name).put("content", it.content))
            }
        })
        return root.toString(2)
    }

    companion object {
        private const val DB_NAME = "krishna_ai_memory.db"
        private const val DB_VERSION = 3
    }
}
