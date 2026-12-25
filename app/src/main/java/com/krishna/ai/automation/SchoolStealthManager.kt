package com.krishna.ai.automation

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import com.krishna.ai.MainActivity
import com.krishna.ai.R
import com.krishna.ai.core.KrishnaRuntimeState
import com.krishna.ai.core.LogLevel
import com.krishna.ai.core.SecurityPolicy
import com.krishna.ai.data.SecureSettingsStore
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class ParsedTimeResult(
    val triggerAtMs: Long,
    val label: String
)

/**
 * Shared zero-hardcoding Hinglish/English time parser used by BOTH School Stealth Lock
 * and Scheduled Actions (SMS, Call, WhatsApp).
 */
object DynamicTimeParser {

    fun parseTime(rawCommand: String, nowMs: Long = System.currentTimeMillis()): ParsedTimeResult? {
        val lower = rawCommand.lowercase().trim()

        // 1. Relative durations: "30 min", "2 ghante", "1 hour baad"
        Regex("(\\d{1,3})\\s*(min|mins|minute|minutes|ghante|ghanta|hr|hrs|hour|hours)")
            .find(lower)?.let { m ->
                val n = m.groupValues[1].toLongOrNull() ?: return@let
                if (n <= 0L) return@let
                val unit = m.groupValues[2]
                val isHours = unit.startsWith("gh") || unit.startsWith("h")
                val target = nowMs + n * (if (isHours) 3_600_000L else 60_000L)
                return ParsedTimeResult(target, formatTime(target))
            }

        // 2. Clock times: "subah 7 baje", "raat 10:30 baje", "2 baje", "7:15 pm", "14:00"
        val clockRegex = Regex(
            "(?:(subah|morning|dopahar|afternoon|shaam|sham|evening|raat|night)\\s+)?(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm|baje)?"
        )
        val matches = clockRegex.findAll(lower).filter { m ->
            val period = m.groupValues[1]
            val minute = m.groupValues[3]
            val suffix = m.groupValues[4]
            period.isNotEmpty() || minute.isNotEmpty() || suffix.isNotEmpty()
        }.toList()

        val best = matches.firstOrNull() ?: return null
        val period = best.groupValues[1]
        var hour = best.groupValues[2].toIntOrNull() ?: return null
        val minute = best.groupValues[3].toIntOrNull() ?: 0
        val suffix = best.groupValues[4]

        if (hour !in 0..23 || minute !in 0..59) return null

        val isMorning = period in setOf("subah", "morning")
        val isAfternoonOrEvening = period in setOf("dopahar", "afternoon", "shaam", "sham", "evening", "raat", "night")

        when {
            suffix == "pm" && hour in 1..11 -> hour += 12
            suffix == "am" && hour == 12 -> hour = 0
            suffix == "baje" && hour in 1..11 -> {
                if (isAfternoonOrEvening) {
                    hour += 12
                } else if (!isMorning && hour in 1..6) {
                    // "2 baje school se wapas" naturally means 2 PM when unqualified
                    hour += 12
                }
            }
            isAfternoonOrEvening && hour in 1..11 -> hour += 12
            isMorning && hour == 12 -> hour = 0
        }

        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMs
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val forceTomorrow = lower.contains("kal ") || lower.startsWith("kal") || lower.contains("tomorrow")
        if (forceTomorrow || cal.timeInMillis <= nowMs + 15_000L) {
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        val target = cal.timeInMillis
        return ParsedTimeResult(target, formatTime(target))
    }

    fun formatTime(epochMs: Long): String {
        val fmt = SimpleDateFormat("EEE, hh:mm a", Locale.getDefault())
        return fmt.format(Date(epochMs))
    }
}

data class ParsedStealthCommand(
    val isUnlock: Boolean,
    val appNames: List<String>,
    val unlockAtMs: Long?,
    val timeLabel: String
)

object StealthCommandParser {

