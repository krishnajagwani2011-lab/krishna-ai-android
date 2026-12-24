package com.krishna.ai.monitor

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.net.Uri
import android.provider.Settings
import com.krishna.ai.core.CleanupResult
import com.krishna.ai.core.SecurityPolicy
import com.krishna.ai.services.KrishnaAccessibilityService

/**
 * Smart non-root background app & RAM cache cleaner.
 * Safely skips system apps, phone/dialer, alarms, launcher, banking/UPI, and KRISHNA AI itself.
 */
class BackgroundAppCleaner(private val context: Context) {

    fun cleanIdleBackgroundApps(activePackageToExclude: String = ""): CleanupResult {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            ?: return CleanupResult(0, 0L, 0L)

        val memBefore = readAvailableRamMb(am)
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val homePkg = resolveDefaultHomePackage()

        val candidates = runCatching {
            pm.queryIntentActivities(mainIntent, 0)
                .mapNotNull { info -> info.activityInfo?.packageName }
                .distinct()
        }.getOrDefault(emptyList())

        var clearedCount = 0
        for (pkg in candidates) {
            if (pkg == homePkg || pkg == activePackageToExclude) continue
            if (SecurityPolicy.isProtectedFromKill(pkg, context.packageName)) continue
            val isSystem = runCatching {
                val ai = pm.getApplicationInfo(pkg, 0)
                (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0 &&
                    (ai.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
            }.getOrDefault(true)
            if (isSystem) continue

            runCatching {
                am.killBackgroundProcesses(pkg)
                clearedCount++
            }
        }

        val memAfter = readAvailableRamMb(am)
        val freed = (memAfter - memBefore).coerceAtLeast(0L)
        return CleanupResult(
            clearedAppsCount = clearedCount,
            freedMb = freed,
            freeRamAfterMb = memAfter
        )
    }

    /**
     * Exits the currently active app (if Accessibility is enabled) and cleans idle background caches.
     * Note: Non-root Android prohibits silent force-stop of foreground apps; use App Info for manual Force Stop.
     */
    fun closeActiveAndClean(access: KrishnaAccessibilityService?): CleanupResult {
        val closedActive = access?.pressHome() == true
        val res = cleanIdleBackgroundApps()
        return res.copy(closedActiveApp = closedActive)
    }

    fun openAppInfoForManualForceStop(packageName: String): Boolean = runCatching {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:$packageName")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        true
    }.getOrDefault(false)

    private fun readAvailableRamMb(am: ActivityManager): Long = runCatching {
        val info = ActivityManager.MemoryInfo()
        am.getMemoryInfo(info)
        info.availMem / (1024L * 1024L)
    }.getOrDefault(0L)

    private fun resolveDefaultHomePackage(): String {
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        return runCatching {
            context.packageManager.resolveActivity(homeIntent, 0)?.activityInfo?.packageName.orEmpty()
        }.getOrDefault("")
    }
}
