package com.krishna.ai.device

import android.app.ActivityManager
import android.app.AppOpsManager
import android.app.KeyguardManager
import android.app.usage.UsageStatsManager
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.os.Process
import android.os.StatFs
import android.provider.Settings

data class DeviceInfo(
    val brand: String,
    val model: String,
    val androidVersion: String,
    val sdkInt: Int,
    val hardware: String,
    val isScreenOn: Boolean,
    val isDeviceLocked: Boolean
)

data class BatteryReport(
    val levelPercent: Int,
    val isCharging: Boolean,
    val plugType: String,
    val temperatureC: Float,
    val voltageMv: Int,
    val healthLabel: String
)

data class StorageReport(
    val totalGb: Float,
    val freeGb: Float,
    val usedPercent: Int,
    val isLowSpace: Boolean
)

data class AppUsageItem(
    val packageName: String,
    val label: String,
    val foregroundMinutes: Long
)

data class UsageAccessReport(
    val permissionGranted: Boolean,
    val topApps24h: List<AppUsageItem>
)

data class NetworkReport(
    val connectionType: String,
    val isConnected: Boolean,
    val bluetoothEnabled: Boolean?
)

data class PhoneHealthReport(
    val generatedAtMs: Long,
    val device: DeviceInfo,
    val battery: BatteryReport,
    val storage: StorageReport,
    val ramFreeMb: Long,
    val ramTotalMb: Long,
    val network: NetworkReport,
    val usage: UsageAccessReport,
    val issues: List<String>,
    val recommendations: List<String>,
    val overallScore: Int
) {
    fun toReadableSummary(): String = buildString {
        appendLine("📱 ${device.brand} ${device.model} (Android ${device.androidVersion}, API ${device.sdkInt})")
        appendLine("Score: $overallScore/100 • Screen: ${if (device.isScreenOn) "ON" else "OFF"} • Lock: ${if (device.isDeviceLocked) "Locked" else "Unlocked"}")
        appendLine("🔋 Battery: ${battery.levelPercent}% (${if (battery.isCharging) "Charging/${battery.plugType}" else "Discharging"}), ${"%.1f".format(battery.temperatureC)}°C, Health: ${battery.healthLabel}")
        appendLine("💾 Storage: ${"%.1f".format(storage.freeGb)} GB free / ${"%.1f".format(storage.totalGb)} GB (${storage.usedPercent}% used)")
        appendLine("🧠 RAM: $ramFreeMb MB free / $ramTotalMb MB total")
        appendLine("📶 Network: ${network.connectionType} • BT: ${when (network.bluetoothEnabled) { true -> "ON"; false -> "OFF"; null -> "Unavailable" }}")
        if (usage.permissionGranted) {
            val top = usage.topApps24h.take(5).joinToString(", ") { "${it.label} (${it.foregroundMinutes}m)" }
            appendLine("📊 Top Apps (24h): ${top.ifBlank { "No recent usage recorded" }}")
        } else {
            appendLine("📊 App Usage: Usage Access permission off (enable in Setup to see real top apps).")
        }
        if (issues.isNotEmpty()) {
            appendLine("⚠️ Issues:")
            issues.forEach { appendLine("  • $it") }
        }
        if (recommendations.isNotEmpty()) {
            appendLine("💡 Suggestions:")
            recommendations.forEach { appendLine("  • $it") }
        }
        appendLine("Note: Power OFF state mein app run nahi hoti; device restart ke baad permitted services/reminders resume hote hain.")
    }.trimEnd()
}

class DeviceInfoManager(private val context: Context) {
    fun read(): DeviceInfo {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        return DeviceInfo(
            brand = Build.BRAND.orEmpty().replaceFirstChar { it.uppercase() },
            model = Build.MODEL.orEmpty(),
            androidVersion = Build.VERSION.RELEASE.orEmpty(),
            sdkInt = Build.VERSION.SDK_INT,
            hardware = Build.HARDWARE.orEmpty(),
            isScreenOn = pm?.isInteractive ?: true,
            isDeviceLocked = km?.isKeyguardLocked ?: false
        )
    }
}

class BatteryMonitor(private val context: Context) {
    fun read(): BatteryReport {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (level >= 0 && scale > 0) (level * 100) / scale else 100
        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        val plugged = intent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val plugType = when (plugged) {
            BatteryManager.BATTERY_PLUGGED_AC -> "AC"
            BatteryManager.BATTERY_PLUGGED_USB -> "USB"
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> "Wireless"
            else -> "None"
        }
        val tempTenths = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 300) ?: 300
        val voltage = intent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0
        val health = when (intent?.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_UNKNOWN)) {
            BatteryManager.BATTERY_HEALTH_GOOD -> "Good"
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Overheat"
            BatteryManager.BATTERY_HEALTH_DEAD -> "Dead"
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Over Voltage"
            BatteryManager.BATTERY_HEALTH_COLD -> "Cold"
            else -> "Unknown"
        }
        return BatteryReport(pct, charging, plugType, tempTenths / 10f, voltage, health)
    }
}

