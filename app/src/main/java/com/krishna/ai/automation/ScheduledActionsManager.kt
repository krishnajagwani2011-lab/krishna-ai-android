package com.krishna.ai.automation

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.ContactsContract
import android.telephony.SmsManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.krishna.ai.MainActivity
import com.krishna.ai.R
import com.krishna.ai.core.KrishnaRuntimeState
import com.krishna.ai.core.LogLevel
import com.krishna.ai.data.KrishnaLocalDb
import com.krishna.ai.data.SecureSettingsStore
import java.net.URLEncoder

enum class ScheduledActionType(val label: String) {
    SMS("SMS"),
    CALL("Call"),
    WHATSAPP("WhatsApp")
}

data class ScheduledActionEntry(
    val id: Long,
    val actionType: ScheduledActionType,
    val recipientName: String,
    val phoneNumber: String,
    val messageBody: String,
    val triggerAtMs: Long,
    val status: String
)

data class ParsedScheduledAction(
    val actionType: ScheduledActionType,
    val recipientName: String,
    val messageBody: String,
    val triggerAtMs: Long,
    val timeLabel: String
)

/**
 * Dynamic parser for scheduled SMS, Call, and WhatsApp voice commands.
 * Zero hardcoded names, numbers, messages, or times.
 */
object DynamicScheduleParser {

    fun parse(rawCommand: String, nowMs: Long = System.currentTimeMillis()): ParsedScheduledAction? {
        val trimmed = rawCommand.trim()
        val lower = trimmed.lowercase()

        val time = DynamicTimeParser.parseTime(trimmed, nowMs) ?: return null

        val actionType = when {
            lower.contains("whatsapp") -> ScheduledActionType.WHATSAPP
            lower.contains("sms") || lower.contains("text msg") -> ScheduledActionType.SMS
            lower.contains("call") || lower.contains("phone laga") -> ScheduledActionType.CALL
            else -> return null
        }

        // Remove wake prefix and leading time phrase cleanly
        val noWake = trimmed
            .replace(Regex("(?i)^(hey\\s+|ok\\s+)?(max|krishna|jarvis|max-jarvis)[,\\s]+"), "")
            .replace(Regex("(?i)^(kal\\s+)?(subah|morning|dopahar|afternoon|shaam|sham|evening|raat|night)?\\s*\\d{1,2}(?::\\d{2})?\\s*(am|pm|baje)\\s*(ko|par|pe)?\\s*"), "")
            .replace(Regex("(?i)^\\d{1,3}\\s*(min|mins|minute|minutes|ghante|ghanta|hr|hrs|hour|hours)\\s*(baad|after)?\\s*"), "")
            .trim()

        // Extract recipient before " ko "
        val recipient = Regex("(?i)^([a-zA-Z0-9 +._-]{2,32}?)\\s+ko\\b").find(noWake)
            ?.groupValues?.get(1)?.trim()
            ?: Regex("(?i)\\b(?:to|call)\\s+([a-zA-Z0-9 +._-]{2,28})(?:\\s|$)").find(noWake)
                ?.groupValues?.get(1)?.trim()
            ?: "Contact"

        val body = if (actionType == ScheduledActionType.CALL) {
            ""
        } else {
            Regex("(?i)(?:\\bki\\b|:|saying|that)\\s*(.+)$").find(noWake)
                ?.groupValues?.get(1)?.trim()
                .orEmpty()
        }

        return ParsedScheduledAction(
            actionType = actionType,
            recipientName = recipient,
            messageBody = body,
            triggerAtMs = time.triggerAtMs,
            timeLabel = time.label
        )
    }
}

object ScheduledActionScheduler {

    const val EXTRA_ACTION_ID = "scheduled_action_id"
    private const val CHANNEL_SCHEDULED = "krishna_scheduled_actions_channel"

