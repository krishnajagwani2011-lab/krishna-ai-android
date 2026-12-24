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
import androidx.compose.foundation.layout.Arrangement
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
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
    onPickContactToDial: () -> Unit,
    onOpenCodingChat: () -> Unit
) {
    var section by remember(initialSection) { mutableIntStateOf(initialSection) }
    val sections = listOf("Setup", "Mummy", "Smart Home", "Desktop", "Settings", "About")

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text("Control Center", color = KrishnaText, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Spacer(Modifier.height(8.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            sections.forEachIndexed { idx, label ->
                FilterChip(
                    selected = section == idx,
                    onClick = { section = idx },
                    label = { Text(label, fontSize = 12.sp) }
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        when (section) {
            0 -> SetupSection(app, onRequestRuntimePermissions, onToggleWakeWord, onPickContactToDial)
            1 -> MummySection(app, onToggleMummyMode)
            2 -> SmartHomeSection(app)
            3 -> DesktopAndCodingSection(app, onOpenCodingChat)
            4 -> SettingsSection(app, onToggleWakeWord)
            5 -> AboutAndLogsSection(app)
        }
    }
}

@Composable
private fun SetupSection(
    app: KrishnaApp,
    onRequestRuntimePermissions: () -> Unit,
    onToggleWakeWord: (Boolean) -> Unit,
    onPickContactToDial: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val accessConnected by KrishnaRuntimeState.accessibilityConnected.collectAsState()
    val notifListenerConnected by KrishnaRuntimeState.notificationAccessConnected.collectAsState()
    val guardianRunning by KrishnaRuntimeState.guardianRunning.collectAsState()
    val wakeRunning by KrishnaRuntimeState.wakeWordRunning.collectAsState()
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
    val batteryUnrestricted = remember(resumeTick) {
        (context.getSystemService(Context.POWER_SERVICE) as? PowerManager)?.isIgnoringBatteryOptimizations(context.packageName) == true
    }
    val notifAccessReal = remember(resumeTick, notifListenerConnected) {
        NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
    }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
        item {
            SectionCard("Permissions (Requested Only When Needed)") {
                PermissionRow("Mic / Camera / Notifications", micOk && camOk && notifOk) { onRequestRuntimePermissions() }
                PermissionRow("Accessibility (Screen Control / Close Active)", accessConnected) {
                    runCatching { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }
                PermissionRow("Notification Listener (Read Alerts w/ OTP Redact)", notifAccessReal) {
                    runCatching { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }
                PermissionRow("Battery Unrestricted (24/7 Stability)", batteryUnrestricted) {
                    runCatching { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }
                OutlinedButton(onClick = onPickContactToDial, border = BorderStroke(1.dp, KrishnaBorder), modifier = Modifier.fillMaxWidth()) {
                    Text("Pick Contact → Open Dial Screen (Safe)", color = KrishnaText, fontSize = 12.sp)
                }
            }
        }
        item {
            SectionCard("24/7 Guardian & Voice Activation") {
                ToggleRow(
                    title = "24/7 Guardian + 15-min Watchdog",
                    subtitle = if (guardianRunning) "LIVE — monitoring battery, heat, RAM & storage" else "Paused",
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
                    subtitle = "Persistent mic notification shown (higher battery). Or say \"Hey Google, open KRISHNA AI\" for 0% standby drain.",
                    checked = wakeRunning,
                    onCheckedChange = onToggleWakeWord
                )
                Text(
                    "Android 13–16 sideload tip: App Info → ⋮ → Allow restricted settings (if Accessibility toggle is greyed out).",
                    color = KrishnaAmber,
                    fontSize = 11.sp
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MummySection(app: KrishnaApp, onToggleMummyMode: (Boolean) -> Unit) {
    val context = LocalContext.current
    var enabled by remember { mutableStateOf(app.settings.mummyModeEnabled) }
    var level by remember { mutableStateOf(app.settings.mummyStrictnessLevel) }
    var intervalMins by remember { mutableStateOf(app.settings.mummyReminderMinutes) }
    var sleepOn by remember { mutableStateOf(app.settings.mummySleepReminders) }
    var sleepHour by remember { mutableIntStateOf(app.settings.mummySleepHour) }
    var quietStart by remember { mutableIntStateOf(app.settings.mummyQuietStartHour) }
    var quietEnd by remember { mutableIntStateOf(app.settings.mummyQuietEndHour) }
    var waterOn by remember { mutableStateOf(app.settings.mummyWaterReminders) }
    var studyOn by remember { mutableStateOf(app.settings.mummyStudyPriority) }
    val primary = MaterialTheme.colorScheme.primary

    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
        item {
            SectionCard("Mummy Mode (Strict Caring Indian Mom)") {
                ToggleRow(
                    title = "Mummy Mode Active",
                    subtitle = if (enabled) "Loving, strict Hindi/Hinglish reminders ON" else "Paused anytime",
                    checked = enabled,
                    onCheckedChange = {
                        enabled = it
                        onToggleMummyMode(it)
                    }
                )
                Button(
                    onClick = { app.orchestrator.triggerMummyCheckIn() },
                    colors = ButtonDefaults.buttonColors(containerColor = primary, contentColor = Color(0xFF03141C)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Mummy Check-In Abhi Lo 💬", fontWeight = FontWeight.Bold)
                }
                Text("Strictness Level", color = KrishnaText, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MummyStrictnessLevel.entries.forEach { lvl ->
                        FilterChip(
                            selected = level == lvl,
                            onClick = {
                                level = lvl
                                app.settings.mummyStrictnessLevel = lvl
                            },
                            label = { Text("${lvl.level}. ${lvl.label}", fontSize = 11.sp) }
                        )
                    }
                }
                Text(level.desc, color = KrishnaMuted, fontSize = 11.sp)
            }
        }
        item {
            SectionCard("Schedule, Water, Sleep & Quiet Hours") {
                Text("Reminder Frequency (WorkManager)", color = KrishnaText, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(60L, 90L, 120L, 180L).forEach { mins ->
                        FilterChip(
                            selected = intervalMins == mins,
                            onClick = {
                                intervalMins = mins
                                app.settings.mummyReminderMinutes = mins
                                if (enabled) MummyReminderWorker.schedule(context, mins)
                            },
                            label = { Text("${mins}m", fontSize = 12.sp) }
                        )
                    }
                }
                ToggleRow("Study Priority Mode", "Tracks planned reminders & encourages breaks", studyOn) {
                    studyOn = it; app.settings.mummyStudyPriority = it
                }
                ToggleRow("Water Reminders", "Hydration breaks every few hours", waterOn) {
                    waterOn = it; app.settings.mummyWaterReminders = it
                }
                ToggleRow("Sleep Reminders", "Bedtime warning around ${sleepHour}:00", sleepOn) {
                    sleepOn = it; app.settings.mummySleepReminders = it
                }
                Text("Sleep Hour (24h): ${sleepHour}:00 • Quiet Hours: ${quietStart}:00 → ${quietEnd}:00", color = KrishnaMuted, fontSize = 11.sp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(21, 22, 23).forEach { h ->
                        FilterChip(
                            selected = sleepHour == h,
                            onClick = {
                                sleepHour = h
                                quietStart = h
                                app.settings.mummySleepHour = h
                                app.settings.mummyQuietStartHour = h
                            },
                            label = { Text("Sleep $h:00", fontSize = 11.sp) }
                        )
                    }
                    listOf(6, 7, 8).forEach { h ->
                        FilterChip(
                            selected = quietEnd == h,
                            onClick = {
                                quietEnd = h
                                app.settings.mummyQuietEndHour = h
                            },
                            label = { Text("Wake $h:00", fontSize = 11.sp) }
                        )
                    }
                }
            }
        }
        item {
            SectionCard("Honest Disclosure & Safety") {
                Text(
                    "Mummy Mode never insults, threatens, or shames you. It uses ONLY your planned reminders/tasks and Android WorkManager notifications — it does NOT secretly spy on other apps or claim continuous background monitoring.",
                    color = KrishnaMuted,
                    fontSize = 11.sp
                )
            }
        }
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

@Composable
private fun DesktopAndCodingSection(app: KrishnaApp, onOpenCodingChat: () -> Unit) {
    var url by remember { mutableStateOf(app.settings.desktopAgentUrl) }
    var token by remember { mutableStateOf(app.settings.desktopAgentToken) }
    var pingStatus by remember { mutableStateOf<String?>(null) }
    var pinging by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
        item {
            SectionCard("Companion Desktop Agent (Optional)") {
                Text(
                    "Pair with desktop-agent/agent.py on your Windows/Linux PC (127.0.0.1 over adb reverse or HTTPS tunnel). Uses a required pairing token and strict command allowlists.",
                    color = KrishnaMuted,
                    fontSize = 11.sp
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("Desktop Agent URL (e.g. http://127.0.0.1:8787)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = token,
                    onValueChange = { token = it },
                    label = { Text("Pairing Token") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        app.settings.desktopAgentUrl = url
                        app.settings.desktopAgentToken = token
                        pinging = true
                        pingStatus = null
                        scope.launch {
                            val result = withContext(Dispatchers.IO) {
                                runCatching {
                                    val clean = url.trim().trimEnd('/')
                                    require(clean.startsWith("https://") || clean.startsWith("http://127.0.0.1") || clean.startsWith("http://localhost")) {
                                        "Use https:// or adb-reversed http://127.0.0.1"
                                    }
                                    val conn = (URL("$clean/health").openConnection() as HttpURLConnection).apply {
                                        connectTimeout = 5000; readTimeout = 5000
                                        if (token.isNotBlank()) setRequestProperty("Authorization", "Bearer ${token.trim()}")
                                    }
                                    try {
                                        val code = conn.responseCode
                                        if (code in 200..299) "Desktop Agent Connected (HTTP $code)" else "Agent returned HTTP $code"
                                    } finally { conn.disconnect() }
                                }.getOrElse { "Unreachable: ${it.message}" }
                            }
                            pinging = false
                            pingStatus = result
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Save & Ping Desktop Agent") }
                if (pinging) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                pingStatus?.let {
                    Text(it, color = if (it.startsWith("Desktop Agent Connected")) KrishnaEmerald else KrishnaAmber, fontSize = 12.sp)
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
private fun SettingsSection(app: KrishnaApp, onToggleWakeWord: (Boolean) -> Unit) {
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
                        label = { Text("Gemini API Key (Encrypted)") },
                        visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = if (showKey) "Hide key" else "Show key",
                        color = MaterialTheme.colorScheme.primary,
                        fontSize = 11.sp,
                        modifier = Modifier.clickable { showKey = !showKey }
                    )
                } else {
                    OutlinedTextField(
                        value = backendUrl,
                        onValueChange = { backendUrl = it },
                        label = { Text("Backend Gateway URL (https://...)") },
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
