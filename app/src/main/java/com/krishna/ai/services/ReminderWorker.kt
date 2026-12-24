package com.krishna.ai.services

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.krishna.ai.MainActivity
import com.krishna.ai.R
import com.krishna.ai.core.KrishnaRuntimeState
import com.krishna.ai.core.LogLevel
import com.krishna.ai.data.KrishnaLocalDb
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * WorkManager-backed reminder scheduler. Note: Android Doze mode may delay exact execution timing slightly.
 */
class ReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : Worker(appContext, params) {

    override fun doWork(): Result {
        val title = inputData.getString(KEY_TITLE) ?: "Reminder"
        val reminderId = inputData.getLong(KEY_REMINDER_ID, -1L)
        val repeatDaily = inputData.getBoolean(KEY_REPEAT_DAILY, false)

        showNotification(title)
        KrishnaRuntimeState.addLog("REMIND", "Reminder triggered: $title", LogLevel.OK)

        if (!repeatDaily && reminderId > 0) {
            runCatching {
                val db = KrishnaLocalDb(applicationContext)
                db.updateReminderStatus(reminderId, "DONE")
                KrishnaRuntimeState.setReminders(db.getReminders())
                db.close()
            }
        }
        return Result.success()
    }

    private fun showNotification(title: String) {
        val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_REMINDERS, "KRISHNA AI Reminders", NotificationManager.IMPORTANCE_HIGH)
        )
        val pi = PendingIntent.getActivity(
            applicationContext,
            3001,
            Intent(applicationContext, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notif = NotificationCompat.Builder(applicationContext, CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_krishna_tile)
            .setContentTitle("KRISHNA AI Reminder")
            .setContentText(title)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        nm.notify((System.currentTimeMillis() % 10000).toInt() + 500, notif)
    }

    companion object {
        private const val CHANNEL_REMINDERS = "krishna_reminders_channel"
        private const val KEY_TITLE = "reminder_title"
        private const val KEY_REMINDER_ID = "reminder_id"
        private const val KEY_REPEAT_DAILY = "repeat_daily"

        fun schedule(context: Context, reminderId: Long, title: String, delayMinutes: Long, repeatDaily: Boolean): String {
            val safeDelay = delayMinutes.coerceAtLeast(1L)
            val data = Data.Builder()
                .putString(KEY_TITLE, title)
                .putLong(KEY_REMINDER_ID, reminderId)
                .putBoolean(KEY_REPEAT_DAILY, repeatDaily)
                .build()

            val wm = WorkManager.getInstance(context)
            return if (repeatDaily) {
                val req = PeriodicWorkRequestBuilder<ReminderWorker>(24, TimeUnit.HOURS)
                    .setInitialDelay(safeDelay, TimeUnit.MINUTES)
                    .setInputData(data)
                    .build()
                wm.enqueueUniquePeriodicWork("krishna_reminder_$reminderId", ExistingPeriodicWorkPolicy.UPDATE, req)
                req.id.toString()
            } else {
                val req = OneTimeWorkRequestBuilder<ReminderWorker>()
                    .setInitialDelay(safeDelay, TimeUnit.MINUTES)
                    .setInputData(data)
                    .build()
                wm.enqueue(req)
                req.id.toString()
            }
        }

        fun cancel(context: Context, workRequestId: String, reminderId: Long, repeatDaily: Boolean) {
            runCatching {
                val wm = WorkManager.getInstance(context)
                if (repeatDaily) wm.cancelUniqueWork("krishna_reminder_$reminderId")
                else if (workRequestId.isNotBlank()) wm.cancelWorkById(UUID.fromString(workRequestId))
            }
        }
    }
}
