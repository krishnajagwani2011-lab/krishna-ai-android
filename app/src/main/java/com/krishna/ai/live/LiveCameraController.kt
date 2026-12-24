package com.krishna.ai.live

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import android.view.Surface
import java.io.ByteArrayOutputStream

/**
 * Native Android Camera2 live preview + <= 1 FPS JPEG frame streamer (zero external CameraX download fragility).
 * Honestly throttles frames to 1000ms intervals to match the Gemini Live API JPEG <= 1 FPS spec.
 */
class LiveCameraController(
    private val context: Context,
    private val onJpegFrame: (ByteArray) -> Unit,
    private val onError: (String) -> Unit
) {
    private var thread: HandlerThread? = null
    private var handler: Handler? = null
    private var cameraDevice: CameraDevice? = null
    private var session: CameraCaptureSession? = null
    private var imageReader: ImageReader? = null
    private var useFrontCamera = false
    private var lastFrameSentMs = 0L

    fun isRunning(): Boolean = cameraDevice != null

    fun flipCamera(surfaceTexture: SurfaceTexture?) {
        useFrontCamera = !useFrontCamera
        stop()
        if (surfaceTexture != null) start(surfaceTexture)
    }

    @SuppressLint("MissingPermission")
    fun start(surfaceTexture: SurfaceTexture) {
        stop()
        val mgr = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: run {
            onError("Camera service unavailable.")
            return
        }
        val targetFacing = if (useFrontCamera) CameraCharacteristics.LENS_FACING_FRONT else CameraCharacteristics.LENS_FACING_BACK
        val camId = mgr.cameraIdList.firstOrNull { id ->
            mgr.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING) == targetFacing
        } ?: mgr.cameraIdList.firstOrNull() ?: run {
            onError("No camera found on this device.")
            return
        }

        val ht = HandlerThread("KrishnaLiveCam").apply { start() }
        val h = Handler(ht.looper)
        thread = ht
        handler = h

        val reader = ImageReader.newInstance(640, 480, ImageFormat.JPEG, 2)
        reader.setOnImageAvailableListener({ ir ->
            val img = ir.acquireLatestImage() ?: return@setOnImageAvailableListener
            try {
                val now = System.currentTimeMillis()
                if (now - lastFrameSentMs >= FRAME_INTERVAL_MS) {
                    val buf = img.planes[0].buffer
                    val raw = ByteArray(buf.remaining()).also { buf.get(it) }
                    val compact = downscaleJpeg(raw, maxSide = 640, quality = 62)
                    if (compact != null) {
                        lastFrameSentMs = now
                        onJpegFrame(compact)
                    }
                }
            } finally {
                img.close()
            }
        }, h)
        imageReader = reader

        runCatching {
            mgr.openCamera(camId, object : CameraDevice.StateCallback() {
                override fun onOpened(camera: CameraDevice) {
                    cameraDevice = camera
                    surfaceTexture.setDefaultBufferSize(640, 480)
                    val previewSurface = Surface(surfaceTexture)
                    val targets = listOf(previewSurface, reader.surface)
                    runCatching {
                        val req = camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                            addTarget(previewSurface)
                            addTarget(reader.surface)
                            set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
                        }
                        @Suppress("DEPRECATION")
                        camera.createCaptureSession(targets, object : CameraCaptureSession.StateCallback() {
                            override fun onConfigured(s: CameraCaptureSession) {
                                session = s
                                runCatching { s.setRepeatingRequest(req.build(), null, h) }
                            }
                            override fun onConfigureFailed(s: CameraCaptureSession) {
                                onError("Camera preview session failed.")
                            }
                        }, h)
                    }.onFailure { onError("Camera session error: ${it.message}") }
                }

                override fun onDisconnected(camera: CameraDevice) {
                    stop()
                }

                override fun onError(camera: CameraDevice, error: Int) {
                    onError("Camera error ($error)")
                    stop()
                }
            }, h)
        }.onFailure {
            onError("Camera open failed: ${it.message}")
            stop()
        }
    }

    fun stop() {
        runCatching { session?.close() }
        runCatching { cameraDevice?.close() }
        runCatching { imageReader?.close() }
        runCatching { thread?.quitSafely() }
        session = null
        cameraDevice = null
        imageReader = null
        thread = null
        handler = null
    }

    private fun downscaleJpeg(raw: ByteArray, maxSide: Int, quality: Int): ByteArray? = runCatching {
        val bmp = BitmapFactory.decodeByteArray(raw, 0, raw.size) ?: return null
        val scale = minOf(maxSide.toFloat() / bmp.width, maxSide.toFloat() / bmp.height, 1f)
        val scaled = if (scale < 1f) {
            Bitmap.createScaledBitmap(
                bmp,
                (bmp.width * scale).toInt().coerceAtLeast(1),
                (bmp.height * scale).toInt().coerceAtLeast(1),
                true
            )
        } else bmp
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
        if (scaled !== bmp) scaled.recycle()
        bmp.recycle()
        out.toByteArray()
    }.getOrNull()

    companion object {
        private const val FRAME_INTERVAL_MS = 1_000L // Matches Gemini Live API JPEG <= 1 FPS
    }
}
