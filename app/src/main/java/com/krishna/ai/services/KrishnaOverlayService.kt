package com.krishna.ai.services

import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import com.krishna.ai.KrishnaApp
import com.krishna.ai.MainActivity
import com.krishna.ai.core.KrishnaRuntimeState
import com.krishna.ai.core.LogLevel
import com.krishna.ai.device.HyperOsHelper
import com.krishna.ai.ui.VoiceCommandActivity
import kotlin.math.abs

/**
 * Draggable Floating Overlay Orb (SYSTEM_ALERT_WINDOW) for Redmi 14C / HyperOS & Android 8+.
 * Provides 1-tap Speak, Explain My Screen, Live Voice/Cam/Screen, Open App, and Hide actions.
 */
class KrishnaOverlayService : Service() {

    private var windowManager: WindowManager? = null
    private var rootView: LinearLayout? = null
    private var menuRow: LinearLayout? = null
    private var params: WindowManager.LayoutParams? = null
    private var expanded = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        if (!Settings.canDrawOverlays(this)) {
            KrishnaRuntimeState.setError("Overlay permission ('Display over other apps') enable karein Floating Orb ke liye.")
            KrishnaRuntimeState.setOverlayRunning(false)
            stopSelf()
            return
        }
        buildOverlay()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    private fun dp(value: Int): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP,
        value.toFloat(),
        resources.displayMetrics
    ).toInt()

    private fun buildOverlay() {
        val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        windowManager = wm

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            },
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(12)
            y = dp(240)
        }
        params = lp

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val orb = TextView(this).apply {
            text = "✦"
            textSize = 20f
            setTextColor(Color.parseColor("#03141C"))
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#22D3EE"))
                setStroke(dp(2), Color.parseColor("#E0F2FE"))
            }
            elevation = dp(8).toFloat()
        }
        container.addView(orb, LinearLayout.LayoutParams(dp(48), dp(48)))

        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            visibility = View.GONE
            setPadding(dp(8), dp(6), dp(8), dp(6))
            background = GradientDrawable().apply {
                cornerRadius = dp(20).toFloat()
                setColor(Color.parseColor("#E60B1220"))
                setStroke(dp(1), Color.parseColor("#22D3EE"))
            }
        }
        val panelLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { leftMargin = dp(6) }

        fun actionPill(label: String, accentHex: String = "#E2E8F0", onClick: () -> Unit): TextView =
            TextView(this).apply {
                text = label
                textSize = 11f
                setTextColor(Color.parseColor(accentHex))
                setPadding(dp(8), dp(6), dp(8), dp(6))
                setOnClickListener {
                    expanded = false
                    panel.visibility = View.GONE
                    onClick()
                }
            }

        panel.addView(actionPill("Speak", "#22D3EE") {
            runCatching {
                startActivity(
                    Intent(this, VoiceCommandActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                )
            }
        })
        panel.addView(actionPill("Explain", "#34D399") {
            val access = KrishnaAccessibilityService.instance
            val app = application as? KrishnaApp
            if (access != null && app != null) {
                val summary = access.captureScreenSummary(30)
                app.orchestrator.submitCommand(
                    rawCommand = "Meri current screen explain karo aur koi error ho to simple Hinglish mein batao:\n$summary",
                    source = "overlay_explain"
                )
                runCatching {
                    startActivity(
                        Intent(this, MainActivity::class.java)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    )
                }
            } else {
                // Fall back to opening the Live tab for explicit MediaProjection screen sharing
                runCatching {
                    startActivity(
                        Intent(Intent.ACTION_VIEW, Uri.parse("krishnaai://live"), this, MainActivity::class.java)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    )
                }
            }
        })
        panel.addView(actionPill("Live", "#F59E0B") {
            runCatching {
                startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse("krishnaai://live"), this, MainActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                )
            }
        })
        panel.addView(actionPill("Open") {
            runCatching {
                startActivity(
                    Intent(this, MainActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                )
            }
        })
        panel.addView(actionPill("✕", "#FB7185") {
            (application as? KrishnaApp)?.settings?.overlayEnabled = false
            stopSelf()
        })

        container.addView(panel, panelLp)
        menuRow = panel

        var initialX = 0
        var initialY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false

        orb.setOnTouchListener { _, event ->
            val current = params ?: return@setOnTouchListener false
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = current.x
                    initialY = current.y
                    touchX = event.rawX
                    touchY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (abs(dx) > 10 || abs(dy) > 10) moved = true
                    current.x = (initialX + dx).coerceAtLeast(0)
                    current.y = (initialY + dy).coerceAtLeast(dp(24))
                    runCatching { windowManager?.updateViewLayout(container, current) }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        expanded = !expanded
                        panel.visibility = if (expanded) View.VISIBLE else View.GONE
                    }
                    true
                }
                else -> false
            }
        }

        val added = runCatching {
            wm.addView(container, lp)
            rootView = container
            true
        }.onFailure {
            KrishnaRuntimeState.addLog("OVERLAY", "Could not show Floating Orb: ${it.message}", LogLevel.WARN)
            KrishnaRuntimeState.setError("Floating Orb open nahi hua: ${it.message}")
            stopSelf()
        }.getOrDefault(false)

        if (added) {
            KrishnaRuntimeState.setOverlayRunning(true)
            KrishnaRuntimeState.addLog("OVERLAY", "Floating Orb active", LogLevel.OK)
        }
    }

    override fun onDestroy() {
        rootView?.let { v -> runCatching { windowManager?.removeView(v) } }
        rootView = null
        menuRow = null
        KrishnaRuntimeState.setOverlayRunning(false)
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "com.krishna.ai.ACTION_STOP_OVERLAY"

        fun start(context: Context): Boolean {
            if (!HyperOsHelper.canDrawOverlays(context)) {
                KrishnaRuntimeState.setError("Pehle 'Display over other apps' permission allow karein.")
                return false
            }
            return runCatching {
                context.startService(Intent(context, KrishnaOverlayService::class.java))
                true
            }.onFailure {
                KrishnaRuntimeState.addLog("OVERLAY", "Start failed: ${it.message}", LogLevel.WARN)
            }.getOrDefault(false)
        }

        fun stop(context: Context) {
            runCatching { context.stopService(Intent(context, KrishnaOverlayService::class.java)) }
        }
    }
}
