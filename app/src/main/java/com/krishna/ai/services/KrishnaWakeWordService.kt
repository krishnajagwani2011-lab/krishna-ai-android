package com.krishna.ai.services

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.krishna.ai.KrishnaApp
import com.krishna.ai.MainActivity
import com.krishna.ai.R
import com.krishna.ai.core.KrishnaRuntimeState
import com.krishna.ai.core.LogLevel
import com.krishna.ai.ui.VoiceCommandActivity
import com.krishna.ai.voice.WakeResult
import com.krishna.ai.voice.WakeWordMatcher

class KrishnaWakeWordService : Service() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var running = false
    private var consecutiveErrors = 0

    override fun onCreate() {
        super.onCreate()
        createChannel()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            KrishnaRuntimeState.addLog("WAKE", "Mic permission missing; wake-word stopped", LogLevel.WARN)
            stopSelf()
            return
        }
        val wakeWord = (application as? KrishnaApp)?.settings?.customWakeWord ?: "krishna"
        val notif = buildNotification("Listening for \"Hey $wakeWord\"...")
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                startForeground(NOTIFICATION_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
            } else {
                startForeground(NOTIFICATION_ID, notif)
            }
        }.onFailure {
            KrishnaRuntimeState.addLog("WAKE", "Could not enter mic foreground mode: ${it.message}", LogLevel.WARN)
            stopSelf()
            return
        }
        running = true
        KrishnaRuntimeState.setWakeWordRunning(true)
        KrishnaRuntimeState.addLog("WAKE", "Hands-free \"Hey $wakeWord\" LIVE", LogLevel.OK)
        scheduleRestart(400L)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            (application as? KrishnaApp)?.settings?.wakeWordEnabled = false
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onDestroy() {
        running = false
        mainHandler.removeCallbacksAndMessages(null)
        destroyRecognizer()
        KrishnaRuntimeState.setWakeWordRunning(false)
        KrishnaRuntimeState.addLog("WAKE", "Hands-free wake-word paused", LogLevel.INFO)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun scheduleRestart(delayMs: Long) {
        if (!running) return
        mainHandler.removeCallbacks(restartRunnable)
        mainHandler.postDelayed(restartRunnable, delayMs)
    }

    private val restartRunnable = Runnable {
        if (!running) return@Runnable
        val app = application as? KrishnaApp ?: return@Runnable
        if (app.voiceEngine.isSpeaking ||
            KrishnaRuntimeState.pendingApproval.value != null ||
            KrishnaRuntimeState.foregroundVoiceActive.value
        ) {
            scheduleRestart(1_200L)
            return@Runnable
        }
        startSingleCycle(app.settings.customWakeWord)
    }

    private fun startSingleCycle(customWakeWord: String) {
        if (!running) return
        val avail = runCatching { SpeechRecognizer.isRecognitionAvailable(this) }.getOrDefault(false)
        if (!avail) {
            KrishnaRuntimeState.addLog("WAKE", "Speech recognition unavailable on this device", LogLevel.WARN)
            stopSelf()
            return
        }

        destroyRecognizer()
        runCatching {
            val sr = SpeechRecognizer.createSpeechRecognizer(this)
            recognizer = sr
            sr.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}

                override fun onError(error: Int) {
                    consecutiveErrors = if (error == SpeechRecognizer.ERROR_NO_MATCH ||
                        error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
                    ) 0 else (consecutiveErrors + 1).coerceAtMost(6)

                    if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                        KrishnaRuntimeState.addLog("WAKE", "Mic permission revoked; stopping wake-word", LogLevel.WARN)
                        stopSelf()
                        return
                    }
                    val backoffMs = if (consecutiveErrors == 0) 650L else (1_000L * consecutiveErrors).coerceAtMost(8_000L)
                    scheduleRestart(backoffMs)
                }

                override fun onResults(results: Bundle?) {
                    consecutiveErrors = 0
                    val candidates = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                    handleCandidates(candidates, customWakeWord)
                }

                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
            }
            sr.startListening(intent)
        }.onFailure {
            scheduleRestart(2_000L)
        }
    }

    private fun handleCandidates(candidates: List<String>, customWakeWord: String) {
        val app = application as? KrishnaApp ?: return
        for (phrase in candidates) {
            when (val res = WakeWordMatcher.match(phrase, customWakeWord)) {
                is WakeResult.SleepCommand -> {
                    app.settings.wakeWordEnabled = false
                    if (app.settings.voiceRepliesEnabled) {
                        app.voiceEngine.speak("Thik hai Sir, main stand-by par ja raha hoon.")
                    }
                    stopSelf()
                    return
                }
                is WakeResult.WakeWithCommand -> {
                    KrishnaRuntimeState.addLog("WAKE", "One-breath: \"${res.command}\"", LogLevel.OK)
                    app.orchestrator.submitCommand(res.command)
                    scheduleRestart(2_500L)
                    return
                }
                is WakeResult.WakeOnly -> {
                    KrishnaRuntimeState.addLog("WAKE", "Wake word heard!", LogLevel.OK)
                    if (app.settings.voiceRepliesEnabled) app.voiceEngine.speak("Ji Sir, boliye!")
                    runCatching {
                        startActivity(
                            Intent(this, VoiceCommandActivity::class.java)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                        )
                    }
                    scheduleRestart(3_500L)
                    return
                }
                WakeResult.NoMatch -> Unit
            }
        }
        scheduleRestart(600L)
    }

    private fun destroyRecognizer() {
        runCatching {
            recognizer?.stopListening()
            recognizer?.destroy()
        }
        recognizer = null
    }

    private fun createChannel() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_WAKE, "KRISHNA AI Wake Word", NotificationManager.IMPORTANCE_LOW)
        )
    }

    private fun buildNotification(text: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this, 10, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this, 11,
            Intent(this, KrishnaWakeWordService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL_WAKE)
            .setSmallIcon(R.drawable.ic_krishna_tile)
            .setContentTitle("KRISHNA AI Voice Wake")
            .setContentText(text)
            .setOngoing(true)
            .setContentIntent(openIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Pause", stopIntent)
            .build()
    }

    companion object {
        private const val CHANNEL_WAKE = "krishna_wake_channel"
        private const val NOTIFICATION_ID = 1002
        const val ACTION_STOP = "com.krishna.ai.ACTION_STOP_WAKE"

        fun start(context: Context) {
            runCatching {
                val intent = Intent(context, KrishnaWakeWordService::class.java)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            }.onFailure {
                KrishnaRuntimeState.addLog("WAKE", "Start failed: ${it.message}", LogLevel.WARN)
            }
        }

        fun stop(context: Context) {
            runCatching { context.stopService(Intent(context, KrishnaWakeWordService::class.java)) }
        }
    }
}
