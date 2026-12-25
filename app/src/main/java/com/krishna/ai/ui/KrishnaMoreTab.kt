package com.krishna.ai.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.krishna.ai.BuildConfig
import com.krishna.ai.KrishnaApp
import com.krishna.ai.core.AccentTheme
import com.krishna.ai.core.AiMode
import com.krishna.ai.core.AiProviderType
import com.krishna.ai.core.KrishnaRuntimeState
import com.krishna.ai.core.LogLevel
import com.krishna.ai.core.SafetyMode
import com.krishna.ai.data.SecureSettingsStore
import com.krishna.ai.desktop.PcFileEntry
import com.krishna.ai.desktop.PcStatus
import com.krishna.ai.desktop.PcTaskInfo
import com.krishna.ai.mummy.FamilyMood
import com.krishna.ai.mummy.MummyStrictnessLevel
import com.krishna.ai.services.GuardianWatchdogWorker
import com.krishna.ai.services.KrishnaGuardianService
import com.krishna.ai.services.MummyReminderWorker
import com.krishna.ai.smarthome.SmartDeviceState
import com.krishna.ai.ui.theme.KrishnaAmber
import com.krishna.ai.ui.theme.KrishnaBorder
import com.krishna.ai.ui.theme.KrishnaCard
import com.krishna.ai.ui.theme.KrishnaCoral
import com.krishna.ai.ui.theme.KrishnaEmerald
import com.krishna.ai.ui.theme.KrishnaMuted
import com.krishna.ai.ui.theme.KrishnaSurface
import com.krishna.ai.ui.theme.KrishnaText
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MoreTab(
    app: KrishnaApp,
    initialSection: Int = 0,
    onRequestRuntimePermissions: () -> Unit,
    onToggleWakeWord: (Boolean) -> Unit,
    onToggleMummyMode: (Boolean) -> Unit,
    onToggleOverlay: (Boolean) -> Unit,
    onOpenAiStudio: () -> Unit,
    onPickContactToDial: () -> Unit,
    onExportDataJson: () -> Unit,
    onSignOut: () -> Unit,
    onSyncCloud: () -> Unit,
    onOpenCodingChat: () -> Unit
) {
    var section by remember(initialSection) { mutableIntStateOf(initialSection.coerceIn(0, 6)) }
    val sections = listOf("Memory", "Phone Health", "Setup", "Smart Home", "Desktop", "Settings", "About")

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text("Control Center", color = KrishnaText, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            sections.forEachIndexed { idx, label ->
                FilterChip(
                    selected = section == idx,
                    onClick = { section = idx },
                    label = { Text(label, fontSize = 11.sp, maxLines = 1) }
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        when (section) {
            0 -> MemoryTab(app = app, onExportDataJson = onExportDataJson)
            1 -> PhoneHealthSection(app = app)
            2 -> SetupSection(app, onRequestRuntimePermissions, onToggleWakeWord, onToggleOverlay, onPickContactToDial)
            3 -> SmartHomeSection(app)
            4 -> DesktopAndCodingSection(app, onOpenCodingChat)
            5 -> SettingsSection(app, onToggleWakeWord, onToggleMummyMode, onOpenAiStudio, onSignOut, onSyncCloud)
            6 -> AboutAndLogsSection(app)
        }
    }
}

@Composable
private fun PhoneHealthSection(app: KrishnaApp) {
    var report by remember { mutableStateOf(app.deviceIntel.generateReport()) }
    var savedMsg by remember { mutableStateOf<String?>(null) }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
        item {
            SectionCard("Phone Health Report (Score: ${report.overallScore}/100)") {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            report = app.deviceIntel.generateReport()
                            savedMsg = "Fresh device scan complete (local only)."
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("Scan Now", fontSize = 12.sp) }
                    OutlinedButton(
                        onClick = {
                            val pid = FamilyMood.JARVIS.name
                            app.localDb.addNote("Phone Health (${report.overallScore}/100)", report.toReadableSummary(), profileId = pid)
                            KrishnaRuntimeState.setNotes(app.localDb.getNotes(profileId = pid))
                            savedMsg = "Saved locally to ${app.settings.assistantName} Notes."
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("Save Report", fontSize = 12.sp) }
                }
                if (!report.usage.permissionGranted) {
                    OutlinedButton(
                        onClick = { app.deviceIntel.usageAnalyzer.openUsageAccessSettings() },
                        border = BorderStroke(1.dp, KrishnaAmber),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Enable Usage Access (Top Apps)", color = KrishnaAmber, fontSize = 11.sp)
                    }
                }
                savedMsg?.let { Text(it, color = KrishnaEmerald, fontSize = 11.sp) }
                Text(report.toReadableSummary(), color = KrishnaText, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
            }
        }
        item {
            SectionCard("Honest Background & Privacy Rules") {
                Text(
                    "• Screen off / locked: Foreground Guardian & scheduled reminders can run (OEM battery settings matter).\n" +
                        "• App closed: WorkManager resumes permitted tasks.\n" +
                        "• Phone completely powered OFF: No Android app can run; permitted features resume after boot.\n" +
                        "• Reports stay local on device unless you explicitly share or paste them into AI Chat.",
                    color = KrishnaMuted,
                    fontSize = 11.sp
                )
            }
        }
    }
}

@Composable
private fun SetupSection(
    app: KrishnaApp,
    onRequestRuntimePermissions: () -> Unit,
    onToggleWakeWord: (Boolean) -> Unit,
    onToggleOverlay: (Boolean) -> Unit,
    onPickContactToDial: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val accessConnected by KrishnaRuntimeState.accessibilityConnected.collectAsState()
    val notifListenerConnected by KrishnaRuntimeState.notificationAccessConnected.collectAsState()
    val guardianRunning by KrishnaRuntimeState.guardianRunning.collectAsState()
    val wakeRunning by KrishnaRuntimeState.wakeWordRunning.collectAsState()
    val overlayRunning by KrishnaRuntimeState.overlayRunning.collectAsState()
    var resumeTick by remember { mutableIntStateOf(0) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) resumeTick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val micOk = remember(resumeTick) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    }
    val camOk = remember(resumeTick) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    }
    val notifOk = remember(resumeTick) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else true
    }
    val overlayOk = remember(resumeTick) {
        com.krishna.ai.device.HyperOsHelper.canDrawOverlays(context)
    }
    val usageOk = remember(resumeTick) {
        app.deviceIntel.usageAnalyzer.hasUsageAccess()
    }
    val batteryUnrestricted = remember(resumeTick) {
        (context.getSystemService(Context.POWER_SERVICE) as? PowerManager)?.isIgnoringBatteryOptimizations(context.packageName) == true
    }
    val notifAccessReal = remember(resumeTick, notifListenerConnected) {
        NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
    }
    val isXiaomi = remember { com.krishna.ai.device.HyperOsHelper.isXiaomiFamily() }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
        item {
            SectionCard("Redmi 14C / HyperOS Setup Wizard") {
                Text(
                    if (isXiaomi) "Xiaomi / Redmi / HyperOS detected — neeche ke steps complete karein taaki background kill na ho."
                    else "Optional permissions step-by-step enable karein — koi permission na ho to bhi app crash nahi hoga.",
                    color = KrishnaMuted,
                    fontSize = 11.sp
                )
                PermissionRow("1. Mic / Camera / Notifications", micOk && camOk && notifOk) { onRequestRuntimePermissions() }
                PermissionRow("2. Display Over Other Apps (Floating Orb)", overlayOk) {
                    com.krishna.ai.device.HyperOsHelper.openOverlayPermission(context)
                }
                PermissionRow("3. Accessibility (Screen Summary / Close Active)", accessConnected) {
                    com.krishna.ai.device.HyperOsHelper.openAccessibilitySettings(context)
                }
                PermissionRow("4. Notification Listener (OTP-Redacted Alerts)", notifAccessReal) {
                    com.krishna.ai.device.HyperOsHelper.openNotificationListenerSettings(context)
                }
                PermissionRow("5. Usage Access (Screen Time & Top Apps)", usageOk) {
                    com.krishna.ai.device.HyperOsHelper.openUsageAccess(context)
                }
                PermissionRow("6. Battery Bypass ('No Restrictions')", batteryUnrestricted) {
                    com.krishna.ai.device.HyperOsHelper.openBatteryNoRestrictions(context)
                }
                Button(
                    onClick = { com.krishna.ai.device.HyperOsHelper.openAutostartSettings(context) },
                    colors = ButtonDefaults.buttonColors(containerColor = KrishnaAmber, contentColor = Color(0xFF03141C)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("7. Open Xiaomi / HyperOS Autostart Settings", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
                OutlinedButton(
                    onClick = { com.krishna.ai.device.HyperOsHelper.openAppInfo(context) },
                    border = BorderStroke(1.dp, KrishnaBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("App Info (⋮ → Allow Restricted Settings)", color = KrishnaText, fontSize = 11.sp)
                }
                OutlinedButton(onClick = onPickContactToDial, border = BorderStroke(1.dp, KrishnaBorder), modifier = Modifier.fillMaxWidth()) {
                    Text("Pick Contact → Open Dial Screen (Safe)", color = KrishnaText, fontSize = 12.sp)
                }
            }
        }
        item {
            SectionCard("Floating Orb & 24/7 Guardian") {
                ToggleRow(
                    title = "Floating Overlay Orb (Speak / Explain Screen / Live)",
                    subtitle = if (overlayRunning) "Active over other apps" else if (overlayOk) "Tap to show floating bubble" else "Grant step 2 ('Display over other apps') first",
                    checked = overlayRunning,
                    onCheckedChange = onToggleOverlay
                )
                ToggleRow(
                    title = "24/7 Guardian + 15-min Watchdog",
                    subtitle = if (guardianRunning) "LIVE — monitoring battery, heat, RAM & storage (bounded WakeLock)" else "Paused",
                    checked = guardianRunning,
                    onCheckedChange = { on ->
                        app.settings.guardianEnabled = on
                        if (on) {
                            GuardianWatchdogWorker.schedule(context)
                            KrishnaGuardianService.start(context)
                        } else {
                            GuardianWatchdogWorker.cancel(context)
                            KrishnaGuardianService.stop(context)
                        }
                    }
                )
                ToggleRow(
                    title = "Hands-Free \"Hey ${app.settings.customWakeWord}\" Mode",
                    subtitle = "Persistent mic notification shown (higher battery). Or say \"Hey Google, open ${app.settings.assistantName}\".",
                    checked = wakeRunning,
                    onCheckedChange = onToggleWakeWord
                )
                Text(
                    "HyperOS tip: Recents screen mein app ko long-press karke 🔒 Lock icon dabao. Phone completely switched OFF hone par koi Android app background mein nahi chalta.",
                    color = KrishnaAmber,
                    fontSize = 11.sp
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FamilyMoodSettingsCard(
    app: KrishnaApp,
    onToggleMummyMode: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val activeTrait by KrishnaRuntimeState.activeTrait.collectAsState()
    var enabled by remember { mutableStateOf(app.settings.mummyModeEnabled) }
    var intervalMins by remember { androidx.compose.runtime.mutableLongStateOf(app.settings.mummyReminderMinutes) }
    var sleepOn by remember { mutableStateOf(app.settings.mummySleepReminders) }
    var sleepHour by remember { mutableIntStateOf(app.settings.mummySleepHour) }
    var quietEnd by remember { mutableIntStateOf(app.settings.mummyQuietEndHour) }
    var waterOn by remember { mutableStateOf(app.settings.mummyWaterReminders) }
    var studyOn by remember { mutableStateOf(app.settings.mummyStudyPriority) }
    var snoozedCount by remember { mutableIntStateOf(app.settings.ignoredCheckIns) }

    SectionCard("Unified Brain Check-Ins (Auto-Blended)") {
        Text(
            "One single brain (${app.settings.assistantName}) — no manual mode buttons. Automatically blends Dost (default), Mummy Care (food/water/sleep/study), Papa Guide (goals/time/savings), and Sister Vibe (banter/tips). Currently leaning: ${activeTrait.label}.",
            color = KrishnaMuted,
            fontSize = 11.sp
        )
        Button(
            onClick = {
                app.orchestrator.triggerUnifiedCheckIn()
                snoozedCount = 0
            },
            colors = ButtonDefaults.buttonColors(containerColor = Color(activeTrait.accentHex), contentColor = Color(0xFF03141C)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Check-In Abhi Lo 💬", fontWeight = FontWeight.Bold)
        }
        if (snoozedCount > 0) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Snoozed check-ins: $snoozedCount (Mummy Care firmer)", color = KrishnaAmber, fontSize = 11.sp)
                TextButton(onClick = { snoozedCount = 0; app.settings.ignoredCheckIns = 0 }) {
                    Text("Reset", fontSize = 11.sp)
                }
            }
        }
        ToggleRow(
            title = "Proactive WorkManager Check-Ins",
            subtitle = if (enabled) "Every ${intervalMins}m with Done / Snooze buttons (quiet hours respected)" else "Paused anytime",
            checked = enabled,
            onCheckedChange = { enabled = it; onToggleMummyMode(it) }
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(60L, 90L, 120L, 180L).forEach { mins ->
                FilterChip(
                    selected = intervalMins == mins,
                    onClick = {
                        intervalMins = mins
                        app.settings.mummyReminderMinutes = mins
                        if (enabled) MummyReminderWorker.schedule(context, mins)
                    },
                    label = { Text("${mins}m", fontSize = 11.sp) }
                )
            }
        }
        ToggleRow("Study Priority", "Tracks planned reminders & encourages breaks", studyOn) {
            studyOn = it; app.settings.mummyStudyPriority = it
        }
        ToggleRow("Water Reminders", "Hydration breaks", waterOn) {
            waterOn = it; app.settings.mummyWaterReminders = it
        }
        ToggleRow("Sleep Reminders", "Bedtime check-in around ${sleepHour}:00 (Wake ${quietEnd}:00)", sleepOn) {
            sleepOn = it; app.settings.mummySleepReminders = it
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(21, 22, 23).forEach { h ->
                FilterChip(
                    selected = sleepHour == h,
                    onClick = {
                        sleepHour = h
                        app.settings.mummySleepHour = h
                        app.settings.mummyQuietStartHour = h
                    },
                    label = { Text("Sleep $h:00", fontSize = 10.sp) }
                )
            }
            listOf(6, 7, 8).forEach { h ->
                FilterChip(
                    selected = quietEnd == h,
                    onClick = { quietEnd = h; app.settings.mummyQuietEndHour = h },
                    label = { Text("Wake $h:00", fontSize = 10.sp) }
                )
            }
        }
        Text(
            "Respectful & honest: never insults/shames and does NOT secretly spy on other apps.",
            color = KrishnaMuted,
            fontSize = 10.sp
        )
    }
}

@Composable
private fun StealthAndScheduledCard(app: KrishnaApp) {
    val context = LocalContext.current
    val stealthActive by KrishnaRuntimeState.stealthActive.collectAsState()
    val stealthCount by KrishnaRuntimeState.stealthLockedCount.collectAsState()
    val stealthUnlockAt by KrishnaRuntimeState.stealthUnlockAtMs.collectAsState()
    val scheduled by KrishnaRuntimeState.scheduledActions.collectAsState()
    var allowAutoSms by remember { mutableStateOf(app.settings.allowAutoScheduledSms) }
    var allowAutoCall by remember { mutableStateOf(app.settings.allowAutoScheduledCall) }

    SectionCard("School Stealth Lock & Scheduled Actions") {
        Text(
            if (stealthActive) {
                val until = stealthUnlockAt?.let { com.krishna.ai.automation.DynamicTimeParser.formatTime(it) } ?: "Manual ('unhide apps')"
                "School Stealth ACTIVE — $stealthCount app(s) locked until $until."
            } else {
                "Say e.g. \"Instagram aur Free Fire hide kar do 2 baje tak\" (dynamic apps & time — zero hardcoding)."
            },
            color = if (stealthActive) KrishnaCoral else KrishnaMuted,
            fontSize = 11.sp
        )
        if (stealthActive) {
            Button(
                onClick = { com.krishna.ai.automation.SchoolStealthManager.deactivate(context, notify = false) },
                colors = ButtonDefaults.buttonColors(containerColor = KrishnaEmerald, contentColor = Color(0xFF03141C)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Unlock All Apps Now", fontWeight = FontWeight.Bold)
            }
        }
        ToggleRow(
            title = "Pre-Confirmed Auto-SMS (Optional, Off by Default)",
            subtitle = "If SEND_SMS granted, sends exact scheduled SMS at alarm time; otherwise posts 1-tap Send notification.",
            checked = allowAutoSms,
            onCheckedChange = { allowAutoSms = it; app.settings.allowAutoScheduledSms = it }
        )
        ToggleRow(
            title = "Pre-Confirmed Auto-Call (Optional, Off by Default)",
            subtitle = "If CALL_PHONE granted, places exact scheduled call; WhatsApp ALWAYS opens pre-filled chat for manual Send tap.",
            checked = allowAutoCall,
            onCheckedChange = { allowAutoCall = it; app.settings.allowAutoScheduledCall = it }
        )
        if (scheduled.isEmpty()) {
            Text("No scheduled SMS/Call/WhatsApp actions yet.", color = KrishnaMuted, fontSize = 11.sp)
        } else {
            scheduled.take(6).forEach { entry ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "${entry.actionType.label} → ${entry.recipientName} (${entry.status})",
                            color = KrishnaText,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            "${com.krishna.ai.automation.DynamicTimeParser.formatTime(entry.triggerAtMs)}${if (entry.messageBody.isNotBlank()) " • ${entry.messageBody}" else ""}",
                            color = KrishnaMuted,
                            fontSize = 10.sp
                        )
                    }
                    TextButton(onClick = {
                        com.krishna.ai.automation.ScheduledActionScheduler.cancel(context, entry.id)
                        app.localDb.deleteScheduledAction(entry.id)
                        KrishnaRuntimeState.setScheduledActions(app.localDb.getScheduledActions())
                    }) {
                        Text("Delete", color = KrishnaCoral, fontSize = 10.sp)
                    }
                }
            }
        }
        Text(
            "Note: Locked apps cannot include Settings, Phone/Emergency Dialer, Launcher, or UPI/banking apps. Scheduled WhatsApp opens official api.whatsapp.com/send with your draft — it never blindly auto-taps Send behind a locked screen.",
            color = KrishnaMuted,
            fontSize = 10.sp
        )
    }
}

@Composable
private fun SmartHomeSection(app: KrishnaApp) {
    var haUrl by remember { mutableStateOf(app.settings.homeAssistantUrl) }
    var haToken by remember { mutableStateOf(app.settings.homeAssistantToken) }
    var devices by remember { mutableStateOf<List<SmartDeviceState>>(emptyList()) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
        item {
            SectionCard("Home Assistant (Optional)") {
                Text("Connect only devices you own & authorize. Token is saved in EncryptedSharedPreferences.", color = KrishnaMuted, fontSize = 11.sp)
                OutlinedTextField(
                    value = haUrl,
                    onValueChange = { haUrl = it },
                    label = { Text("Home Assistant URL (https://...)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = haToken,
                    onValueChange = { haToken = it },
                    label = { Text("Long-Lived Access Token") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        app.settings.homeAssistantUrl = haUrl
                        app.settings.homeAssistantToken = haToken
                        loading = true
                        statusMsg = null
                        scope.launch {
                            val res = app.homeAssistant.fetchDevices(haUrl, haToken)
                            loading = false
                            res.onSuccess {
                                devices = it
                                statusMsg = "Found ${it.size} device(s)."
                            }.onFailure {
                                statusMsg = "Error: ${it.message}"
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Save & Refresh Devices")
                }
                if (loading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                statusMsg?.let { Text(it, color = if (it.startsWith("Error")) KrishnaCoral else KrishnaEmerald, fontSize = 12.sp) }
            }
        }
        items(devices, key = { it.entityId }) { dev ->
            Card(colors = CardDefaults.cardColors(containerColor = KrishnaCard), border = BorderStroke(1.dp, KrishnaBorder)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(dev.friendlyName, color = KrishnaText, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        Text("${dev.entityId} • ${dev.state}", color = KrishnaMuted, fontSize = 11.sp)
                    }
                    if (dev.domain == "light" || dev.domain == "switch") {
                        Switch(
                            checked = dev.state.equals("on", ignoreCase = true),
                            onCheckedChange = { turnOn ->
                                val svc = if (turnOn) "turn_on" else "turn_off"
                                scope.launch {
                                    val r = app.homeAssistant.callService(haUrl, haToken, dev.domain, svc, dev.entityId)
                                    statusMsg = r.getOrElse { "Failed: ${it.message}" }
                                    if (r.isSuccess) {
                                        devices = devices.map {
                                            if (it.entityId == dev.entityId) it.copy(state = if (turnOn) "on" else "off") else it
                                        }
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DesktopAndCodingSection(app: KrishnaApp, onOpenCodingChat: () -> Unit) {
    var pairingJson by remember { mutableStateOf("") }
    var url by remember { mutableStateOf(app.settings.desktopAgentUrl) }
    var token by remember { mutableStateOf(app.settings.desktopAgentToken) }
    var pcStatusObj by remember { mutableStateOf<PcStatus?>(null) }
    var tasks by remember { mutableStateOf<List<PcTaskInfo>>(emptyList()) }
    var files by remember { mutableStateOf<List<PcFileEntry>>(emptyList()) }
    var filePreview by remember { mutableStateOf<Pair<String, String>?>(null) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val pcConnState by KrishnaRuntimeState.pcConnectionStatus.collectAsState()
    val scope = rememberCoroutineScope()

    fun refreshAll() {
        app.settings.desktopAgentUrl = url
        app.settings.desktopAgentToken = token
        busy = true
        scope.launch {
            val stRes = app.desktopClient.fetchStatus(url, token)
            stRes.onSuccess { st ->
                pcStatusObj = st
                KrishnaRuntimeState.setPcConnectionStatus("PC: Connected")
                KrishnaRuntimeState.setPcActiveTasksCount(st.activeTasks)
                statusMsg = "Connected to ${st.deviceName} (${st.os}, v${st.version})"
                app.desktopClient.listTasks(url, token).onSuccess { tasks = it }
            }.onFailure { err ->
                pcStatusObj = null
                KrishnaRuntimeState.setPcConnectionStatus("PC: Offline")
                statusMsg = "Error: ${err.message}"
            }
            busy = false
        }
    }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
        item {
            SectionCard("Connected Windows PC ($pcConnState)") {
                Text(
                    "Start desktop-agent/agent.py (or KRISHNA-Desktop-Agent.exe) with --auto-token. USB: adb reverse tcp:8787 tcp:8787 (or HTTPS tunnel). Paste Pairing JSON below:",
                    color = KrishnaMuted,
                    fontSize = 11.sp
                )
                OutlinedTextField(
                    value = pairingJson,
                    onValueChange = { pairingJson = it },
                    label = { Text("Paste Pairing JSON (from PC terminal)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = {
                        val parsed = app.desktopClient.parsePairingJson(pairingJson)
                        if (parsed == null) {
                            statusMsg = "Error: Invalid Pairing JSON (needs https:// or 127.0.0.1 URL + >=12 char token)."
                        } else {
                            url = parsed.url
                            token = parsed.token
                            pairingJson = ""
                            refreshAll()
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Parse & Save Pairing JSON", fontSize = 12.sp) }

                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("Desktop Agent URL (http://127.0.0.1:8787 or https://)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = token,
                    onValueChange = { token = it },
                    label = { Text("Pairing Token (Encrypted)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { refreshAll() }, modifier = Modifier.weight(1f)) {
                        Text("Connect & Refresh", fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                app.desktopClient.disconnect(url, token)
                                pcStatusObj = null
                                tasks = emptyList()
                                files = emptyList()
                                KrishnaRuntimeState.setPcConnectionStatus("PC: Disconnected")
                                KrishnaRuntimeState.setPcActiveTasksCount(0)
                                statusMsg = "Disconnected from PC."
                            }
                        },
                        border = BorderStroke(1.dp, KrishnaCoral)
                    ) { Text("Disconnect", color = KrishnaCoral, fontSize = 12.sp) }
                }
                if (busy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                statusMsg?.let {
                    Text(it, color = if (it.startsWith("Error")) KrishnaCoral else KrishnaEmerald, fontSize = 12.sp)
                }
                pcStatusObj?.let { st ->
                    Text("Approved Root: ${st.approvedRootName} • Active Tasks: ${st.activeTasks}", color = KrishnaMuted, fontSize = 11.sp)
                }
            }
        }

        item {
            SectionCard("Quick Launch PC Apps (Allowlisted)") {
                val quickApps = listOf(
                    "Android Studio" to "android_studio",
                    "VS Code" to "vscode",
                    "Chrome" to "chrome",
                    "Explorer" to "explorer",
                    "Terminal" to "terminal",
                    "Notepad" to "notepad",
                    "Calculator" to "calculator"
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    quickApps.forEach { (label, key) ->
                        FilterChip(
                            selected = false,
                            onClick = {
                                scope.launch {
                                    val r = app.desktopClient.openApp(url, token, key)
                                    statusMsg = r.fold(
                                        onSuccess = { "Opened $label on PC." },
                                        onFailure = { "Error: ${it.message}" }
                                    )
                                }
                            },
                            label = { Text(label, fontSize = 11.sp) }
                        )
                    }
                }
            }
        }

        item {
            SectionCard("Run PC Project Check & Live Tasks") {
                val checks = listOf(
                    "git_status", "git_diff_stat", "python_version", "node_version",
                    "gradle_test_debug", "gradle_assemble_debug", "npm_test", "python_unittest"
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    checks.forEach { chk ->
                        FilterChip(
                            selected = false,
                            onClick = {
                                scope.launch {
                                    val r = app.desktopClient.startTask(url, token, chk)
                                    r.onSuccess { task ->
                                        statusMsg = "Started task ${task.check} (${task.id})."
                                        app.desktopClient.listTasks(url, token).onSuccess { tasks = it }
                                    }.onFailure { err ->
                                        statusMsg = "Error: ${err.message}"
                                    }
                                }
                            },
                            label = { Text(chk, fontSize = 10.sp) }
                        )
                    }
                }
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            app.desktopClient.listTasks(url, token).onSuccess {
                                tasks = it
                                KrishnaRuntimeState.setPcActiveTasksCount(it.count { t -> t.status == "running" || t.status == "queued" })
                            }.onFailure { statusMsg = "Error: ${it.message}" }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Refresh Live Tasks (${tasks.size})", fontSize = 12.sp)
                }
                tasks.take(6).forEach { t ->
                    Card(colors = CardDefaults.cardColors(containerColor = KrishnaSurface), border = BorderStroke(1.dp, KrishnaBorder)) {
                        Column(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("${t.check} • ${t.status.uppercase()}", color = KrishnaText, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                                if (t.status == "running" || t.status == "queued") {
                                    OutlinedButton(onClick = {
                                        scope.launch {
                                            app.desktopClient.cancelTask(url, token, t.id)
                                            app.desktopClient.listTasks(url, token).onSuccess { tasks = it }
                                        }
                                    }) { Text("Cancel", color = KrishnaCoral, fontSize = 10.sp) }
                                }
                            }
                            LinearProgressIndicator(progress = { (t.progress.coerceIn(0, 100)) / 100f }, modifier = Modifier.fillMaxWidth())
                            if (t.output.isNotBlank()) {
                                Text(t.output.takeLast(320), color = KrishnaMuted, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                            }
                        }
                    }
                }
            }
        }

        item {
            SectionCard("Approved PC Project Files (Read-Only Preview)") {
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            app.desktopClient.listFiles(url, token, "").onSuccess {
                                files = it
                                filePreview = null
                                statusMsg = "Listed ${it.size} item(s) in approved PC root."
                            }.onFailure { statusMsg = "Error: ${it.message}" }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("List Approved Root Files", fontSize = 12.sp) }
                if (files.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        files.filter { !it.isDir }.take(14).forEach { f ->
                            FilterChip(
                                selected = filePreview?.first == f.relPath,
                                onClick = {
                                    scope.launch {
                                        app.desktopClient.readFile(url, token, f.relPath).onSuccess { txt ->
                                            filePreview = f.relPath to txt.take(1500)
                                        }.onFailure { statusMsg = "Error: ${it.message}" }
                                    }
                                },
                                label = { Text(f.name, fontSize = 10.sp) }
                            )
                        }
                    }
                }
                filePreview?.let { (path, content) ->
                    Text(path, color = KrishnaEmerald, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Text(content, color = KrishnaText, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                }
            }
        }

        item {
            SectionCard("AI Coding Assistant") {
                Text("Switch Chat into Coding Mode for debugging, stack traces, code generation, and project planning.", color = KrishnaMuted, fontSize = 12.sp)
                Button(onClick = onOpenCodingChat, modifier = Modifier.fillMaxWidth()) {
                    Text("Open Coding Mode in Chat")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SettingsSection(
    app: KrishnaApp,
    onToggleWakeWord: (Boolean) -> Unit,
    onToggleMummyMode: (Boolean) -> Unit,
    onOpenAiStudio: () -> Unit,
    onSignOut: () -> Unit,
    onSyncCloud: () -> Unit
) {
    val session by app.authSync.session.collectAsState()
    val syncStatus by app.authSync.syncStatus.collectAsState()
    var provider by remember { mutableStateOf(app.settings.aiProviderType) }
    var apiKey by remember { mutableStateOf(app.settings.geminiApiKey) }
    var showKey by remember { mutableStateOf(false) }
    var model by remember { mutableStateOf(app.settings.geminiModel) }
    var backendUrl by remember { mutableStateOf(app.settings.backendUrl) }
    var backendToken by remember { mutableStateOf(app.settings.backendToken) }
    var personality by remember { mutableStateOf(app.settings.personalityHint) }
    var assistantName by remember { mutableStateOf(app.settings.assistantName) }
    var wakeWord by remember { mutableStateOf(app.settings.customWakeWord) }
    var safetyMode by remember { mutableStateOf(app.settings.safetyMode) }
    var accentTheme by remember { mutableStateOf(app.settings.accentTheme) }
    var speechRate by remember { mutableFloatStateOf(app.settings.speechRate) }
    var autoBoot by remember { mutableStateOf(app.settings.autoStartOnBoot) }
    var voiceReplies by remember { mutableStateOf(app.settings.voiceRepliesEnabled) }
    var proactiveAlerts by remember { mutableStateOf(app.settings.proactiveAlertsEnabled) }
    var autoClean by remember { mutableStateOf(app.settings.autoCleanBackgroundEnabled) }
    var testing by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    val scope = rememberCoroutineScope()

    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
        item {
            SectionCard("Google Account & Firestore Cloud Sync") {
                Text(
                    session?.let { "${it.displayName} (${it.email})" } ?: "Signed out",
                    color = KrishnaText,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp
                )
                Text(
                    "Database: krishna-ai-db • $syncStatus",
                    color = KrishnaMuted,
                    fontSize = 11.sp
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = onSyncCloud,
                        modifier = Modifier.weight(1f)
                    ) { Text("Sync Now", fontSize = 12.sp) }
                    OutlinedButton(
                        onClick = onSignOut,
                        border = BorderStroke(1.dp, KrishnaCoral),
                        modifier = Modifier.weight(1f)
                    ) { Text("Sign Out", color = KrishnaCoral, fontSize = 12.sp) }
                }
            }
        }
        item {
            SectionCard("Modular AI Provider (Zero Keys in APK)") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AiProviderType.entries.forEach { p ->
                        FilterChip(
                            selected = provider == p,
                            onClick = {
                                provider = p
                                app.settings.aiProviderType = p
                                KrishnaRuntimeState.setBackendStatus(
                                    if (p == AiProviderType.BACKEND_GATEWAY) "Backend Mode" else "Gemini BYOK"
                                )
                            },
                            label = { Text(p.label, fontSize = 11.sp) }
                        )
                    }
                }
                Text(provider.desc, color = KrishnaMuted, fontSize = 11.sp)
                if (provider == AiProviderType.GEMINI_BYOK) {
                    OutlinedTextField(
                        value = apiKey,
                        onValueChange = { apiKey = it },
                        label = { Text("Gemini API Key (Encrypted locally)") },
                        visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = if (showKey) "Hide key" else "Show key",
                            color = MaterialTheme.colorScheme.primary,
                            fontSize = 11.sp,
                            modifier = Modifier.clickable { showKey = !showKey }
                        )
                        OutlinedButton(onClick = onOpenAiStudio, border = BorderStroke(1.dp, KrishnaBorder)) {
                            Text("Get Key (aistudio.google.com)", fontSize = 10.sp)
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = backendUrl,
                        onValueChange = { backendUrl = it },
                        label = { Text("Backend / max-jarvis-api URL (https://...)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = backendToken,
                        onValueChange = { backendToken = it },
                        label = { Text("Backend Bearer Token (optional)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(
                        onClick = {
                            app.settings.backendUrl = backendUrl
                            app.settings.backendToken = backendToken
                            testing = true
                            testResult = null
                            scope.launch {
                                val health = KrishnaRuntimeState.health.value
                                val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
                                val memList = app.localDb.getMemories(profileId = FamilyMood.JARVIS.name)
                                    .take(10)
                                    .map { "${it.key}: ${it.value}" }
                                app.maxBrain.ask(
                                    message = "Hi! Quick health check.",
                                    battery = health.batteryPercent,
                                    hour = hour,
                                    userName = session?.firstName ?: "Krishna",
                                    memories = memList
                                ).onSuccess { res ->
                                    testing = false
                                    testResult = true to "FastAPI (${res.engine}): ${res.reply.take(160)}"
                                    KrishnaRuntimeState.setBackendStatus("Server OK (${res.engine})")
                                }.onFailure { err ->
                                    testing = false
                                    testResult = false to "FastAPI /ask failed: ${err.message}"
                                    KrishnaRuntimeState.setBackendStatus("Server Error")
                                }
                            }
                        },
                        border = BorderStroke(1.dp, KrishnaBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Test FastAPI /ask (Gemini + Groq Backup)", fontSize = 11.sp) }
                }
                Text("Model", color = KrishnaText, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecureSettingsStore.AVAILABLE_MODELS.forEach { (id, _) ->
                        FilterChip(
                            selected = model == id,
                            onClick = { model = id; app.settings.geminiModel = id },
                            label = { Text(id.removePrefix("gemini-"), fontSize = 11.sp) }
                        )
                    }
                }
                OutlinedTextField(
                    value = personality,
                    onValueChange = { personality = it },
                    label = { Text("AI Personality Hint") },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 2
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            app.settings.geminiApiKey = apiKey
                            app.settings.backendUrl = backendUrl
                            app.settings.backendToken = backendToken
                            app.settings.geminiModel = model
                            app.settings.personalityHint = personality
                            KrishnaRuntimeState.setBackendStatus(
                                if (provider == AiProviderType.BACKEND_GATEWAY && backendUrl.isNotBlank()) "Backend Ready"
                                else if (apiKey.isNotBlank()) "Gemini BYOK Ready"
                                else "Offline Ready"
                            )
                            KrishnaRuntimeState.addLog("CFG", "AI settings saved", LogLevel.OK)
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("Save") }
                    OutlinedButton(
                        onClick = {
                            app.settings.geminiApiKey = apiKey
                            app.settings.backendUrl = backendUrl
                            app.settings.backendToken = backendToken
                            app.settings.geminiModel = model
                            testing = true
                            testResult = null
                            scope.launch {
                                val res = if (provider == AiProviderType.BACKEND_GATEWAY) {
                                    app.backendProvider.testConnection()
                                } else {
                                    app.geminiClient.testConnection(apiKey, model)
                                }
                                testing = false
                                testResult = res
                                KrishnaRuntimeState.setBackendStatus(if (res.first) "Online ✓" else "Error")
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("Test") }
                }
                if (testing) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                testResult?.let { (ok, msg) ->
                    Text(msg, color = if (ok) KrishnaEmerald else KrishnaCoral, fontSize = 12.sp)
                }
            }
        }
        item {
            FamilyMoodSettingsCard(app, onToggleMummyMode)
        }
        item {
            StealthAndScheduledCard(app)
        }
        item {
            SectionCard("Safety Mode & Customization") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SafetyMode.entries.forEach { sm ->
                        FilterChip(
                            selected = safetyMode == sm,
                            onClick = { safetyMode = sm; app.settings.safetyMode = sm },
                            label = { Text(sm.title, fontSize = 11.sp) }
                        )
                    }
                }
                Text(safetyMode.shortDesc, color = KrishnaMuted, fontSize = 11.sp)
                Text("Accent Theme", color = KrishnaText, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AccentTheme.entries.forEach { t ->
                        FilterChip(
                            selected = accentTheme == t,
                            onClick = {
                                accentTheme = t
                                app.settings.accentTheme = t
                                KrishnaRuntimeState.setAccentTheme(t)
                            },
                            label = { Text(t.label, fontSize = 11.sp) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = assistantName,
                        onValueChange = { assistantName = it; app.settings.assistantName = it },
                        label = { Text("Assistant Name") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = wakeWord,
                        onValueChange = { wakeWord = it; app.settings.customWakeWord = it },
                        label = { Text("Wake Word") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Text("Voice Speed: ${"%.2f".format(speechRate)}x", color = KrishnaMuted, fontSize = 12.sp)
                Slider(
                    value = speechRate,
                    onValueChange = {
                        speechRate = it
                        app.settings.speechRate = it
                        app.voiceEngine.speechRate = it
                    },
                    valueRange = 0.8f..1.4f
                )
                val availableVoices = remember { app.voiceEngine.getAvailableIndianVoices() }
                var selectedVoice by remember { mutableStateOf(app.settings.preferredVoiceName) }
                Text("Assistant Voice (Indian Hindi / English)", color = KrishnaText, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    FilterChip(
                        selected = selectedVoice.isBlank(),
                        onClick = {
                            selectedVoice = ""
                            app.settings.preferredVoiceName = ""
                            app.voiceEngine.preferredVoiceName = ""
                        },
                        label = { Text("Auto Best", fontSize = 10.sp) }
                    )
                    availableVoices.forEach { (voiceName, label) ->
                        FilterChip(
                            selected = selectedVoice == voiceName,
                            onClick = {
                                selectedVoice = voiceName
                                app.settings.preferredVoiceName = voiceName
                                app.voiceEngine.preferredVoiceName = voiceName
                            },
                            label = { Text(label, fontSize = 10.sp) }
                        )
                    }
                }
                OutlinedButton(
                    onClick = { app.voiceEngine.previewVoice() },
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Test Voice Now 🔊", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                Text(
                    "Pro tip: Best natural voice ke liye Phone Settings → Speech Recognition & Synthesis (Google TTS) → Install Hindi / English (India) HD voice data.",
                    color = KrishnaMuted,
                    fontSize = 10.sp
                )
            }
        }
        item {
            SectionCard("Automation & Guardian Options") {
                ToggleRow("Auto-Start on Phone Boot", "Restarts 24/7 Guardian after restart", autoBoot) {
                    autoBoot = it; app.settings.autoStartOnBoot = it
                }
                ToggleRow("Voice Replies (TTS)", "Read answers aloud (respects Mute)", voiceReplies) {
                    voiceReplies = it; app.settings.voiceRepliesEnabled = it
                }
                ToggleRow("Proactive Health Alerts", "Heat, low battery & low storage warnings", proactiveAlerts) {
                    proactiveAlerts = it; app.settings.proactiveAlertsEnabled = it
                }
                ToggleRow("Auto-Clean Background Apps", "Frees idle RAM when hot or below ${app.settings.lowRamCleanMb} MB", autoClean) {
                    autoClean = it; app.settings.autoCleanBackgroundEnabled = it
                }
                OutlinedButton(onClick = { onToggleWakeWord(!app.settings.wakeWordEnabled) }, modifier = Modifier.fillMaxWidth()) {
                    Text(if (app.settings.wakeWordEnabled) "Pause Hands-Free Wake Word" else "Enable Hands-Free Wake Word", fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun AboutAndLogsSection(app: KrishnaApp) {
    val logs by KrishnaRuntimeState.logs.collectAsState()
    val fmt = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
        item {
            SectionCard("Security, Privacy & Build Info") {
                Text("KRISHNA AI ULTRA v${BuildConfig.VERSION_NAME} (${BuildConfig.APPLICATION_ID})", color = KrishnaText, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text("Encrypted local key store: ${if (app.settings.usingEncryptedStorage) "AES-256 Active" else "Private fallback"}", color = KrishnaEmerald, fontSize = 11.sp)
                Text(
                    "Hard-blocked for auto-tap: UPI, GPay, PhonePe, Paytm, banking apps, password managers, Play Billing checkout, and OTP fields. Zero hidden mic/camera recording.",
                    color = KrishnaMuted,
                    fontSize = 11.sp
                )
            }
        }
        item {
            SectionCard("Realistic Solutions (Memory • Free API • Android Limits)") {
                Text(
                    "1. Persistent Server Memory: SQLite (offline) + Firebase Firestore (krishna-ai-db, owner-only Google Sign-In) syncs your memories & notes so tasks aren't forgotten across reinstalls/devices.\n" +
                        "2. Free AI API Options (no hardcoded keys):\n" +
                        "   • Offline Mode (₹0, zero key): Apps, Play Store, Chrome, YouTube, Maps, Volume, Stealth Lock, Scheduled SMS/Call/WhatsApp, Health, Notes & Reminders.\n" +
                        "   • Google AI Studio Free Tier (aistudio.google.com/apikey) — rate-limited free tier.\n" +
                        "   • max-jarvis-api 3-tier backup: Gemini → Groq free tier (console.groq.com) → OpenRouter free models (openrouter.ai).\n" +
                        "3. Android Security Filters (Honest Truth):\n" +
                        "   • Android blocks unrestricted silent control, banking/OTP taps, hidden recording & bypassing lock screens — we respect those filters.\n" +
                        "   • Full permitted automation works via More → Setup (HyperOS Autostart, Overlay, Accessibility, Notification Listener, Usage Access, Exact Alarms) + optional Windows PC Agent.",
                    color = KrishnaMuted,
                    fontSize = 11.sp
                )
            }
        }
        item {
            Text("Live Action Logs (${logs.size})", color = KrishnaText, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
        }
        items(logs.take(40), key = { it.id }) { entry ->
            val col = when (entry.level) {
                LogLevel.OK -> KrishnaEmerald
                LogLevel.WARN -> KrishnaAmber
                LogLevel.BLOCK -> KrishnaCoral
                LogLevel.INFO -> KrishnaMuted
            }
            Row(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(KrishnaSurface).padding(8.dp),
                verticalAlignment = Alignment.Top
            ) {
                Box(modifier = Modifier.padding(top = 5.dp).size(6.dp).clip(CircleShape).background(col))
                Spacer(Modifier.width(8.dp))
                Column {
                    Text("${fmt.format(Date(entry.timestampMs))} [${entry.tag}]", color = col, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                    Text(entry.message, color = KrishnaText, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
internal fun SectionCard(title: String, content: @Composable () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = KrishnaCard),
        border = BorderStroke(1.dp, KrishnaBorder),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, color = KrishnaText, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            content()
        }
    }
}

@Composable
private fun PermissionRow(label: String, granted: Boolean, onFix: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Icon(
                imageVector = if (granted) Icons.Default.CheckCircle else Icons.Default.Warning,
                contentDescription = null,
                tint = if (granted) KrishnaEmerald else KrishnaAmber,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(label, color = KrishnaText, fontSize = 12.sp)
        }
        OutlinedButton(onClick = onFix, border = BorderStroke(1.dp, KrishnaBorder)) {
            Text(if (granted) "Open" else "Enable", fontSize = 11.sp)
        }
    }
}

@Composable
private fun ToggleRow(title: String, subtitle: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, color = KrishnaText, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = KrishnaMuted, fontSize = 11.sp)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
