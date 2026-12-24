package com.krishna.ai.live

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.krishna.ai.KrishnaApp
import com.krishna.ai.MainActivity
import com.krishna.ai.R
import com.krishna.ai.core.KrishnaRuntimeState
import com.krishna.ai.core.LogLevel
import java.io.ByteArrayOutputStream

/**
 * Android 14–16 compliant MediaProjection Screen Sharing foreground service.
 * Strictly requires official user MediaProjection consent, registers mandatory callback
 * before creating VirtualDisplay, displays a persistent Stop Sharing notification,
 * and streams scaled JPEG screen frames at <= 1 FPS directly to the active Live session.
 */
class KrishnaScreenShareService : Service() {

    private var projection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var thread: HandlerThread? = null
    private var handler: Handler? = null
    private var lastFrameMs = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSharing()
            stopSelf()
            return START_NOT_STICKY
        }

        val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED) ?: Activity.RESULT_CANCELED
        @Suppress("DEPRECATION")
        val dataIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent?.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
        } else {
            intent?.getParcelableExtra(EXTRA_RESULT_DATA)
        }

        if (resultCode != Activity.RESULT_OK || dataIntent == null) {
            stopSelf()
            return START_NOT_STICKY
        }

        createChannel()
        val notif = buildNotification()
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
            } else {
                startForeground(NOTIF_ID, notif)
            }
        }.onFailure {
            KrishnaRuntimeState.addLog("SCREEN", "Foreground screen share denied: ${it.message}", LogLevel.WARN)
            stopSelf()
            return START_NOT_STICKY
        }

        startCapture(resultCode, dataIntent)
        return START_NOT_STICKY
    }

    private fun startCapture(resultCode: Int, dataIntent: Intent) {
        stopSharing()
        val mpm = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val mp = mpm.getMediaProjection(resultCode, dataIntent) ?: run {
            stopSelf()
            return
        }
        val ht = HandlerThread("KrishnaScreenShare").apply { start() }
        val h = Handler(ht.looper)
        thread = ht
        handler = h

        // Mandatory on Android 14+ BEFORE createVirtualDisplay!
        mp.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() {
                stopSharing()
                stopSelf()
            }
        }, h)

        val dm = resources.displayMetrics
        val captureW = (dm.widthPixels / 2).coerceIn(360, 720)
        val captureH = (dm.heightPixels / 2).coerceIn(640, 1280)
        val reader = ImageReader.newInstance(captureW, captureH, PixelFormat.RGBA_8888, 2)
        reader.setOnImageAvailableListener({ ir ->
            val img = ir.acquireLatestImage() ?: return@setOnImageAvailableListener
            try {
                val now = System.currentTimeMillis()
                if (now - lastFrameMs >= FRAME_INTERVAL_MS) {
                    val plane = img.planes[0]
                    val pixelStride = plane.pixelStride
                    val rowStride = plane.rowStride
                    val rowPadding = rowStride - pixelStride * img.width
                    val paddedWidth = img.width + rowPadding / pixelStride
                    val bmp = Bitmap.createBitmap(paddedWidth, img.height, Bitmap.Config.ARGB_8888)
                    bmp.copyPixelsFromBuffer(plane.buffer)
                    val cropped = if (rowPadding != 0) Bitmap.createBitmap(bmp, 0, 0, img.width, img.height) else bmp
                    val out = ByteArrayOutputStream()
                    cropped.compress(Bitmap.CompressFormat.JPEG, 58, out)
                    val bytes = out.toByteArray()
                    if (cropped !== bmp) cropped.recycle()
                    bmp.recycle()
                    lastFrameMs = now
                    (application as? KrishnaApp)?.liveSession?.sendVisualFrame(bytes, "screen")
                }
            } catch (_: Throwable) {
                // Skip transient frame conversion glitches cleanly
            } finally {
                img.close()
            }
        }, h)

        projection = mp
        imageReader = reader
        virtualDisplay = mp.createVirtualDisplay(
            "KrishnaLiveScreen",
            captureW,
            captureH,
            dm.densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader.surface,
            null,
            h
        )
        (application as? KrishnaApp)?.liveSession?.setScreenSharingActive(true)
        KrishnaRuntimeState.addLog("SCREEN", "Live screen sharing active (<= 1 FPS JPEG)", LogLevel.OK)
    }

    private fun stopSharing() {
        runCatching { virtualDisplay?.release() }
        runCatching { imageReader?.close() }
        runCatching { projection?.stop() }
        runCatching { thread?.quitSafely() }
        virtualDisplay = null
        imageReader = null
        projection = null
        thread = null
        handler = null
        (application as? KrishnaApp)?.liveSession?.setScreenSharingActive(false)
    }

    override fun onDestroy() {
        stopSharing()
        super.onDestroy()
    }

    private fun createChannel() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "KRISHNA AI Live Screen Share", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Shown whenever KRISHNA AI Live screen sharing is active."
            }
        )
    }

    private fun buildNotification(): Notification {
        val openPi = PendingIntent.getActivity(
            this, 7001, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopPi = PendingIntent.getService(
            this, 7002,
            Intent(this, KrishnaScreenShareService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_krishna_tile)
            .setContentTitle("KRISHNA AI Screen Sharing LIVE")
            .setContentText("Streaming screen frames (<= 1 FPS) to your active Live session.")
            .setOngoing(true)
            .setContentIntent(openPi)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop Sharing", stopPi)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "krishna_screen_share_channel"
        private const val NOTIF_ID = 1009
        private const val FRAME_INTERVAL_MS = 1_000L // Matches Gemini Live API JPEG <= 1 FPS
        const val ACTION_STOP = "com.krishna.ai.ACTION_STOP_SCREEN_SHARE"
        const val EXTRA_RESULT_CODE = "mp_result_code"
        const val EXTRA_RESULT_DATA = "mp_result_data"

        fun start(context: Context, resultCode: Int, data: Intent) {
            val intent = Intent(context, KrishnaScreenShareService::class.java).apply {
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_RESULT_DATA, data)
            }
            context.startForegroundService(intent)
        }

        fun stop(context: Context) {
            runCatching { context.stopService(Intent(context, KrishnaScreenShareService::class.java)) }
        }
    }
}
