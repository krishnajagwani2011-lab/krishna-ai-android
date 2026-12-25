package com.krishna.ai.live

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.graphics.Matrix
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.ByteArrayOutputStream

/**
 * Native Android Camera2 live preview + <= 1 FPS JPEG frame streamer (zero external CameraX download fragility).
 * Defaults to the **front camera** so Gemini Live can see your face right away; tap Flip for rear camera.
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
    private var useFrontCamera = true
    private var sensorOrientation = 270
    private var lastFrameSentMs = 0L

    private val _isFrontFacing = MutableStateFlow(true)
    val isFrontFacing: StateFlow<Boolean> = _isFrontFacing.asStateFlow()

    fun isRunning(): Boolean = cameraDevice != null

    fun flipCamera(surfaceTexture: SurfaceTexture?) {
        useFrontCamera = !useFrontCamera
        _isFrontFacing.value = useFrontCamera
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
        val chars = runCatching { mgr.getCameraCharacteristics(camId) }.getOrNull()
        val actualFacing = chars?.get(CameraCharacteristics.LENS_FACING)
        useFrontCamera = (actualFacing == CameraCharacteristics.LENS_FACING_FRONT)
        _isFrontFacing.value = useFrontCamera
        sensorOrientation = chars?.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: if (useFrontCamera) 270 else 90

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
                    val compact = downscaleAndRotateJpeg(
                        raw = raw,
                        maxSide = 640,
                        quality = 66,
                        degrees = sensorOrientation,
                        mirrorHorizontal = useFrontCamera
                    )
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

    private fun downscaleAndRotateJpeg(
        raw: ByteArray,
        maxSide: Int,
        quality: Int,
        degrees: Int,
        mirrorHorizontal: Boolean
    ): ByteArray? = runCatching {
        val bmp = BitmapFactory.decodeByteArray(raw, 0, raw.size) ?: return null
        val scale = minOf(maxSide.toFloat() / bmp.width, maxSide.toFloat() / bmp.height, 1f)
        val matrix = Matrix().apply {
            if (scale < 1f) postScale(scale, scale)
            if (degrees != 0) postRotate(degrees.toFloat())
            if (mirrorHorizontal) postScale(-1f, 1f)
        }
        val transformed = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, matrix, true)
        val out = ByteArrayOutputStream()
        transformed.compress(Bitmap.CompressFormat.JPEG, quality, out)
        if (transformed !== bmp) transformed.recycle()
        bmp.recycle()
        out.toByteArray()
    }.getOrNull()

    companion object {
        private const val FRAME_INTERVAL_MS = 1_000L // Matches Gemini Live API JPEG <= 1 FPS
    }
}