    fun parse(rawCommand: String, nowMs: Long = System.currentTimeMillis()): ParsedStealthCommand? {
        val lower = rawCommand.lowercase().trim()

        // Unlock commands
        val unlockPhrases = listOf(
            "unhide", "unlock", "main aa gaya", "main wapas aa gaya", "wapas aa gaya",
            "wapas aa gya", "main aa gya", "school se aa gaya", "stealth off",
            "lock hata", "lock band", "sab app dikhao", "sab apps unhide"
        )
        if (unlockPhrases.any { lower.contains(it) }) {
            return ParsedStealthCommand(isUnlock = true, appNames = emptyList(), unlockAtMs = null, timeLabel = "Now")
        }

        // Ignore background RAM cleaner / active app close commands (word boundary so Instagram/Telegram match!)
        if (listOf("background app", "faltu app", "active app band").any { lower.contains(it) } ||
            Regex("\\bram\\b").containsMatchIn(lower)
        ) {
            return null
        }

        // Ignore conversational/conditional rules like "agar me baat na manu to phone lock kar diya karo"
        val conversationalRulePhrases = listOf(
            "baat na", "bat na", "mana karu", "manu to", "agar me", "agar main",
            "nahi manu", "na manu", "na maanu", "nahi sunu", "open lock"
        )
        if (conversationalRulePhrases.any { lower.contains(it) }) return null

        val lockTriggers = listOf("hide", "lock kar", "lock karo", "stealth", "chhupa", "chupa", "block kar")
        if (lockTriggers.none { lower.contains(it) }) return null

        val timeResult = DynamicTimeParser.parseTime(rawCommand, nowMs)
        var cleaned = rawCommand
            .replace(Regex("(?i)^(hey\\s+|ok\\s+)?(max|krishna|jarvis|max-jarvis)[,\\s]+"), "")
            // Drop trailing reason/time clause ("jab tak...", "main 2 baje...", "2 baje tak", "until...", "for 2 hours")
            .replace(Regex("(?i)(?:,\\s*)?(?:\\bjab\\s+tak\\b.*|\\bmain\\s+.*|\\buntil\\s+.*|\\btill\\s+.*|\\bfor\\s+\\d+\\s*(?:min|mins|minute|minutes|hour|hours|hr|hrs|ghanta|ghante)\\b.*|\\b(?:subah|morning|dopahar|afternoon|shaam|evening|raat|night)?\\s*\\d{1,2}(?::\\d{2})?\\s*(?:am|pm|baje)\\b.*)$"), "")
            .replace(Regex("(?i)\\b(hide|lock|stealth|chhupa|chupa|block|kar\\s*do|kar\\s*diya|karo|mode|on|please|apps?|app|phone|mobile|screen)\\b"), " ")
            .replace(Regex("(?i),|\\b(aur|and)\\b"), "|")
            .trim()

        val apps = cleaned.split("|")
            .map { it.replace(Regex("\\s+"), " ").trim().trim('.', ',', '-') }
            .filter { it.length >= 2 && it.split(" ").size <= 4 }
            .distinct()

        // If user didn't name any app and only said generic "lock karo / phone lock", let AI chat handle it
        if (apps.isEmpty()) return null

        return ParsedStealthCommand(
            isUnlock = false,
            appNames = apps,
            unlockAtMs = timeResult?.triggerAtMs,
            timeLabel = timeResult?.label ?: "Manual (jab tak aap 'unhide' na bolo)"
        )
    }
}

/**
 * Dynamic School Stealth / Focus App Locker using AccessibilityService + optional Overlay card + AlarmManager.
 * Strictly protects essential OS/settings/dialer/emergency/UPI apps so users can never lock themselves out.
 */
object SchoolStealthManager {

    private const val REQ_CODE_UNLOCK = 7201
    private const val CHANNEL_STEALTH = "krishna_stealth_channel"
    private const val NOTIF_ID = 7202

    private val NEVER_LOCK_PACKAGES = setOf(
        "android",
        "com.android.settings",
        "com.android.systemui",
        "com.miui.securitycenter",
        "com.miui.home",
        "com.android.phone",
        "com.android.server.telecom",
        "com.android.dialer",
        "com.google.android.dialer",
        "com.android.emergency",
        "com.google.android.apps.messaging"
    )

    fun isProtectedPackage(pkg: String, ownPkg: String): Boolean {
        if (pkg.isBlank() || pkg == ownPkg) return true
        if (pkg in NEVER_LOCK_PACKAGES) return true
        if (pkg.contains("launcher", ignoreCase = true) || pkg.contains("home", ignoreCase = true) && pkg.startsWith("com.miui")) return true
        return SecurityPolicy.isPackageBlocked(pkg)
    }

    fun activate(context: Context, packages: Set<String>, unlockAtMs: Long?): Set<String> {
        val safe = packages.filterNot { isProtectedPackage(it, context.packageName) }.toSet()
        if (safe.isEmpty()) return emptySet()
        val settings = SecureSettingsStore(context)
        settings.stealthActive = true
        settings.stealthLockedPackages = safe
        settings.stealthUnlockAtMs = unlockAtMs ?: 0L
        KrishnaRuntimeState.setStealthActive(true, safe.size, unlockAtMs)

        if (unlockAtMs != null && unlockAtMs > System.currentTimeMillis()) {
            scheduleAutoUnlock(context, unlockAtMs)
        } else {
            cancelAutoUnlock(context)
        }
        KrishnaRuntimeState.addLog(
            "STEALTH",
            "School Stealth ON (${safe.size} app(s), unlock=${unlockAtMs?.let { DynamicTimeParser.formatTime(it) } ?: "manual"})",
            LogLevel.OK
        )
        return safe
    }

