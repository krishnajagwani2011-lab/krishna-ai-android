package com.krishna.ai.services

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.krishna.ai.core.KrishnaRuntimeState
import com.krishna.ai.data.SecureSettingsStore
import java.util.concurrent.TimeUnit

/**
 * Periodic WorkManager watchdog (15-min Android minimum) ensuring the 24/7 Guardian service
 * recovers cleanly if killed by OEM battery management while enabled by the user.
 */
class GuardianWatchdogWorker(
    appContext: Context,
    params: WorkerParameters
) : Worker(appContext, params) {

    override fun doWork(): Result {
        val settings = SecureSettingsStore(applicationContext)
        if (settings.guardianEnabled && !KrishnaRuntimeState.guardianRunning.value) {
            runCatching { KrishnaGuardianService.start(applicationContext) }
        }
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "krishna_guardian_watchdog"

        fun schedule(context: Context) {
            runCatching {
                val req = PeriodicWorkRequestBuilder<GuardianWatchdogWorker>(15, TimeUnit.MINUTES)
                    .build()
                WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                    WORK_NAME,
                    ExistingPeriodicWorkPolicy.KEEP,
                    req
                )
            }
        }

        fun cancel(context: Context) {
            runCatching {
                WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
            }
        }
    }
}