class StorageAnalyzer {
    fun read(): StorageReport = runCatching {
        val stat = StatFs(Environment.getDataDirectory().path)
        val total = stat.blockCountLong * stat.blockSizeLong
        val free = stat.availableBlocksLong * stat.blockSizeLong
        val totalGb = total / (1024f * 1024f * 1024f)
        val freeGb = free / (1024f * 1024f * 1024f)
        val usedPct = if (total > 0) (((total - free) * 100L) / total).toInt().coerceIn(0, 100) else 0
        StorageReport(totalGb, freeGb, usedPct, freeGb <= 2.5f || usedPct >= 90)
    }.getOrDefault(StorageReport(0f, 0f, 0, false))
}

class AppUsageAnalyzer(private val context: Context) {
    @Suppress("DEPRECATION")
    fun hasUsageAccess(): Boolean = runCatching {
        val ops = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        } else {
            ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        }
        mode == AppOpsManager.MODE_ALLOWED
    }.getOrDefault(false)

    fun openUsageAccessSettings() {
        runCatching {
            context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    fun readTopApps24h(): UsageAccessReport {
        if (!hasUsageAccess()) return UsageAccessReport(permissionGranted = false, topApps24h = emptyList())
        return runCatching {
            val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
            val end = System.currentTimeMillis()
            val start = end - 24L * 60 * 60 * 1000
            val pm = context.packageManager
            val agg = usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, start, end)
                .orEmpty()
                .filter { it.totalTimeInForeground >= 60_000L }
                .groupBy { it.packageName }
                .map { (pkg, entries) ->
                    val mins = entries.sumOf { it.totalTimeInForeground } / 60_000L
                    val label = runCatching {
                        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
                    }.getOrDefault(pkg.substringAfterLast('.'))
                    AppUsageItem(pkg, label, mins)
                }
                .sortedByDescending { it.foregroundMinutes }
                .take(8)
            UsageAccessReport(permissionGranted = true, topApps24h = agg)
        }.getOrDefault(UsageAccessReport(permissionGranted = true, topApps24h = emptyList()))
    }
}

class NetworkStatusManager(private val context: Context) {
    fun read(): NetworkReport {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val caps = cm?.activeNetwork?.let { cm.getNetworkCapabilities(it) }
        val (type, connected) = when {
            caps == null -> "Offline" to false
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi" to true
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile Data" to true
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet" to true
            else -> "Connected" to true
        }
        val btEnabled = runCatching {
            (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter?.isEnabled
        }.getOrNull()
        return NetworkReport(type, connected, btEnabled)
    }
}

object PhoneHealthReportBuilder {
    fun build(
        device: DeviceInfo,
        battery: BatteryReport,
        storage: StorageReport,
        ramFreeMb: Long,
        ramTotalMb: Long,
        network: NetworkReport,
        usage: UsageAccessReport,
        nowMs: Long = System.currentTimeMillis()
    ): PhoneHealthReport {
        val issues = mutableListOf<String>()
        val recs = mutableListOf<String>()
        var score = 100

        if (battery.temperatureC >= 42f) {
            issues += "Phone warm/hot hai (${"%.1f".format(battery.temperatureC)}°C)."
            recs += "Heavy apps/games pause karein, charging ke waqt phone avoid karein."
            score -= 22
        }
        if (!battery.isCharging && battery.levelPercent <= 20) {
            issues += "Battery low hai (${battery.levelPercent}%)."
            recs += "Battery Saver on karein ya charger lagayein."
            score -= 15
        }
        if (battery.healthLabel in setOf("Overheat", "Dead", "Over Voltage")) {
            issues += "Battery health warning: ${battery.healthLabel}."
            recs += "Service center check karwayein agar issue repeat ho."
            score -= 18
        }
        if (storage.isLowSpace) {
            issues += "Storage kam hai (${"%.1f".format(storage.freeGb)} GB free, ${storage.usedPercent}% used)."
            recs += "Old videos/downloads aur unused apps clean karein."
            score -= 20
        }
        if (ramTotalMb > 0 && ramFreeMb < 750L) {
            issues += "Available RAM kam hai ($ramFreeMb MB free)."
            recs += "KRISHNA AI ke Clean RAM button se idle background apps saaf karein."
            score -= 15
        }
        if (!network.isConnected) {
            issues += "Internet offline hai."
            recs += "Wi-Fi ya Mobile Data check karein."
            score -= 5
        }
        if (usage.permissionGranted && usage.topApps24h.firstOrNull()?.foregroundMinutes ?: 0L >= 180L) {
            val top = usage.topApps24h.first()
            recs += "${top.label} last 24h mein ${top.foregroundMinutes} min use hua — screen break & battery balance rakhein."
        }
        if (issues.isEmpty()) {
            recs += "Phone condition healthy lag rahi hai — regular backups aur updates rakhte rahein."
        }
        return PhoneHealthReport(
            generatedAtMs = nowMs,
            device = device,
            battery = battery,
            storage = storage,
            ramFreeMb = ramFreeMb,
            ramTotalMb = ramTotalMb,
            network = network,
            usage = usage,
            issues = issues,
            recommendations = recs,
            overallScore = score.coerceIn(10, 100)
        )
    }
}

class DeviceIntelligenceEngine(private val context: Context) {
    val deviceInfo = DeviceInfoManager(context)
    val batteryMonitor = BatteryMonitor(context)
    val storageAnalyzer = StorageAnalyzer()
    val usageAnalyzer = AppUsageAnalyzer(context)
    val networkManager = NetworkStatusManager(context)

