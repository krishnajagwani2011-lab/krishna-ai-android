package com.krishna.ai.services

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.krishna.ai.data.SecureSettingsStore

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_MY_PACKAGE_REPLACED ||
            action == "android.intent.action.QUICKBOOT_POWERON"
        ) {
            val settings = SecureSettingsStore(context)
            if (settings.guardianEnabled && settings.autoStartOnBoot) {
                GuardianWatchdogWorker.schedule(context)
                runCatching { KrishnaGuardianService.start(context) }
            }
            runCatching { com.krishna.ai.automation.SchoolStealthManager.rescheduleOnBoot(context) }
            runCatching { com.krishna.ai.automation.ScheduledActionScheduler.rescheduleAllOnBoot(context) }
        }
    }
}
