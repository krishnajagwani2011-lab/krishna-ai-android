package com.krishna.ai.services

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.krishna.ai.MainActivity
import com.krishna.ai.R
import com.krishna.ai.core.KrishnaRuntimeState
import com.krishna.ai.core.LogLevel
import com.krishna.ai.data.KrishnaLocalDb
import com.krishna.ai.data.SecureSettingsStore
import com.krishna.ai.mummy.MummyModeEngine
import com.krishna.ai.mummy.UnifiedBrainEngine
import java.util.Calendar
import java.util.concurrent.TimeUnit

/**
 * WorkManager periodic worker for Unified Single-Brain proactive check-ins
 * (automatically blends Mummy Care, Papa Guide, Sister Vibe, and Dost traits).
 */
class MummyReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : Worker(appContext, params) {

    override fun doWork(): Result {
        val settings = SecureSettingsStore(applicationContext)
        if (!settings.mummyModeEnabled) return Result.success()

        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val isSleepTime = settings.mummySleepReminders && (hour == settings.mummySleepHour || hour >= 23 || hour < 5)
        if (!isSleepTime && MummyModeEngine.isWithinQuietHours(hour, settings.mummyQuietStartHour, settings.mummyQuietEndHour)) {
            return Result.success()
        }

        val unfinished = runCatching {
            val db = KrishnaLocalDb(applicationContext)
            val count = db.getReminders().count { it.status == "SCHEDULED" }
            db.close()
            count
        }.getOrDefault(0)

        val (trait, message) = UnifiedBrainEngine.pickProactiveMessage(
            hour24 = hour,
            sleepHour = if (settings.mummySleepReminders) settings.mummySleepHour else 99,
            ignoredCheckIns = settings.ignoredCheckIns,
            unfinishedTaskCount = unfinished,
            waterEnabled = settings.mummyWaterReminders,
            studyPriority = settings.mummyStudyPriority,
            lastMessage = settings.mummyLastPrompt
        )
        settings.mummyLastPrompt = message
        KrishnaRuntimeState.setActiveTrait(trait)

        val title = "${settings.assistantName} • ${trait.label}"
        postNotification(title, message)
        KrishnaRuntimeState.addLog(trait.label.uppercase(), message, LogLevel.INFO)
        KrishnaRuntimeState.setReply(message)
        return Result.success()
    }

    private fun postNotification(title: String, body: String) {
        val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_MUMMY, "KRISHNA AI Check-Ins", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Unified caring, study, water, sleep, and task check-ins."
            }
        )
        val pi = PendingIntent.getActivity(
            applicationContext,
            6001,
            Intent(applicationContext, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val donePi = PendingIntent.getBroadcast(
            applicationContext,
            6002,
            Intent(applicationContext, CheckInActionReceiver::class.java).setAction(CheckInActionReceiver.ACTION_DONE),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val snoozePi = PendingIntent.getBroadcast(
            applicationContext,
            6003,
            Intent(applicationContext, CheckInActionReceiver::class.java).setAction(CheckInActionReceiver.ACTION_SNOOZE),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notif = NotificationCompat.Builder(applicationContext, CHANNEL_MUMMY)
            .setSmallIcon(R.drawable.ic_krishna_tile)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setContentIntent(pi)
            .addAction(android.R.drawable.ic_menu_save, "Done", donePi)
            .addAction(android.R.drawable.ic_popup_reminder, "Snooze", snoozePi)
            .build()
        nm.notify(NOTIF_ID, notif)
    }

    companion object {
        private const val WORK_NAME = "krishna_mummy_reminders"
        private const val CHANNEL_MUMMY = "krishna_mummy_channel"
        const val NOTIF_ID = 1005

        fun schedule(context: Context, intervalMinutes: Long) {
            val safeInterval = intervalMinutes.coerceIn(30L, 360L)
            runCatching {
                val req = PeriodicWorkRequestBuilder<MummyReminderWorker>(safeInterval, TimeUnit.MINUTES)
                    .build()
                WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                    WORK_NAME,
                    ExistingPeriodicWorkPolicy.UPDATE,
                    req
                )
            }
        }

        fun cancel(context: Context) {
            runCatching { WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME) }
        }
    }
}

class CheckInActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val settings = SecureSettingsStore(context)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(MummyReminderWorker.NOTIF_ID)
        when (intent?.action) {
            ACTION_DONE -> {
                settings.ignoredCheckIns = 0
                KrishnaRuntimeState.addLog("CHECKIN", "User completed check-in (snooze counter reset)", LogLevel.OK)
            }
            ACTION_SNOOZE -> {
                settings.ignoredCheckIns = (settings.ignoredCheckIns + 1).coerceAtMost(5)
                KrishnaRuntimeState.addLog("CHECKIN", "Check-in snoozed (${settings.ignoredCheckIns}x) — next Mummy Care tone firmer", LogLevel.WARN)
            }
        }
    }

    companion object {
        const val ACTION_DONE = "com.krishna.ai.ACTION_CHECKIN_DONE"
        const val ACTION_SNOOZE = "com.krishna.ai.ACTION_CHECKIN_SNOOZE"
    }
}