    fun deactivate(context: Context, notify: Boolean = false) {
        val settings = SecureSettingsStore(context)
        settings.stealthActive = false
        settings.stealthLockedPackages = emptySet()
        settings.stealthUnlockAtMs = 0L
        cancelAutoUnlock(context)
        KrishnaRuntimeState.setStealthActive(false, 0, null)
        KrishnaRuntimeState.addLog("STEALTH", "School Stealth OFF — all apps unlocked", LogLevel.OK)
        if (notify) {
            postUnlockNotification(context, "${settings.assistantName} — Stealth Unlocked", "Scheduled return time ho gaya hai. Sab apps unlock kar diye gaye!")
        }
    }

    fun shouldBlock(context: Context, pkg: String): Boolean {
        if (isProtectedPackage(pkg, context.packageName)) return false
        val settings = SecureSettingsStore(context)
        if (!settings.stealthActive) return false
        val unlockAt = settings.stealthUnlockAtMs
        if (unlockAt in 1L..System.currentTimeMillis()) {
            deactivate(context, notify = true)
            return false
        }
        return pkg in settings.stealthLockedPackages
    }

    fun rescheduleOnBoot(context: Context) {
        val settings = SecureSettingsStore(context)
        if (!settings.stealthActive) return
        val unlockAt = settings.stealthUnlockAtMs
        when {
            unlockAt > 0L && unlockAt <= System.currentTimeMillis() -> deactivate(context, notify = true)
            unlockAt > System.currentTimeMillis() -> {
                scheduleAutoUnlock(context, unlockAt)
                KrishnaRuntimeState.setStealthActive(true, settings.stealthLockedPackages.size, unlockAt)
            }
            else -> KrishnaRuntimeState.setStealthActive(true, settings.stealthLockedPackages.size, null)
        }
    }

    private fun scheduleAutoUnlock(context: Context, triggerAtMs: Long) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = PendingIntent.getBroadcast(
            context,
            REQ_CODE_UNLOCK,
            Intent(context, StealthUnlockReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) am.canScheduleExactAlarms() else true
        runCatching {
            if (canExact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi)
        }.onFailure {
            runCatching { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi) }
        }
    }

    private fun cancelAutoUnlock(context: Context) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = PendingIntent.getBroadcast(
            context,
            REQ_CODE_UNLOCK,
            Intent(context, StealthUnlockReceiver::class.java),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        ) ?: return
        am.cancel(pi)
    }

    private fun postUnlockNotification(context: Context, title: String, body: String) {
        runCatching {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_STEALTH, "Stealth Lock Alerts", NotificationManager.IMPORTANCE_HIGH)
            )
            val openPi = PendingIntent.getActivity(
                context, 7203, Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            nm.notify(
                NOTIF_ID,
                NotificationCompat.Builder(context, CHANNEL_STEALTH)
                    .setSmallIcon(R.drawable.ic_krishna_tile)
                    .setContentTitle(title)
                    .setContentText(body)
                    .setAutoCancel(true)
                    .setContentIntent(openPi)
                    .build()
            )
        }
    }

    @Volatile
    private var lastOverlayShownMs = 0L

    fun showLockOverlayBriefly(context: Context, assistantName: String, unlockAtMs: Long) {
        val now = System.currentTimeMillis()
        if (now - lastOverlayShownMs < 1500L) return
        if (!Settings.canDrawOverlays(context)) return
        lastOverlayShownMs = now

        runCatching {
            val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
            val dp = { v: Int ->
                TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), context.resources.displayMetrics).toInt()
            }
            val root = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(28), dp(28), dp(28), dp(28))
                setBackgroundColor(Color.parseColor("#E8050A14"))
            }
            val card = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(24), dp(24), dp(24), dp(24))
                background = GradientDrawable().apply {
                    cornerRadius = dp(20).toFloat()
                    setColor(Color.parseColor("#FF0B1220"))
                    setStroke(dp(2), Color.parseColor("#22D3EE"))
                }
            }
            val title = TextView(context).apply {
                text = context.getString(R.string.stealth_lock_title, assistantName)
                textSize = 20f
                setTextColor(Color.parseColor("#22D3EE"))
                gravity = Gravity.CENTER
            }
            val msg = TextView(context).apply {
                text = if (unlockAtMs > 0L) {
                    context.getString(R.string.stealth_lock_body_until, DynamicTimeParser.formatTime(unlockAtMs))
                } else {
                    context.getString(R.string.stealth_lock_body_manual)
                }
                textSize = 14f
                setTextColor(Color.parseColor("#E2E8F0"))
                gravity = Gravity.CENTER
                setPadding(0, dp(12), 0, dp(16))
            }
            val safeDismiss = {
                if (root.isAttachedToWindow) {
                    runCatching { wm.removeView(root) }
                }
            }
            val btn = Button(context).apply {
                text = context.getString(R.string.stealth_lock_ok)
                setOnClickListener { safeDismiss() }
            }
            card.addView(title)
            card.addView(msg)
            card.addView(btn)
            root.addView(card)

            val lp = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            )
            wm.addView(root, lp)
            root.postDelayed({ safeDismiss() }, 4_000L)
        }
    }
}

class StealthUnlockReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        SchoolStealthManager.deactivate(context, notify = true)
    }
}