    fun generateReport(): PhoneHealthReport {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val mi = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(mi)
        val freeMb = if (am != null) mi.availMem / (1024L * 1024L) else 0L
        val totalMb = if (am != null) mi.totalMem / (1024L * 1024L) else 0L
        return PhoneHealthReportBuilder.build(
            device = deviceInfo.read(),
            battery = batteryMonitor.read(),
            storage = storageAnalyzer.read(),
            ramFreeMb = freeMb,
            ramTotalMb = totalMb,
            network = networkManager.read(),
            usage = usageAnalyzer.readTopApps24h()
        )
    }

    fun readNextAlarmSummary(): String = runCatching {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? android.app.AlarmManager
        val next = am?.nextAlarmClock ?: return "Abhi koi system alarm set nahi hai."
        val fmt = java.text.SimpleDateFormat("EEE, hh:mm a", java.util.Locale.getDefault())
        "Agla alarm: ${fmt.format(java.util.Date(next.triggerTime))}."
    }.getOrElse { "Alarm info abhi readable nahi hai." }

    fun readDailyScreenTimeSummary(): String {
        val report = usageAnalyzer.readTopApps24h()
        if (!report.permissionGranted) {
            return "Daily screen time dekhne ke liye Setup Wizard mein Usage Access ON karein."
        }
        val totalMins = report.topApps24h.sumOf { it.foregroundMinutes }
        val hrs = totalMins / 60L
        val mins = totalMins % 60L
        val topList = report.topApps24h.take(4).joinToString(", ") { "${it.label} (${it.foregroundMinutes}m)" }
        val timeText = if (hrs > 0) "${hrs}h ${mins}m" else "${mins}m"
        return if (topList.isNotBlank()) {
            "Last 24h screen time (top apps): ~$timeText. Top: $topList."
        } else {
            "Last 24h mein abhi koi significant app usage record nahi mila."
        }
    }

    fun readUpcomingCalendarSummary(): String {
        val granted = androidx.core.content.ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.READ_CALENDAR
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (!granted) {
            return "Calendar events padhne ke liye Calendar permission grant nahi hai (local reminders abhi bhi chalte hain)."
        }
        return runCatching {
            val now = System.currentTimeMillis()
            val end = now + 24L * 60 * 60 * 1000
            val uriBuilder = android.provider.CalendarContract.Instances.CONTENT_URI.buildUpon()
            android.content.ContentUris.appendId(uriBuilder, now)
            android.content.ContentUris.appendId(uriBuilder, end)
            val projection = arrayOf(
                android.provider.CalendarContract.Instances.TITLE,
                android.provider.CalendarContract.Instances.BEGIN
            )
            val events = mutableListOf<String>()
            val fmt = java.text.SimpleDateFormat("hh:mm a", java.util.Locale.getDefault())
            context.contentResolver.query(uriBuilder.build(), projection, null, null, "${android.provider.CalendarContract.Instances.BEGIN} ASC")?.use { c ->
                while (c.moveToNext() && events.size < 5) {
                    val title = c.getString(0)?.trim().orEmpty().ifEmpty { "(Untitled event)" }
                    val begin = c.getLong(1)
                    events += "${fmt.format(java.util.Date(begin))} — $title"
                }
            }
            if (events.isEmpty()) "Agle 24 ghante mein koi calendar event nahi hai."
            else "Upcoming events:\n" + events.joinToString("\n") { "• $it" }
        }.getOrElse { "Calendar read nahi ho paya." }
    }
}

