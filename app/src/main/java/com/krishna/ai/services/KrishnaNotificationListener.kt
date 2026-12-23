package com.krishna.ai.services

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.krishna.ai.core.KrishnaRuntimeState
import com.krishna.ai.core.LogLevel
import com.krishna.ai.core.NotificationEntry
import com.krishna.ai.core.SecurityPolicy

class KrishnaNotificationListener : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        KrishnaRuntimeState.setNotificationAccessConnected(true)
        KrishnaRuntimeState.addLog("NOTIFY", "Notification Listener connected (OTP redacted)", LogLevel.OK)
    }

    override fun onListenerDisconnected() {
        KrishnaRuntimeState.setNotificationAccessConnected(false)
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null || sbn.packageName == packageName) return
        if (SecurityPolicy.isPackageBlocked(sbn.packageName)) return
        val extras = sbn.notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        if (title.isEmpty() && text.isEmpty()) return

        val appLabel = runCatching {
            val info = packageManager.getApplicationInfo(sbn.packageName, 0)
            packageManager.getApplicationLabel(info).toString()
        }.getOrElse { sbn.packageName.substringAfterLast('.') }

        KrishnaRuntimeState.addNotification(
            NotificationEntry(
                packageName = sbn.packageName,
                appLabel = appLabel,
                title = SecurityPolicy.redactOtpAndSecrets(title),
                text = SecurityPolicy.redactOtpAndSecrets(text),
                timestampMs = sbn.postTime
            )
        )
    }
}
