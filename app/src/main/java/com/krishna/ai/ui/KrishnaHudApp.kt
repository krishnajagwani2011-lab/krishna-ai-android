package com.krishna.ai.ui

import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.krishna.ai.KrishnaApp
import com.krishna.ai.core.AgentStatus
import com.krishna.ai.core.AiMode
import com.krishna.ai.core.KrishnaRuntimeState
import com.krishna.ai.core.SecurityPolicy
import com.krishna.ai.core.WebSource
import com.krishna.ai.mummy.FamilyMood
import com.krishna.ai.services.KrishnaAccessibilityService
import com.krishna.ai.services.ReminderWorker
import com.krishna.ai.ui.theme.KrishnaAmber
import com.krishna.ai.ui.theme.KrishnaBg
import com.krishna.ai.ui.theme.KrishnaBorder
import com.krishna.ai.ui.theme.KrishnaCard
import com.krishna.ai.ui.theme.KrishnaCoral
import com.krishna.ai.ui.theme.KrishnaEmerald
import com.krishna.ai.ui.theme.KrishnaMuted
import com.krishna.ai.ui.theme.KrishnaSurface
import com.krishna.ai.ui.theme.KrishnaText
import org.json.JSONArray
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class InstalledAppItem(val label: String, val packageName: String)

