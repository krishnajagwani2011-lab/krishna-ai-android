package com.krishna.ai.core

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

object KrishnaRuntimeState {
    private val _agentStatus = MutableStateFlow(AgentStatus.IDLE)
    val agentStatus: StateFlow<AgentStatus> = _agentStatus.asStateFlow()

    private val _lastReply = MutableStateFlow(
        "Namaste Sir! Main KRISHNA AI hoon. Apps, Play Store, Chrome, websites ya phone health — kuch bhi boliye."
    )
    val lastReply: StateFlow<String> = _lastReply.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private val _health = MutableStateFlow(DeviceHealthSnapshot())
    val health: StateFlow<DeviceHealthSnapshot> = _health.asStateFlow()

    private val _activePackage = MutableStateFlow("")
    val activePackage: StateFlow<String> = _activePackage.asStateFlow()

    private val _guardianRunning = MutableStateFlow(false)
    val guardianRunning: StateFlow<Boolean> = _guardianRunning.asStateFlow()

    private val _wakeWordRunning = MutableStateFlow(false)
    val wakeWordRunning: StateFlow<Boolean> = _wakeWordRunning.asStateFlow()

    private val _foregroundVoiceActive = MutableStateFlow(false)
    val foregroundVoiceActive: StateFlow<Boolean> = _foregroundVoiceActive.asStateFlow()

    private val _accessibilityConnected = MutableStateFlow(false)
    val accessibilityConnected: StateFlow<Boolean> = _accessibilityConnected.asStateFlow()

    private val _notificationAccessConnected = MutableStateFlow(false)
    val notificationAccessConnected: StateFlow<Boolean> = _notificationAccessConnected.asStateFlow()

    private val _accentTheme = MutableStateFlow(AccentTheme.CYAN_STARK)
    val accentTheme: StateFlow<AccentTheme> = _accentTheme.asStateFlow()

    private val _logs = MutableStateFlow<List<ActionLogEntry>>(emptyList())
    val logs: StateFlow<List<ActionLogEntry>> = _logs.asStateFlow()

    private val _notifications = MutableStateFlow<List<NotificationEntry>>(emptyList())
    val notifications: StateFlow<List<NotificationEntry>> = _notifications.asStateFlow()

    private val _pendingApproval = MutableStateFlow<PendingApproval?>(null)
    val pendingApproval: StateFlow<PendingApproval?> = _pendingApproval.asStateFlow()

    @Volatile
    private var approvalDeferred: CompletableDeferred<Boolean>? = null

    fun setStatus(status: AgentStatus) { _agentStatus.value = status }
    fun setReply(reply: String) { _lastReply.value = reply }
    fun setError(error: String?) { _lastError.value = error }
    fun updateHealth(snapshot: DeviceHealthSnapshot) { _health.value = snapshot }
    fun setActivePackage(pkg: String) { _activePackage.value = pkg }
    fun setGuardianRunning(running: Boolean) { _guardianRunning.value = running }
    fun setWakeWordRunning(running: Boolean) { _wakeWordRunning.value = running }
    fun setForegroundVoiceActive(active: Boolean) { _foregroundVoiceActive.value = active }
    fun setAccessibilityConnected(connected: Boolean) { _accessibilityConnected.value = connected }
    fun setNotificationAccessConnected(connected: Boolean) { _notificationAccessConnected.value = connected }
    fun setAccentTheme(theme: AccentTheme) { _accentTheme.value = theme }

    fun addLog(tag: String, message: String, level: LogLevel = LogLevel.INFO) {
        val entry = ActionLogEntry(tag = tag, message = message, level = level)
        _logs.update { current -> (listOf(entry) + current).take(80) }
    }

    fun addNotification(entry: NotificationEntry) {
        _notifications.update { current -> (listOf(entry) + current).take(20) }
    }

    fun beginApproval(approval: PendingApproval): CompletableDeferred<Boolean> {
        approvalDeferred?.cancel()
        val deferred = CompletableDeferred<Boolean>()
        approvalDeferred = deferred
        _pendingApproval.value = approval
        return deferred
    }

    fun resolveApproval(approved: Boolean) {
        _pendingApproval.value = null
        approvalDeferred?.complete(approved)
        approvalDeferred = null
    }

    fun cancelPendingApproval() {
        _pendingApproval.value = null
        approvalDeferred?.complete(false)
        approvalDeferred = null
    }
}