    fun resolveContactPhone(context: Context, nameOrNumber: String): String {
        val digits = nameOrNumber.filter { it.isDigit() || it == '+' }
        if (digits.length >= 10) return digits
        val hasContacts = ContextCompat.checkSelfPermission(
            context, Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasContacts || nameOrNumber.isBlank()) return ""
        return runCatching {
            var found = ""
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER
                ),
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?",
                arrayOf("%$nameOrNumber%"),
                null
            )?.use { c ->
                if (c.moveToFirst()) found = c.getString(1).orEmpty().filter { it.isDigit() || it == '+' }
            }
            found
        }.getOrDefault("")
    }

    fun buildWhatsAppUrl(phone: String, message: String): String {
        val digits = phone.filter { it.isDigit() }
        val encoded = URLEncoder.encode(message, "UTF-8")
        return if (digits.length >= 10) {
            "https://api.whatsapp.com/send?phone=$digits&text=$encoded"
        } else {
            "https://api.whatsapp.com/send?text=$encoded"
        }
    }

    fun schedule(context: Context, entry: ScheduledActionEntry) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, ScheduledActionReceiver::class.java).putExtra(EXTRA_ACTION_ID, entry.id)
        val pi = PendingIntent.getBroadcast(
            context,
            reqCodeFor(entry.id),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) am.canScheduleExactAlarms() else true
        runCatching {
            if (canExact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, entry.triggerAtMs, pi)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, entry.triggerAtMs, pi)
        }.onFailure {
            runCatching { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, entry.triggerAtMs, pi) }
        }
    }

    fun cancel(context: Context, id: Long) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, ScheduledActionReceiver::class.java).putExtra(EXTRA_ACTION_ID, id)
        val pi = PendingIntent.getBroadcast(
            context,
            reqCodeFor(id),
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        ) ?: return
        am.cancel(pi)
    }

    fun rescheduleAllOnBoot(context: Context) {
        val db = KrishnaLocalDb(context)
        val now = System.currentTimeMillis()
        runCatching {
            db.getScheduledActions().filter { it.status == "SCHEDULED" }.forEach { entry ->
                if (entry.triggerAtMs > now) schedule(context, entry)
                else db.updateScheduledActionStatus(entry.id, "MISSED")
            }
        }
        db.close()
    }

    fun postTriggerNotification(
        context: Context,
        entry: ScheduledActionEntry,
        noteText: String,
        actionLabel: String? = null,
        actionIntent: Intent? = null
    ) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_SCHEDULED, "Scheduled Actions", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Exact-alarm reminders and pre-scheduled SMS/Call/WhatsApp actions."
            }
        )
        val openAppPi = PendingIntent.getActivity(
            context,
            reqCodeFor(entry.id) + 10_000,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val builder = NotificationCompat.Builder(context, CHANNEL_SCHEDULED)
            .setSmallIcon(R.drawable.ic_krishna_tile)
            .setContentTitle("${entry.actionType.label} → ${entry.recipientName}")
            .setContentText(noteText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(noteText))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setContentIntent(openAppPi)
            .setFullScreenIntent(openAppPi, true)

        if (actionLabel != null && actionIntent != null) {
            val tapPi = PendingIntent.getActivity(
                context,
                reqCodeFor(entry.id) + 20_000,
                actionIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            builder.addAction(android.R.drawable.ic_menu_send, actionLabel, tapPi)
        }
        nm.notify(reqCodeFor(entry.id), builder.build())
    }

    private fun reqCodeFor(id: Long): Int = (8000 + (id % 900)).toInt()
}

class ScheduledActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val id = intent?.getLongExtra(ScheduledActionScheduler.EXTRA_ACTION_ID, -1L) ?: -1L
        if (id <= 0L) return

        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val wakeLock = runCatching {
            pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "krishna:scheduled_action")?.apply {
                setReferenceCounted(false)
                acquire(15_000L)
            }
        }.getOrNull()

        try {
            val db = KrishnaLocalDb(context)
            val entry = db.getScheduledActions().firstOrNull { it.id == id }
            if (entry == null || entry.status != "SCHEDULED") {
                db.close()
                return
            }
            val settings = SecureSettingsStore(context)
            val phone = entry.phoneNumber.ifBlank {
                ScheduledActionScheduler.resolveContactPhone(context, entry.recipientName)
            }

            when (entry.actionType) {
                ScheduledActionType.SMS -> {
                    val hasPerm = ContextCompat.checkSelfPermission(
                        context, Manifest.permission.SEND_SMS
                    ) == PackageManager.PERMISSION_GRANTED
                    if (settings.allowAutoScheduledSms && hasPerm && phone.length >= 10 && entry.messageBody.isNotBlank()) {
                        val sent = runCatching {
                            val smsMgr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                context.getSystemService(SmsManager::class.java)
                            } else {
                                @Suppress("DEPRECATION")
                                SmsManager.getDefault()
                            }
                            smsMgr.sendTextMessage(phone, null, entry.messageBody, null, null)
                            true
                        }.getOrDefault(false)
                        db.updateScheduledActionStatus(entry.id, if (sent) "SENT" else "FAILED")
                        ScheduledActionScheduler.postTriggerNotification(
                            context, entry,
                            if (sent) "SMS sent to ${entry.recipientName}: ${entry.messageBody}" else "SMS send failed — tap to retry manually."
                        )
                        KrishnaRuntimeState.addLog("SCHED", "SMS ${if (sent) "sent" else "failed"} to ${entry.recipientName}", if (sent) LogLevel.OK else LogLevel.WARN)
                    } else {
                        val smsIntent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$phone")).apply {
                            putExtra("sms_body", entry.messageBody)
                        }
                        db.updateScheduledActionStatus(entry.id, "TRIGGERED")
                        ScheduledActionScheduler.postTriggerNotification(
                            context, entry,
                            "Tap to review & send SMS to ${entry.recipientName}: ${entry.messageBody}",
                            "Send SMS",
                            smsIntent
                        )
                    }
                }
                ScheduledActionType.CALL -> {
                    val hasCallPerm = ContextCompat.checkSelfPermission(
                        context, Manifest.permission.CALL_PHONE
                    ) == PackageManager.PERMISSION_GRANTED
                    if (settings.allowAutoScheduledCall && hasCallPerm && phone.length >= 10) {
                        val ok = runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_CALL, Uri.parse("tel:$phone"))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                            true
                        }.getOrDefault(false)
                        db.updateScheduledActionStatus(entry.id, if (ok) "TRIGGERED" else "FAILED")
                        ScheduledActionScheduler.postTriggerNotification(
                            context, entry,
                            if (ok) "Calling ${entry.recipientName} ($phone)..." else "Call blocked by lock screen — tap to call manually.",
                            "Call Now",
                            Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone"))
                        )
                    } else {
                        db.updateScheduledActionStatus(entry.id, "TRIGGERED")
                        ScheduledActionScheduler.postTriggerNotification(
                            context, entry,
                            "Scheduled call reminder for ${entry.recipientName} ($phone). Tap to open dial screen.",
                            "Call Now",
                            Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone"))
                        )
                    }
                }
                ScheduledActionType.WHATSAPP -> {
                    // Always open pre-filled official WhatsApp URL for explicit user Send tap (never blindly auto-tap behind lock screen)
                    val waUrl = ScheduledActionScheduler.buildWhatsAppUrl(phone, entry.messageBody)
                    val waIntent = Intent(Intent.ACTION_VIEW, Uri.parse(waUrl))
                    db.updateScheduledActionStatus(entry.id, "TRIGGERED")
                    ScheduledActionScheduler.postTriggerNotification(
                        context, entry,
                        "WhatsApp ready for ${entry.recipientName}: \"${entry.messageBody}\". Tap to open & confirm Send.",
                        "Open WhatsApp",
                        waIntent
                    )
                    KrishnaRuntimeState.addLog("SCHED", "WhatsApp draft triggered for ${entry.recipientName}", LogLevel.OK)
                }
            }
            KrishnaRuntimeState.setScheduledActions(db.getScheduledActions())
            db.close()
        } finally {
            runCatching { if (wakeLock?.isHeld == true) wakeLock.release() }
        }
    }
}