@Composable
fun KrishnaHudApp(
    app: KrishnaApp,
    onRequestMicAndStartVoice: () -> Unit,
    onRequestRuntimePermissions: () -> Unit,
    onToggleWakeWord: (Boolean) -> Unit,
    onToggleMummyMode: (Boolean) -> Unit,
    onSelectFamilyMood: (FamilyMood) -> Unit,
    onOpenAiStudio: () -> Unit,
    onStartLiveVoice: () -> Unit,
    onStartLiveCamera: () -> Unit,
    onStartScreenShare: () -> Unit,
    onStopScreenShare: () -> Unit,
    onPickImageForVision: (String) -> Unit,
    onPickContactToDial: () -> Unit,
    onExportDataJson: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var moreInitialSection by remember { mutableIntStateOf(0) }

    Scaffold(
        containerColor = KrishnaBg,
        bottomBar = {
            NavigationBar(containerColor = KrishnaSurface) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.AutoAwesome, contentDescription = "Core") },
                    label = { Text("Core", fontSize = 11.sp) }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.Mic, contentDescription = "Live") },
                    label = { Text("Live", fontSize = 11.sp) }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = "Chat") },
                    label = { Text("Chat", fontSize = 11.sp) }
                )
                NavigationBarItem(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    icon = { Icon(Icons.Default.Apps, contentDescription = "Apps") },
                    label = { Text("Apps", fontSize = 11.sp) }
                )
                NavigationBarItem(
                    selected = selectedTab == 4,
                    onClick = { selectedTab = 4 },
                    icon = { Icon(Icons.Default.MoreHoriz, contentDescription = "More") },
                    label = { Text("More", fontSize = 11.sp) }
                )
            }
        }
    ) { innerPadding ->
        Crossfade(
            targetState = selectedTab,
            animationSpec = tween(200),
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            label = "mainTabs"
        ) { tab ->
            when (tab) {
                0 -> CoreHomeTab(
                    app = app,
                    onTalkClick = onRequestMicAndStartVoice,
                    onOpenChat = { selectedTab = 2 },
                    onOpenApps = { selectedTab = 3 },
                    onOpenAutomation = {
                        moreInitialSection = 0
                        selectedTab = 4
                    },
                    onOpenAiSettings = {
                        moreInitialSection = 5
                        selectedTab = 4
                    },
                    onOpenDesktop = {
                        moreInitialSection = 4
                        selectedTab = 4
                    },
                    onOpenPhoneHealth = {
                        moreInitialSection = 1
                        selectedTab = 4
                    },
                    onOpenLive = { selectedTab = 1 },
                    onSelectFamilyMood = onSelectFamilyMood,
                    onOpenAiStudio = onOpenAiStudio
                )
                1 -> LiveModeTab(
                    app = app,
                    onSelectFamilyMood = onSelectFamilyMood,
                    onStartLiveVoice = onStartLiveVoice,
                    onStartLiveCamera = onStartLiveCamera,
                    onStartScreenShare = onStartScreenShare,
                    onStopScreenShare = onStopScreenShare,
                    onOpenAiStudio = onOpenAiStudio,
                    onOpenAiSettings = {
                        moreInitialSection = 5
                        selectedTab = 4
                    }
                )
                2 -> ChatTab(
                    app = app,
                    onMicClick = onRequestMicAndStartVoice,
                    onPickImage = onPickImageForVision,
                    onSelectFamilyMood = onSelectFamilyMood,
                    onOpenAiStudio = onOpenAiStudio,
                    onOpenAiSettings = {
                        moreInitialSection = 5
                        selectedTab = 4
                    }
                )
                3 -> AppsTab(app = app)
                4 -> MoreTab(
                    app = app,
                    initialSection = moreInitialSection,
                    onRequestRuntimePermissions = onRequestRuntimePermissions,
                    onToggleWakeWord = onToggleWakeWord,
                    onToggleMummyMode = onToggleMummyMode,
                    onSelectFamilyMood = onSelectFamilyMood,
                    onOpenAiStudio = onOpenAiStudio,
                    onPickContactToDial = onPickContactToDial,
                    onExportDataJson = onExportDataJson,
                    onOpenCodingChat = {
                        app.settings.activeAiMode = AiMode.CODING
                        app.settings.autoDetectMode = false
                        KrishnaRuntimeState.setActiveMode(AiMode.CODING)
                        selectedTab = 2
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CoreHomeTab(
    app: KrishnaApp,
    onTalkClick: () -> Unit,
    onOpenChat: () -> Unit,
    onOpenApps: () -> Unit,
    onOpenAutomation: () -> Unit,
    onOpenAiSettings: () -> Unit,
    onOpenDesktop: () -> Unit,
    onOpenPhoneHealth: () -> Unit,
    onOpenLive: () -> Unit,
    onSelectFamilyMood: (FamilyMood) -> Unit,
    onOpenAiStudio: () -> Unit
) {
    val status by KrishnaRuntimeState.agentStatus.collectAsState()
    val reply by KrishnaRuntimeState.lastReply.collectAsState()
    val error by KrishnaRuntimeState.lastError.collectAsState()
    val health by KrishnaRuntimeState.health.collectAsState()
    val mode by KrishnaRuntimeState.activeMode.collectAsState()
    val activeMood by KrishnaRuntimeState.activeFamilyMood.collectAsState()
    val backendStatus by KrishnaRuntimeState.backendStatus.collectAsState()
    val pcConnStatus by KrishnaRuntimeState.pcConnectionStatus.collectAsState()
    val pcActiveTasks by KrishnaRuntimeState.pcActiveTasksCount.collectAsState()
    val guardianRunning by KrishnaRuntimeState.guardianRunning.collectAsState()
    val isMuted by KrishnaRuntimeState.isMuted.collectAsState()
    val basePrimary = MaterialTheme.colorScheme.primary
    val primary = if (activeMood == FamilyMood.JARVIS) basePrimary else Color(activeMood.accentHex)
    val secondary = MaterialTheme.colorScheme.secondary
    val needsAiKey = app.settings.geminiApiKey.isBlank() && app.settings.backendUrl.isBlank()

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Spacer(Modifier.height(6.dp)) }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusBadge(backendStatus, if (backendStatus.contains("Error")) KrishnaCoral else KrishnaEmerald)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(onClick = {
                        val next = !isMuted
                        KrishnaRuntimeState.setMuted(next)
                        if (next) app.voiceEngine.stopSpeaking()
                    }) {
                        Icon(
                            imageVector = if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = "Mute toggle",
                            tint = if (isMuted) KrishnaCoral else primary
                        )
                    }
                    if (status == AgentStatus.SPEAKING || status == AgentStatus.ACTING || status == AgentStatus.LISTENING) {
                        IconButton(onClick = { app.orchestrator.emergencyStop() }) {
                            Icon(Icons.Default.Stop, contentDescription = "Stop", tint = KrishnaCoral)
                        }
                    }
                }
            }
        }

        item {
            AnimatedVisibility(visible = !error.isNullOrBlank()) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF2B111B)),
                    border = BorderStroke(1.dp, KrishnaCoral),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(error.orEmpty(), color = KrishnaText, fontSize = 12.sp, modifier = Modifier.weight(1f))
                        IconButton(onClick = { KrishnaRuntimeState.setError(null) }) {
                            Icon(Icons.Default.Close, contentDescription = "Dismiss", tint = KrishnaCoral, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }

        item {
            Spacer(Modifier.height(4.dp))
            AnimatedJarvisCore(status = status, accent = primary, secondary = secondary, onClick = onTalkClick)
            Spacer(Modifier.height(10.dp))
            Text(
                text = app.settings.assistantName.uppercase(),
                color = primary,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 22.sp,
                letterSpacing = 2.sp
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = statusDisplayText(status),
                color = if (status == AgentStatus.BLOCKED || status == AgentStatus.ERROR) KrishnaCoral else KrishnaMuted,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(Modifier.height(6.dp))
            AudioWaveformBars(active = status in setOf(AgentStatus.LISTENING, AgentStatus.SPEAKING, AgentStatus.THINKING), color = primary)
            Spacer(Modifier.height(8.dp))
            Text(
                text = reply,
                color = KrishnaText,
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                maxLines = 4,
                overflow = TextOverflow.Ellipsis
            )
        }

        item {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                FamilyMood.entries.forEach { mood ->
                    FilterChip(
                        selected = activeMood == mood,
                        onClick = { onSelectFamilyMood(mood) },
                        label = { Text(mood.label, fontSize = 11.sp, fontWeight = if (activeMood == mood) FontWeight.Bold else FontWeight.Normal) }
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                StatusBadge("Mode: ${mode.label}", primary)
                StatusBadge(if (guardianRunning) "24/7 Guardian ON" else "Guardian OFF", if (guardianRunning) KrishnaEmerald else KrishnaMuted)
                Box(modifier = Modifier.clickable { onOpenDesktop() }) {
                    val pcLabel = if (pcActiveTasks > 0) "$pcConnStatus ($pcActiveTasks)" else pcConnStatus
                    val pcCol = when {
                        pcConnStatus.contains("Connected") -> KrishnaEmerald
                        pcConnStatus.contains("Offline") -> KrishnaCoral
                        else -> KrishnaAmber
                    }
                    StatusBadge(pcLabel, pcCol)
                }
                Box(modifier = Modifier.clickable { onOpenPhoneHealth() }) {
                    StatusBadge("Phone Health Report", KrishnaEmerald)
                }
                Box(modifier = Modifier.clickable { onOpenLive() }) {
                    StatusBadge("Live Voice/Cam/Screen", primary)
                }
                Box(modifier = Modifier.clickable { app.orchestrator.triggerFamilyCheckIn(activeMood) }) {
                    StatusBadge("${activeMood.label} Check-In 💬", primary)
                }
            }
            if (needsAiKey) {
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = onOpenAiStudio, border = BorderStroke(1.dp, primary.copy(alpha = 0.65f))) {
                        Text("Get Key (AI Studio)", fontSize = 11.sp, color = primary)
                    }
                    OutlinedButton(onClick = onOpenAiSettings, border = BorderStroke(1.dp, KrishnaBorder)) {
                        Text("Paste Key", fontSize = 11.sp)
                    }
                }
            }
        }

        item {
            // 5 requested main JARVIS action buttons
            Button(
                onClick = onTalkClick,
                colors = ButtonDefaults.buttonColors(containerColor = primary, contentColor = Color(0xFF03141C)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(50.dp)
            ) {
                Icon(Icons.Default.Mic, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Talk to Krishna", fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
            Spacer(Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onOpenChat, border = BorderStroke(1.dp, KrishnaBorder), modifier = Modifier.weight(1f)) {
                    Text("Type a message", fontSize = 12.sp, maxLines = 1)
                }
                OutlinedButton(onClick = onOpenApps, border = BorderStroke(1.dp, KrishnaBorder), modifier = Modifier.weight(1f)) {
                    Text("Open Apps", fontSize = 12.sp, maxLines = 1)
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onOpenAutomation, border = BorderStroke(1.dp, KrishnaBorder), modifier = Modifier.weight(1f)) {
                    Text("Smart Automation", fontSize = 12.sp, maxLines = 1)
                }
                OutlinedButton(onClick = onOpenAiSettings, border = BorderStroke(1.dp, KrishnaBorder), modifier = Modifier.weight(1f)) {
                    Text("AI Settings", fontSize = 12.sp, maxLines = 1)
                }
            }
        }

        item {
            SectionCard("Live Device Health & RAM Cleaner") {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    HealthMetric("Battery", "${health.batteryPercent}%", if (health.batteryPercent <= 20) KrishnaCoral else KrishnaEmerald)
                    HealthMetric("Temp", "${"%.1f".format(health.temperatureCelsius)}°C", if (health.temperatureCelsius >= 42f) KrishnaCoral else primary)
                    HealthMetric("RAM Free", "${health.ramFreeMb} MB", secondary)
                    HealthMetric("Storage", "${"%.1f".format(health.storageFreeGb)} GB", KrishnaText)
                }
                Text("Network: ${health.networkStatus}", color = KrishnaMuted, fontSize = 11.sp)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { app.orchestrator.cleanBackgroundAppsNow() },
                        colors = ButtonDefaults.buttonColors(containerColor = KrishnaEmerald, contentColor = Color(0xFF021F16)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Clean RAM", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = {
                            val res = app.appCleaner.closeActiveAndClean(KrishnaAccessibilityService.instance)
                            val msg = if (res.closedActiveApp) "Active app exited + ${res.clearedAppsCount} idle apps cleaned!"
                            else "${res.clearedAppsCount} idle apps cleaned (Accessibility ON karein active app exit ke liye)."
                            KrishnaRuntimeState.setReply(msg)
                            KrishnaRuntimeState.updateHealth(app.healthMonitor.capture())
                        },
                        border = BorderStroke(1.dp, KrishnaBorder),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Close Active", fontSize = 12.sp)
                    }
                }
            }
        }

        item { Spacer(Modifier.height(10.dp)) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChatTab(
    app: KrishnaApp,
    onMicClick: () -> Unit,
    onPickImage: (String) -> Unit,
    onSelectFamilyMood: (FamilyMood) -> Unit,
    onOpenAiStudio: () -> Unit,
    onOpenAiSettings: () -> Unit
) {
    val messages by KrishnaRuntimeState.chatMessages.collectAsState()
    val activeMode by KrishnaRuntimeState.activeMode.collectAsState()
    val activeMood by KrishnaRuntimeState.activeFamilyMood.collectAsState()
    val status by KrishnaRuntimeState.agentStatus.collectAsState()
    var autoMode by remember { mutableStateOf(app.settings.autoDetectMode) }
    var input by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val primary = if (activeMood == FamilyMood.JARVIS) MaterialTheme.colorScheme.primary else Color(activeMood.accentHex)
    val needsAiKey = app.settings.geminiApiKey.isBlank() && app.settings.backendUrl.isBlank()

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.size - 1)
    }

    Column(modifier = Modifier.fillMaxSize().padding(12.dp)) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            FamilyMood.entries.forEach { mood ->
                FilterChip(
                    selected = activeMood == mood,
                    onClick = { onSelectFamilyMood(mood) },
                    label = { Text(mood.label, fontSize = 10.sp) }
                )
            }
        }
        Spacer(Modifier.height(2.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            AiMode.entries.forEach { m ->
                FilterChip(
                    selected = !autoMode && activeMode == m,
                    onClick = {
                        autoMode = false
                        app.settings.autoDetectMode = false
                        app.settings.activeAiMode = m
                        KrishnaRuntimeState.setActiveMode(m)
                    },
                    label = { Text(m.label, fontSize = 10.sp) }
                )
            }
            FilterChip(
                selected = autoMode,
                onClick = {
                    autoMode = !autoMode
                    app.settings.autoDetectMode = autoMode
                },
                label = { Text("Auto", fontSize = 10.sp) }
            )
        }
        if (needsAiKey) {
            Spacer(Modifier.height(4.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(onClick = onOpenAiStudio, border = BorderStroke(1.dp, primary.copy(alpha = 0.65f)), modifier = Modifier.weight(1f)) {
                    Text("Get Key (AI Studio)", fontSize = 10.sp, color = primary)
                }
                OutlinedButton(onClick = onOpenAiSettings, border = BorderStroke(1.dp, KrishnaBorder), modifier = Modifier.weight(1f)) {
                    Text("Enter Key in Settings", fontSize = 10.sp)
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { app.orchestrator.summarizeConversation() }, modifier = Modifier.weight(1f)) {
                Text("Summarize", fontSize = 11.sp)
            }
            OutlinedButton(onClick = { onPickImage(input) }, modifier = Modifier.weight(1f)) {
                Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text("Vision", fontSize = 11.sp)
            }
            OutlinedButton(onClick = {
                app.localDb.clearChatMessages()
                KrishnaRuntimeState.setChatMessages(emptyList())
            }) {
                Text("Clear", fontSize = 11.sp, color = KrishnaCoral)
            }
        }
        Spacer(Modifier.height(8.dp))

        LazyColumn(
            state = listState,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f).fillMaxWidth()
        ) {
            if (messages.isEmpty()) {
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = KrishnaSurface), border = BorderStroke(1.dp, KrishnaBorder)) {
                        Text(
                            "Kuch bhi poochiye ya bolein: \"Chrome kholo\", \"YouTube par AI tutorial search karo\", \"Meri battery kitni hai?\", \"Note banao homework\", ya Vision se screenshot analyze karwayein.",
                            color = KrishnaMuted,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            }
            items(messages, key = { "${it.id}_${it.timestampMs}" }) { msg ->
                val isUser = msg.role == "user"
                val sources = remember(msg.sourcesJson) { parseSources(msg.sourcesJson) }
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
                ) {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = if (isUser) primary.copy(alpha = 0.2f) else KrishnaCard
                        ),
                        border = BorderStroke(1.dp, if (isUser) primary.copy(alpha = 0.55f) else KrishnaBorder),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                "${if (isUser) "You" else app.settings.assistantName} • ${msg.mode.label}",
                                color = if (isUser) primary else KrishnaEmerald,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(msg.content, color = KrishnaText, fontSize = 13.sp)
                            if (sources.isNotEmpty()) {
                                Spacer(Modifier.height(6.dp))
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    sources.forEach { s ->
                                        FilterChip(
                                            selected = false,
                                            onClick = { app.orchestrator.openWebsite(s.url) },
                                            label = { Text(s.title.take(26), fontSize = 10.sp) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            IconButton(onClick = if (status == AgentStatus.SPEAKING) ({ app.voiceEngine.stopSpeaking() }) else onMicClick) {
                Icon(
                    imageVector = if (status == AgentStatus.SPEAKING) Icons.Default.Stop else Icons.Default.Mic,
                    contentDescription = "Voice",
                    tint = if (status == AgentStatus.SPEAKING) KrishnaCoral else primary
                )
            }
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                placeholder = { Text("Type command or question...", fontSize = 12.sp) },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = {
                if (input.isNotBlank()) {
                    app.orchestrator.submitCommand(input, source = "text")
                    input = ""
                }
            }) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send", tint = primary)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AppsTab(app: KrishnaApp) {
    val context = LocalContext.current
    val pm = context.packageManager
    val favorites by KrishnaRuntimeState.favoritePackages.collectAsState()
    val aliases by KrishnaRuntimeState.voiceAliases.collectAsState()
    var query by remember { mutableStateOf("") }
    var webOrStoreQuery by remember { mutableStateOf("") }
    var aliasPhrase by remember { mutableStateOf("") }
    var aliasPkg by remember { mutableStateOf("com.android.chrome") }
    var aliasLabel by remember { mutableStateOf("Chrome") }

    val allApps = remember {
        runCatching {
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            pm.queryIntentActivities(intent, 0)
                .mapNotNull { info ->
                    val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                    val label = info.loadLabel(pm).toString()
                    InstalledAppItem(label, pkg)
                }
                .distinctBy { it.packageName }
                .sortedBy { it.label.lowercase() }
        }.getOrDefault(emptyList())
    }
    val filtered = remember(allApps, query, favorites) {
        allApps.filter {
            query.isBlank() || it.label.contains(query, ignoreCase = true) || it.packageName.contains(query, ignoreCase = true)
        }.sortedByDescending { favorites.contains(it.packageName) }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            SectionCard("Quick Android Controls & Web") {
                OutlinedTextField(
                    value = webOrStoreQuery,
                    onValueChange = { webOrStoreQuery = it },
                    label = { Text("URL, search term, place, or number") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    QuickChip("Play Store") { app.orchestrator.openPlayStore(webOrStoreQuery) }
                    QuickChip("Chrome / Web") {
                        val q = webOrStoreQuery.trim()
                        if (q.contains('.') && !q.contains(' ')) app.orchestrator.openWebsite(q)
                        else if (q.isNotEmpty()) app.orchestrator.searchWebInChrome(q)
                        else app.orchestrator.openWebsite("https://www.google.com")
                    }
                    QuickChip("YouTube Search") { app.orchestrator.openYouTubeSearch(webOrStoreQuery.ifBlank { "AI tutorial" }) }
                    QuickChip("Google Maps") { app.orchestrator.openMapsSearch(webOrStoreQuery.ifBlank { "India" }) }
                    QuickChip("Calculator") { app.orchestrator.openCalculator() }
                    QuickChip("Settings") { app.orchestrator.openSettingsScreen("main") }
                    QuickChip("Dial Screen") { app.orchestrator.openDialScreen(webOrStoreQuery) }
                    QuickChip("Email Draft") { app.orchestrator.prepareEmailDraft("", "$webOrStoreQuery|") }
                }
            }
        }

        item {
            SectionCard("Custom Voice Aliases") {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = aliasPhrase,
                        onValueChange = { aliasPhrase = it },
                        label = { Text("Phrase (e.g. bhai padhai)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = aliasLabel,
                        onValueChange = { aliasLabel = it },
                        label = { Text("App name") },
                        singleLine = true,
                        modifier = Modifier.weight(0.7f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = aliasPkg,
                        onValueChange = { aliasPkg = it },
                        label = { Text("Package (e.g. com.android.chrome)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(onClick = {
                        if (aliasPhrase.isNotBlank() && aliasPkg.isNotBlank()) {
                            app.localDb.saveVoiceAlias(aliasPhrase, aliasPkg, aliasLabel.ifBlank { aliasPkg })
                            KrishnaRuntimeState.setVoiceAliases(app.localDb.getVoiceAliases())
                            aliasPhrase = ""
                        }
                    }) { Icon(Icons.Default.Add, contentDescription = "Add alias") }
                }
                aliases.forEach { a ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("\"${a.aliasPhrase}\" → ${a.targetLabel}", color = KrishnaText, fontSize = 12.sp, modifier = Modifier.weight(1f))
                        IconButton(onClick = {
                            app.localDb.deleteVoiceAlias(a.id)
                            KrishnaRuntimeState.setVoiceAliases(app.localDb.getVoiceAliases())
                        }) { Icon(Icons.Default.Delete, contentDescription = "Delete", tint = KrishnaCoral, modifier = Modifier.size(16.dp)) }
                    }
                }
            }
        }

        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("Search ${allApps.size} installed / sideloaded apps") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }

        items(filtered, key = { it.packageName }) { item ->
            val isFav = favorites.contains(item.packageName)
            val iconBmp = remember(item.packageName) { loadAppIconBitmap(pm, item.packageName) }
            Card(
                colors = CardDefaults.cardColors(containerColor = KrishnaCard),
                border = BorderStroke(1.dp, if (isFav) MaterialTheme.colorScheme.primary.copy(alpha = 0.6f) else KrishnaBorder),
                modifier = Modifier.fillMaxWidth().clickable {
                    runCatching {
                        val launch = pm.getLaunchIntentForPackage(item.packageName)
                        if (launch != null) {
                            context.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            KrishnaRuntimeState.setActivePackage(item.packageName)
                        } else app.orchestrator.openPlayStore(item.label)
                    }
                }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (iconBmp != null) {
                        Image(bitmap = iconBmp, contentDescription = item.label, modifier = Modifier.size(36.dp).clip(RoundedCornerShape(8.dp)))
                    } else {
                        Box(modifier = Modifier.size(36.dp).clip(RoundedCornerShape(8.dp)).background(KrishnaSurface))
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(item.label, color = KrishnaText, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(item.packageName, color = KrishnaMuted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    IconButton(onClick = {
                        val updated = if (isFav) favorites - item.packageName else favorites + item.packageName
                        app.settings.favoritePackages = updated
                        KrishnaRuntimeState.setFavoritePackages(updated)
                    }) {
                        Icon(
                            imageVector = if (isFav) Icons.Default.Star else Icons.Default.StarBorder,
                            contentDescription = "Favorite",
                            tint = if (isFav) KrishnaAmber else KrishnaMuted,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(onClick = { app.appCleaner.openAppInfoForManualForceStop(item.packageName) }) {
                        Icon(Icons.Default.Info, contentDescription = "App Info / Force Stop", tint = KrishnaMuted, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MemoryTab(app: KrishnaApp, onExportDataJson: () -> Unit) {
    val context = LocalContext.current
    val activeProfile by KrishnaRuntimeState.activeFamilyMood.collectAsState()
    val memories by KrishnaRuntimeState.memories.collectAsState()
    val notes by KrishnaRuntimeState.notes.collectAsState()
    val reminders by KrishnaRuntimeState.reminders.collectAsState()
    val history by KrishnaRuntimeState.commandHistory.collectAsState()
    var sub by remember { mutableIntStateOf(0) }
    var memKey by remember { mutableStateOf("") }
    var memVal by remember { mutableStateOf("") }
    var memError by remember { mutableStateOf<String?>(null) }
    var noteTitle by remember { mutableStateOf("") }
    var noteBody by remember { mutableStateOf("") }
    var remTitle by remember { mutableStateOf("") }
    var remMins by remember { mutableStateOf("60") }
    var remDaily by remember { mutableStateOf(false) }
    var showClearDialog by remember { mutableStateOf(false) }
    val fmt = remember { SimpleDateFormat("dd MMM HH:mm", Locale.getDefault()) }

    Column(modifier = Modifier.fillMaxSize().padding(14.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Memory (${activeProfile.label})", color = KrishnaText, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Row {
                IconButton(onClick = onExportDataJson) {
                    Icon(Icons.Default.Download, contentDescription = "Export JSON", tint = MaterialTheme.colorScheme.primary)
                }
                IconButton(onClick = { showClearDialog = true }) {
                    Icon(Icons.Default.Delete, contentDescription = "Clear all", tint = KrishnaCoral)
                }
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Memories", "Notes", "Reminders", "History").forEachIndexed { i, title ->
                FilterChip(selected = sub == i, onClick = { sub = i }, label = { Text(title, fontSize = 12.sp) })
            }
        }
        Spacer(Modifier.height(8.dp))

        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when (sub) {
                0 -> {
                    item {
                        SectionCard("Add ${activeProfile.label} Profile Memory (Isolated)") {
                            Text("Isolated to ${activeProfile.label}. Passwords, OTPs, API keys & cards are automatically rejected.", color = KrishnaMuted, fontSize = 11.sp)
                            OutlinedTextField(memKey, { memKey = it }, label = { Text("Topic / Key (e.g. Exam goal)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(memVal, { memVal = it }, label = { Text("Value") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            memError?.let { Text(it, color = KrishnaCoral, fontSize = 11.sp) }
                            Button(onClick = {
                                if (memKey.isNotBlank() && memVal.isNotBlank()) {
                                    val pid = activeProfile.name
                                    val id = app.localDb.saveMemory("preference", memKey, memVal, profileId = pid)
                                    if (id < 0) memError = "Blocked: secret/password/OTP data cannot be saved as memory."
                                    else {
                                        memError = null; memKey = ""; memVal = ""
                                        KrishnaRuntimeState.setMemories(app.localDb.getMemories(profileId = pid))
                                    }
                                }
                            }, modifier = Modifier.fillMaxWidth()) { Text("Save Memory") }
                        }
                    }
                    items(memories, key = { it.id }) { m ->
                        Card(colors = CardDefaults.cardColors(containerColor = KrishnaCard), border = BorderStroke(1.dp, KrishnaBorder)) {
                            Row(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(m.key, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    Text(m.value, color = KrishnaText, fontSize = 12.sp)
                                }
                                IconButton(onClick = {
                                    app.localDb.deleteMemory(m.id)
                                    KrishnaRuntimeState.setMemories(app.localDb.getMemories(profileId = activeProfile.name))
                                }) { Icon(Icons.Default.Delete, contentDescription = "Delete", tint = KrishnaCoral, modifier = Modifier.size(16.dp)) }
                            }
                        }
                    }
                }
                1 -> {
                    item {
                        SectionCard("Create Note (${activeProfile.label})") {
                            OutlinedTextField(noteTitle, { noteTitle = it }, label = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(noteBody, { noteBody = it }, label = { Text("Note body") }, modifier = Modifier.fillMaxWidth(), maxLines = 3)
                            Button(onClick = {
                                if (noteBody.isNotBlank()) {
                                    app.orchestrator.createNote(noteTitle.ifBlank { "Quick Note" }, noteBody)
                                    noteTitle = ""; noteBody = ""
                                }
                            }, modifier = Modifier.fillMaxWidth()) { Text("Save Note") }
                        }
                    }
                    items(notes, key = { it.id }) { n ->
                        Card(colors = CardDefaults.cardColors(containerColor = KrishnaCard), border = BorderStroke(1.dp, KrishnaBorder)) {
                            Row(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(n.title, color = KrishnaText, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    Text(n.body, color = KrishnaMuted, fontSize = 12.sp)
                                }
                                IconButton(onClick = {
                                    app.localDb.deleteNote(n.id)
                                    KrishnaRuntimeState.setNotes(app.localDb.getNotes(profileId = activeProfile.name))
                                }) { Icon(Icons.Default.Delete, contentDescription = "Delete", tint = KrishnaCoral, modifier = Modifier.size(16.dp)) }
                            }
                        }
                    }
                }
                2 -> {
                    item {
                        SectionCard("Schedule Reminder (WorkManager)") {
                            Text("Android Doze mode may shift exact timing slightly.", color = KrishnaMuted, fontSize = 11.sp)
                            OutlinedTextField(remTitle, { remTitle = it }, label = { Text("Reminder title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(remMins, { remMins = it.filter { c -> c.isDigit() } }, label = { Text("Delay (min)") }, singleLine = true, modifier = Modifier.weight(1f))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("Daily", color = KrishnaText, fontSize = 12.sp)
                                    Switch(remDaily, { remDaily = it })
                                }
                            }
                            Button(onClick = {
                                if (remTitle.isNotBlank()) {
                                    app.orchestrator.createReminder(remTitle, remMins.toLongOrNull() ?: 60L, remDaily)
                                    remTitle = ""
                                }
                            }, modifier = Modifier.fillMaxWidth()) { Text("Set Reminder") }
                        }
                    }
                    items(reminders, key = { it.id }) { r ->
                        Card(colors = CardDefaults.cardColors(containerColor = KrishnaCard), border = BorderStroke(1.dp, KrishnaBorder)) {
                            Row(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(r.title, color = KrishnaText, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                    Text("${fmt.format(Date(r.triggerAtMs))} • ${if (r.repeatDaily) "Daily" else "Once"} • ${r.status}", color = KrishnaMuted, fontSize = 11.sp)
                                }
                                IconButton(onClick = {
                                    ReminderWorker.cancel(context, r.workRequestId, r.id, r.repeatDaily)
                                    app.localDb.deleteReminder(r.id)
                                    KrishnaRuntimeState.setReminders(app.localDb.getReminders())
                                }) { Icon(Icons.Default.Delete, contentDescription = "Cancel", tint = KrishnaCoral, modifier = Modifier.size(16.dp)) }
                            }
                        }
                    }
                }
                else -> {
                    items(history, key = { it.id }) { h ->
                        Card(colors = CardDefaults.cardColors(containerColor = KrishnaSurface), border = BorderStroke(1.dp, KrishnaBorder)) {
                            Column(modifier = Modifier.fillMaxWidth().padding(10.dp)) {
                                Text("[${h.source} • ${h.status}] ${h.command}", color = KrishnaText, fontWeight = FontWeight.Medium, fontSize = 12.sp)
                                Text(h.resultSummary, color = KrishnaMuted, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("Clear all local data?") },
            text = { Text("Chat history, memories, notes, reminders, and voice aliases will be deleted from this device.") },
            confirmButton = {
                TextButton(onClick = {
                    app.localDb.clearAllUserData()
                    app.refreshDbState()
                    showClearDialog = false
                }) { Text("Delete All", color = KrishnaCoral) }
            },
            dismissButton = { TextButton(onClick = { showClearDialog = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun AnimatedJarvisCore(status: AgentStatus, accent: Color, secondary: Color, onClick: () -> Unit) {
    val speedMs = when (status) {
        AgentStatus.ACTING -> 1000
        AgentStatus.THINKING -> 1300
        AgentStatus.LISTENING, AgentStatus.SPEAKING -> 850
        else -> 4400
    }
    val ringColor = when (status) {
        AgentStatus.LISTENING, AgentStatus.ACTING -> KrishnaEmerald
        AgentStatus.WAITING_APPROVAL -> KrishnaAmber
        AgentStatus.BLOCKED, AgentStatus.ERROR -> KrishnaCoral
        else -> accent
    }
    val inf = rememberInfiniteTransition(label = "jarvisCore")
    val angle by inf.animateFloat(0f, 360f, infiniteRepeatable(tween(speedMs, easing = LinearEasing)), label = "rot")
    val pulse by inf.animateFloat(0.86f, 1.07f, infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Reverse), label = "pls")

    Box(
        modifier = Modifier.size(152.dp).clip(CircleShape).clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val rOuter = size.minDimension * 0.46f
            val rInner = size.minDimension * 0.36f
            drawCircle(
                brush = Brush.radialGradient(listOf(ringColor.copy(alpha = 0.25f), Color.Transparent)),
                radius = rOuter * 1.08f
            )
            drawArc(ringColor, angle, 115f, false, Offset(cx - rOuter, cy - rOuter), Size(rOuter * 2, rOuter * 2), style = Stroke(6f, cap = StrokeCap.Round))
            drawArc(secondary, angle + 150f, 85f, false, Offset(cx - rOuter, cy - rOuter), Size(rOuter * 2, rOuter * 2), style = Stroke(4.5f, cap = StrokeCap.Round))
            drawArc(ringColor.copy(alpha = 0.55f), -angle * 1.2f, 140f, false, Offset(cx - rInner, cy - rInner), Size(rInner * 2, rInner * 2), style = Stroke(3.5f, cap = StrokeCap.Round))
            drawCircle(
                brush = Brush.radialGradient(listOf(Color.White.copy(alpha = 0.9f), ringColor, ringColor.copy(alpha = 0.15f))),
                radius = size.minDimension * 0.2f * pulse
            )
        }
    }
}

@Composable
private fun AudioWaveformBars(active: Boolean, color: Color) {
    val inf = rememberInfiniteTransition(label = "wave")
    val phase by inf.animateFloat(0f, 6.28f, infiniteRepeatable(tween(900, easing = LinearEasing)), label = "p")
    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.height(22.dp)) {
        for (i in 0 until 7) {
            val factor = if (active) (0.35f + 0.65f * kotlin.math.abs(kotlin.math.sin(phase + i * 0.7f))) else 0.22f
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height((20f * factor).dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (active) color else KrishnaBorder)
            )
        }
    }
}

@Composable
private fun QuickChip(label: String, onClick: () -> Unit) {
    FilterChip(selected = false, onClick = onClick, label = { Text(label, fontSize = 11.sp) })
}

@Composable
private fun StatusBadge(text: String, color: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(text, color = color, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun HealthMetric(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = color, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        Text(label, color = KrishnaMuted, fontSize = 10.sp)
    }
}

private fun statusDisplayText(status: AgentStatus): String = when (status) {
    AgentStatus.IDLE -> "System Ready"
    AgentStatus.LISTENING -> "Listening..."
    AgentStatus.THINKING -> "Processing..."
    AgentStatus.SPEAKING -> "Speaking..."
    AgentStatus.ACTING -> "Executing Action..."
    AgentStatus.WAITING_APPROVAL -> "Waiting for Approval"
    AgentStatus.BLOCKED -> "Blocked by Safety Policy"
    AgentStatus.ERROR -> "Attention Needed"
}

private fun parseSources(json: String): List<WebSource> {
    if (json.isBlank()) return emptyList()
    return runCatching {
        val arr = JSONArray(json)
        buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val url = o.optString("url")
                if (SecurityPolicy.sanitizeWebUrl(url) != null) add(WebSource(o.optString("title", url), url))
            }
        }
    }.getOrDefault(emptyList())
}

private fun loadAppIconBitmap(pm: PackageManager, pkg: String): ImageBitmap? = runCatching {
    val d: Drawable = pm.getApplicationIcon(pkg)
    val bmp = if (d is BitmapDrawable && d.bitmap != null) {
        d.bitmap
    } else {
        val w = d.intrinsicWidth.coerceAtLeast(64).coerceAtMost(128)
        val h = d.intrinsicHeight.coerceAtLeast(64).coerceAtMost(128)
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = AndroidCanvas(b)
        d.setBounds(0, 0, c.width, c.height)
        d.draw(c)
        b
    }
    bmp.asImageBitmap()
}.getOrNull()
