package com.krishna.ai.monitor

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Environment
import android.os.StatFs
import com.krishna.ai.core.DeviceHealthSnapshot

class DeviceHealthMonitor(private val context: Context) {

    fun capture(): DeviceHealthSnapshot {
        val batteryIntent = runCatching {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val batteryPct = if (level >= 0 && scale > 0) ((level * 100f) / scale).toInt() else 100
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        val tempTenths = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 320) ?: 320
        val tempC = tempTenths / 10f

        var ramFreeMb = 0L
        var ramTotalMb = 0L
        runCatching {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val memInfo = ActivityManager.MemoryInfo()
            am?.getMemoryInfo(memInfo)
            ramFreeMb = memInfo.availMem / (1024L * 1024L)
            ramTotalMb = memInfo.totalMem / (1024L * 1024L)
        }

        val storageFreeGb = runCatching {
            val stat = StatFs(Environment.getDataDirectory().path)
            (stat.availableBytes.toDouble() / (1024.0 * 1024.0 * 1024.0)).toFloat()
        }.getOrDefault(0f)

        val (netLabel, connected) = readNetworkStatus()

        return DeviceHealthSnapshot(
            batteryPercent = batteryPct,
            isCharging = charging,
            temperatureCelsius = tempC,
            ramFreeMb = ramFreeMb,
            ramTotalMb = ramTotalMb,
            storageFreeGb = storageFreeGb,
            networkStatus = netLabel,
            isConnected = connected
        )
    }

    private fun readNetworkStatus(): Pair<String, Boolean> = runCatching {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return@runCatching "Offline" to false
        val active = cm.activeNetwork ?: return@runCatching "Offline" to false
        val caps = cm.getNetworkCapabilities(active) ?: return@runCatching "Offline" to false
        val connected = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        when {
            !connected -> "No Internet" to false
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi" to true
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile Data" to true
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet" to true
            else -> "Online" to true
        }
    }.getOrDefault("Offline" to false)
}
