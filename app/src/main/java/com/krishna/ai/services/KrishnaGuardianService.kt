package com.krishna.ai.services

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import com.krishna.ai.KrishnaApp
import com.krishna.ai.MainActivity
import com.krishna.ai.R
import com.krishna.ai.core.KrishnaRuntimeState
import com.krishna.ai.core.LogLevel
import com.krishna.ai.monitor.DeviceHealthMonitor
import com.krishna.ai.ui.VoiceCommandActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * 24/7 Foreground Guardian Service with explicit Android 14+ foregroundServiceType,
 * graceful task-removal restart scheduling, and proactive Hinglish health alerts.
 */
class KrishnaGuardianService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private lateinit var healthMonitor: DeviceHealthMonitor
    private var lastHeatAlertMs = 0L
    private var lastBatteryAlertMs = 0L
    private var lastStorageAlertMs = 0L
    private var lastAutoCleanMs = 0L

    override fun onCreate() {
        super.onCreate()
        healthMonitor = DeviceHealthMonitor(this)
        createChannels()
        val notif = buildStatusNotification("KRISHNA AI 24/7 Guardian starting...")
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(NOTIFICATION_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(NOTIFICATION_ID, notif)
            }
        }.onFailure {
            KrishnaRuntimeState.addLog("GUARDIAN", "Foreground start failed: ${it.message}", LogLevel.WARN)
            stopSelf()
            return
        }
        KrishnaRuntimeState.setGuardianRunning(true)
        KrishnaRuntimeState.addLog("GUARDIAN", "24/7 Guardian active", LogLevel.OK)
        startHealthLoop()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            (application as? KrishnaApp)?.settings?.guardianEnabled = false
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Schedule a gentle restart when user swipes app from recents (if 24/7 mode is enabled)
        val app = application as? KrishnaApp
        if (app?.settings?.guardianEnabled == true) {
            runCatching {
                val restart = Intent(applicationContext, KrishnaGuardianService::class.java)
                val pi = PendingIntent.getService(
                    applicationContext,
                    4001,
                    restart,
                    PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_IMMUTABLE
                )
                val am = getSystemService(Context.ALARM_SERVICE) as AlarmManager
                am.set(AlarmManager.ELAPSED_REALTIME, SystemClock.elapsedRealtime() + 3_000L, pi)
            }
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        scope.cancel()
        KrishnaRuntimeState.setGuardianRunning(false)
        KrishnaRuntimeState.addLog("GUARDIAN", "24/7 Guardian stopped", LogLevel.WARN)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun startHealthLoop() {
        scope.launch {
            val app = application as? KrishnaApp ?: return@launch
            while (isActive) {
                val pm = getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager
                val wakeLock = runCatching {
                    pm?.newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK, "krishna:guardian_sweep")?.apply {
                        setReferenceCounted(false)
                        acquire(10_000L)
                    }
                }.getOrNull()
                try {
                val snap = healthMonitor.capture()
                KrishnaRuntimeState.updateHealth(snap)

                val summary = "Live • ${snap.batteryPercent}% • ${"%.0f".format(snap.temperatureCelsius)}°C • ${snap.networkStatus}"
                runCatching {
                    val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                    nm.notify(NOTIFICATION_ID, buildStatusNotification(summary))
                }

                if (app.settings.proactiveAlertsEnabled) {
                    val now = System.currentTimeMillis()
                    if (snap.temperatureCelsius >= app.settings.tempAlertCelsius &&
                        now - lastHeatAlertMs > ALERT_COOLDOWN_MS
                    ) {
                        lastHeatAlertMs = now
                        val msg = "Alert! Phone ka temperature ${"%.1f".format(snap.temperatureCelsius)}°C ho gaya hai — thoda rest de do."
                        sendAlertNotification("Overheating Alert", msg)
                        KrishnaRuntimeState.addLog("HEAT", msg, LogLevel.WARN)
                        if (app.settings.voiceRepliesEnabled) app.voiceEngine.speak(msg)
                    }
                    if (!snap.isCharging && snap.batteryPercent <= app.settings.lowBatteryPercent &&
                        now - lastBatteryAlertMs > ALERT_COOLDOWN_MS
                    ) {
                        lastBatteryAlertMs = now
                        val msg = "Battery sirf ${snap.batteryPercent}% bachi hai. Please charger laga do!"
                        sendAlertNotification("Low Battery Alert", msg)
                        KrishnaRuntimeState.addLog("BATTERY", msg, LogLevel.WARN)
                        if (app.settings.voiceRepliesEnabled) app.voiceEngine.speak(msg)
                    }
                    if (snap.storageFreeGb in 0.01f..2.0f &&
                        now - lastStorageAlertMs > ALERT_COOLDOWN_MS * 3
                    ) {
                        lastStorageAlertMs = now
                        val msg = "Storage kam ho raha hai (${"%.1f".format(snap.storageFreeGb)} GB free)."
                        sendAlertNotification("Low Storage Alert", msg)
                        KrishnaRuntimeState.addLog("STORAGE", msg, LogLevel.WARN)
                    }
                }

                if (app.settings.autoCleanBackgroundEnabled) {
                    val now = System.currentTimeMillis()
                    val needClean = snap.temperatureCelsius >= app.settings.tempAlertCelsius ||
                        (snap.ramFreeMb in 1..app.settings.lowRamCleanMb)
                    if (needClean && now - lastAutoCleanMs > ALERT_COOLDOWN_MS) {
                        lastAutoCleanMs = now
                        val res = app.appCleaner.cleanIdleBackgroundApps()
                        val msg = "RAM/Temp ke kaaran ${res.clearedAppsCount} background apps saaf kiye. Free RAM: ${res.freeRamAfterMb} MB."
                        KrishnaRuntimeState.addLog("CLEAN", msg, LogLevel.OK)
                        sendAlertNotification("Auto RAM Cleanup", msg)
                        if (app.settings.voiceRepliesEnabled) app.voiceEngine.speak(msg)
                    }
                }
                } finally {
                    runCatching { if (wakeLock?.isHeld == true) wakeLock.release() }
                }
                delay(POLL_INTERVAL_MS)
            }
        }
    }

    private fun createChannels() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_STATUS, "KRISHNA AI 24/7 Status", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Persistent live monitoring status for KRISHNA AI."
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ALERTS, "KRISHNA AI Health Alerts", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Overheating, low battery, and low storage alerts."
            }
        )
    }

    private fun buildStatusNotification(text: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val speakIntent = PendingIntent.getActivity(
            this, 3,
            Intent(this, VoiceCommandActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this, 1,
            Intent(this, KrishnaGuardianService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL_STATUS)
            .setSmallIcon(R.drawable.ic_krishna_tile)
            .setContentTitle("KRISHNA AI Active")
            .setContentText(text)
            .setOngoing(true)
            .setContentIntent(openIntent)
            .addAction(android.R.drawable.ic_btn_speak_now, "Speak", speakIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop", stopIntent)
            .build()
    }

    private fun sendAlertNotification(title: String, message: String) {
        runCatching {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val openIntent = PendingIntent.getActivity(
                this, 2, Intent(this, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            val alert = NotificationCompat.Builder(this, CHANNEL_ALERTS)
                .setSmallIcon(android.R.drawable.stat_sys_warning)
                .setContentTitle(title)
                .setContentText(message)
                .setStyle(NotificationCompat.BigTextStyle().bigText(message))
                .setAutoCancel(true)
                .setContentIntent(openIntent)
                .build()
            nm.notify((System.currentTimeMillis() % 10000).toInt() + 200, alert)
        }
    }

    companion object {
        private const val CHANNEL_STATUS = "krishna_status_channel"
        private const val CHANNEL_ALERTS = "krishna_alerts_channel"
        private const val NOTIFICATION_ID = 1001
        private const val POLL_INTERVAL_MS = 30_000L
        private const val ALERT_COOLDOWN_MS = 15 * 60_000L
        const val ACTION_STOP = "com.krishna.ai.ACTION_STOP_GUARDIAN"

        fun start(context: Context) {
            runCatching {
                val intent = Intent(context, KrishnaGuardianService::class.java)
                context.startForegroundService(intent)
            }.onFailure {
                KrishnaRuntimeState.addLog("GUARDIAN", "Could not start service: ${it.message}", LogLevel.WARN)
            }
        }

        fun stop(context: Context) {
            runCatching { context.stopService(Intent(context, KrishnaGuardianService::class.java)) }
        }
    }
}
