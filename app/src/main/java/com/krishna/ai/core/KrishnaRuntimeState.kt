package com.krishna.ai.core

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

object KrishnaRuntimeState {
    private val _agentStatus = MutableStateFlow(AgentStatus.IDLE)
    val agentStatus: StateFlow<AgentStatus> = _agentStatus.asStateFlow()

    private val _activeMode = MutableStateFlow(AiMode.ASSISTANT)
    val activeMode: StateFlow<AiMode> = _activeMode.asStateFlow()

    private val _activeFamilyMood = MutableStateFlow(com.krishna.ai.mummy.FamilyMood.JARVIS)
    val activeFamilyMood: StateFlow<com.krishna.ai.mummy.FamilyMood> = _activeFamilyMood.asStateFlow()

    private val _activeTrait = MutableStateFlow(com.krishna.ai.mummy.UnifiedTrait.DOST)
    val activeTrait: StateFlow<com.krishna.ai.mummy.UnifiedTrait> = _activeTrait.asStateFlow()

    private val _overlayRunning = MutableStateFlow(false)
    val overlayRunning: StateFlow<Boolean> = _overlayRunning.asStateFlow()

    private val _stealthActive = MutableStateFlow(false)
    val stealthActive: StateFlow<Boolean> = _stealthActive.asStateFlow()

    private val _stealthLockedCount = MutableStateFlow(0)
    val stealthLockedCount: StateFlow<Int> = _stealthLockedCount.asStateFlow()

    private val _stealthUnlockAtMs = MutableStateFlow<Long?>(null)
    val stealthUnlockAtMs: StateFlow<Long?> = _stealthUnlockAtMs.asStateFlow()

    private val _scheduledActions = MutableStateFlow<List<com.krishna.ai.automation.ScheduledActionEntry>>(emptyList())
    val scheduledActions: StateFlow<List<com.krishna.ai.automation.ScheduledActionEntry>> = _scheduledActions.asStateFlow()

    private val _lastReply = MutableStateFlow("How can I help you?")
    val lastReply: StateFlow<String> = _lastReply.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private val _isMuted = MutableStateFlow(false)
    val isMuted: StateFlow<Boolean> = _isMuted.asStateFlow()

    private val _backendStatus = MutableStateFlow("Offline Ready")
    val backendStatus: StateFlow<String> = _backendStatus.asStateFlow()

    private val _pcConnectionStatus = MutableStateFlow("PC: Not Paired")
    val pcConnectionStatus: StateFlow<String> = _pcConnectionStatus.asStateFlow()

    private val _pcActiveTasksCount = MutableStateFlow(0)
    val pcActiveTasksCount: StateFlow<Int> = _pcActiveTasksCount.asStateFlow()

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

    private val _chatMessages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val chatMessages: StateFlow<List<ChatMessage>> = _chatMessages.asStateFlow()

    private val _memories = MutableStateFlow<List<MemoryEntry>>(emptyList())
    val memories: StateFlow<List<MemoryEntry>> = _memories.asStateFlow()

    private val _notes = MutableStateFlow<List<NoteEntry>>(emptyList())
    val notes: StateFlow<List<NoteEntry>> = _notes.asStateFlow()

    private val _reminders = MutableStateFlow<List<ReminderEntry>>(emptyList())
    val reminders: StateFlow<List<ReminderEntry>> = _reminders.asStateFlow()

    private val _voiceAliases = MutableStateFlow<List<VoiceAlias>>(emptyList())
    val voiceAliases: StateFlow<List<VoiceAlias>> = _voiceAliases.asStateFlow()

    private val _commandHistory = MutableStateFlow<List<CommandHistoryEntry>>(emptyList())
    val commandHistory: StateFlow<List<CommandHistoryEntry>> = _commandHistory.asStateFlow()

    private val _favoritePackages = MutableStateFlow<Set<String>>(emptySet())
    val favoritePackages: StateFlow<Set<String>> = _favoritePackages.asStateFlow()

    private val _pendingApproval = MutableStateFlow<PendingApproval?>(null)
    val pendingApproval: StateFlow<PendingApproval?> = _pendingApproval.asStateFlow()

    @Volatile
    private var approvalDeferred: CompletableDeferred<Boolean>? = null

    fun setStatus(status: AgentStatus) { _agentStatus.value = status }
    fun setActiveMode(mode: AiMode) { _activeMode.value = mode }
    fun setActiveFamilyMood(mood: com.krishna.ai.mummy.FamilyMood) { _activeFamilyMood.value = mood }
    fun setActiveTrait(trait: com.krishna.ai.mummy.UnifiedTrait) { _activeTrait.value = trait }
    fun setOverlayRunning(running: Boolean) { _overlayRunning.value = running }
    fun setStealthActive(active: Boolean, lockedCount: Int, unlockAtMs: Long?) {
        _stealthActive.value = active
        _stealthLockedCount.value = lockedCount
        _stealthUnlockAtMs.value = unlockAtMs
    }
    fun setScheduledActions(list: List<com.krishna.ai.automation.ScheduledActionEntry>) {
        _scheduledActions.value = list
    }
    fun setReply(reply: String) { _lastReply.value = reply }
    fun setError(error: String?) { _lastError.value = error }
    fun setMuted(muted: Boolean) { _isMuted.value = muted }
    fun setBackendStatus(status: String) { _backendStatus.value = status }
    fun setPcConnectionStatus(status: String) { _pcConnectionStatus.value = status }
    fun setPcActiveTasksCount(count: Int) { _pcActiveTasksCount.value = count }
    fun updateHealth(snapshot: DeviceHealthSnapshot) { _health.value = snapshot }
    fun setActivePackage(pkg: String) { _activePackage.value = pkg }
    fun setGuardianRunning(running: Boolean) { _guardianRunning.value = running }
    fun setWakeWordRunning(running: Boolean) { _wakeWordRunning.value = running }
    fun setForegroundVoiceActive(active: Boolean) { _foregroundVoiceActive.value = active }
    fun setAccessibilityConnected(connected: Boolean) { _accessibilityConnected.value = connected }
    fun setNotificationAccessConnected(connected: Boolean) { _notificationAccessConnected.value = connected }
    fun setAccentTheme(theme: AccentTheme) { _accentTheme.value = theme }

    fun setChatMessages(list: List<ChatMessage>) { _chatMessages.value = list }
    fun setMemories(list: List<MemoryEntry>) { _memories.value = list }
    fun setNotes(list: List<NoteEntry>) { _notes.value = list }
    fun setReminders(list: List<ReminderEntry>) { _reminders.value = list }
    fun setVoiceAliases(list: List<VoiceAlias>) { _voiceAliases.value = list }
    fun setCommandHistory(list: List<CommandHistoryEntry>) { _commandHistory.value = list }
    fun setFavoritePackages(set: Set<String>) { _favoritePackages.value = set }

    fun addLog(tag: String, message: String, level: LogLevel = LogLevel.INFO) {
        val entry = ActionLogEntry(tag = tag, message = message, level = level)
        _logs.update { current -> (listOf(entry) + current).take(100) }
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
