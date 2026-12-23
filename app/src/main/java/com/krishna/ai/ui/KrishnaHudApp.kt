package com.krishna.ai.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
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
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Shop
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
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
import com.krishna.ai.KrishnaApp
import com.krishna.ai.core.AccentTheme
import com.krishna.ai.core.ActionLogEntry
import com.krishna.ai.core.AgentStatus
import com.krishna.ai.core.KrishnaRuntimeState
import com.krishna.ai.core.LogLevel
import com.krishna.ai.core.SafetyMode
import com.krishna.ai.core.SecurityPolicy
import com.krishna.ai.data.SecureSettingsStore
import com.krishna.ai.services.GuardianWatchdogWorker
import com.krishna.ai.services.KrishnaGuardianService
import com.krishna.ai.ui.theme.KrishnaAmber
import com.krishna.ai.ui.theme.KrishnaBg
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

private data class InstalledAppItem(val label: String, val packageName: String)

@Composable
fun KrishnaHudApp(
    app: KrishnaApp,
    onRequestMicAndStartVoice: () -> Unit,
    onRequestRuntimePermissions: () -> Unit,
    onToggleWakeWord: (Boolean) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }

    Scaffold(
        containerColor = KrishnaBg,
        bottomBar = {
            NavigationBar(containerColor = KrishnaSurface) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.Home, contentDescription = "Home") },
                    label = { Text("Home") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.Apps, contentDescription = "Apps") },
                    label = { Text("Apps & Web") }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Default.Shield, contentDescription = "Setup") },
                    label = { Text("Setup") }
                )
                NavigationBarItem(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    icon = { Icon(Icons.Default.Settings, contentDescription = "Settings") },
                    label = { Text("Settings") }
                )
            }
        }
    ) { innerPadding ->
        Crossfade(
            targetState = selectedTab,
            animationSpec = tween(220),
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            label = "tabFade"
        ) { tab ->
            when (tab) {
                0 -> HudTab(app, onRequestMicAndStartVoice, onToggleWakeWord)
                1 -> AppsAndWebTab(app)
                2 -> PermissionsTab(app, onRequestRuntimePermissions, onToggleWakeWord)
                3 -> SettingsTab(app, onToggleWakeWord)
            }
        }
    }
}

@Composable
private fun AnimatedChakraOrb(status: AgentStatus, accent: Color, secondary: Color) {
    val speedMs = when (status) {
        AgentStatus.ACTING -> 1100
        AgentStatus.THINKING -> 1400
        AgentStatus.LISTENING -> 900
        else -> 4200
    }
    val ringColor = when (status) {
        AgentStatus.ACTING -> KrishnaEmerald
        AgentStatus.WAITING_APPROVAL -> KrishnaAmber
        AgentStatus.BLOCKED, AgentStatus.ERROR -> KrishnaCoral
        AgentStatus.LISTENING -> KrishnaEmerald
        else -> accent
    }
    val inf = rememberInfiniteTransition(label = "orb")
    val angle by inf.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(speedMs, easing = LinearEasing)),
        label = "angle"
    )
    val pulse by inf.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.05f,
        animationSpec = infiniteRepeatable(tween(950, easing = LinearEasing), RepeatMode.Reverse),
        label = "pulse"
    )

    Canvas(modifier = Modifier.size(62.dp)) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val outerR = size.minDimension * 0.44f
        drawArc(
            color = ringColor,
            startAngle = angle,
            sweepAngle = 110f,
            useCenter = false,
            topLeft = Offset(cx - outerR, cy - outerR),
            size = Size(outerR * 2, outerR * 2),
            style = Stroke(width = 4.5f, cap = StrokeCap.Round)
        )
        drawArc(
            color = secondary,
            startAngle = angle + 150f,
            sweepAngle = 80f,
            useCenter = false,
            topLeft = Offset(cx - outerR, cy - outerR),
            size = Size(outerR * 2, outerR * 2),
            style = Stroke(width = 3.5f, cap = StrokeCap.Round)
        )
        drawArc(
            color = ringColor.copy(alpha = 0.45f),
            startAngle = angle + 255f,
            sweepAngle = 65f,
            useCenter = false,
            topLeft = Offset(cx - outerR, cy - outerR),
            size = Size(outerR * 2, outerR * 2),
            style = Stroke(width = 3f, cap = StrokeCap.Round)
        )
        val coreR = size.minDimension * 0.23f * pulse
        drawCircle(
            brush = Brush.radialGradient(listOf(Color.White.copy(alpha = 0.85f), ringColor, ringColor.copy(alpha = 0.2f))),
            radius = coreR,
            center = Offset(cx, cy)
        )
    }
}

@Composable
private fun ListeningWaveform(color: Color) {
    val inf = rememberInfiniteTransition(label = "wave")
    val barFactors = List(5) { idx ->
        inf.animateFloat(
            initialValue = 0.25f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(tween(260 + idx * 90, easing = LinearEasing), RepeatMode.Reverse),
            label = "b$idx"
        )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        barFactors.forEach { f ->
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height((18f * f.value).dp)
                    .clip(RoundedCornerShape(99.dp))
                    .background(color)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HudTab(
    app: KrishnaApp,
    onStartVoice: () -> Unit,
    onToggleWakeWord: (Boolean) -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val status by KrishnaRuntimeState.agentStatus.collectAsState()
    val reply by KrishnaRuntimeState.lastReply.collectAsState()
    val lastError by KrishnaRuntimeState.lastError.collectAsState()
    val health by KrishnaRuntimeState.health.collectAsState()
    val guardianOn by KrishnaRuntimeState.guardianRunning.collectAsState()
    val wakeOn by KrishnaRuntimeState.wakeWordRunning.collectAsState()
    val accessOn by KrishnaRuntimeState.accessibilityConnected.collectAsState()
    val logs by KrishnaRuntimeState.logs.collectAsState()
    val notifications by KrishnaRuntimeState.notifications.collectAsState()

    var commandText by remember { mutableStateOf("") }
    var activeMode by remember { mutableStateOf(app.settings.safetyMode) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = KrishnaCard),
                border = BorderStroke(1.dp, if (wakeOn) KrishnaEmerald.copy(alpha = 0.55f) else KrishnaBorder),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        AnimatedChakraOrb(status, primary, secondary)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${app.settings.assistantName} v2.0",
                                color = KrishnaText,
                                fontWeight = FontWeight.Bold,
                                fontSize = 17.sp
                            )
                            Text(
                                text = "${status.name} • " +
                                    (if (guardianOn) "24/7 ON" else "Guardian OFF") +
                                    " • " + (if (accessOn) "Linked" else "No Access"),
                                color = if (guardianOn) KrishnaEmerald else KrishnaAmber,
                                fontSize = 11.sp
                            )
                        }
                        if (status == AgentStatus.LISTENING || status == AgentStatus.ACTING) {
                            ListeningWaveform(primary)
                        }
                        if (status != AgentStatus.IDLE) {
                            IconButton(onClick = { app.orchestrator.emergencyStop() }) {
                                Icon(Icons.Default.Stop, contentDescription = "Stop", tint = KrishnaCoral)
                            }
                        }
                    }

                    if (status == AgentStatus.THINKING) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(99.dp)), color = primary)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (wakeOn) "Sun raha hoon: \"Hey ${app.settings.customWakeWord}\" boliye"
                            else "Hands-free \"Hey ${app.settings.customWakeWord}\" Wake",
                            color = if (wakeOn) KrishnaEmerald else KrishnaMuted,
                            fontSize = 12.sp
                        )
                        Switch(checked = wakeOn, onCheckedChange = onToggleWakeWord)
                    }
                }
            }
        }

        // Friendly dismissible error banner
        item {
            AnimatedVisibility(visible = lastError != null) {
                lastError?.let { err ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = KrishnaCoral.copy(alpha = 0.14f)),
                        border = BorderStroke(1.dp, KrishnaCoral.copy(alpha = 0.5f)),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Row(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Warning, contentDescription = null, tint = KrishnaCoral)
                            Spacer(Modifier.width(8.dp))
                            Text(err, color = KrishnaText, fontSize = 12.sp, modifier = Modifier.weight(1f))
                            IconButton(onClick = { KrishnaRuntimeState.setError(null) }) {
                                Icon(Icons.Default.Close, contentDescription = "Dismiss", tint = KrishnaMuted)
                            }
                        }
                    }
                }
            }
        }

        // Safety Mode selector (all 3 modes)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("SAFETY MODE", color = KrishnaMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SafetyMode.entries.forEach { mode ->
                        FilterChip(
                            selected = activeMode == mode,
                            onClick = {
                                activeMode = mode
                                app.settings.safetyMode = mode
                                KrishnaRuntimeState.addLog("MODE", "Mode -> ${mode.title}")
                            },
                            label = { Text(mode.title, fontSize = 12.sp) }
                        )
                    }
                }
            }
        }

        // Voice + Text Command Center
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = KrishnaCard),
                border = BorderStroke(1.dp, KrishnaBorder),
                shape = RoundedCornerShape(18.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = commandText,
                        onValueChange = { commandText = it },
                        placeholder = { Text("Boliye: Play Store kholo, Chrome search, ya whatsapp...", color = KrishnaMuted) },
                        modifier = Modifier.fillMaxWidth(),
                        maxLines = 3
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onStartVoice,
                            colors = ButtonDefaults.buttonColors(containerColor = primary, contentColor = Color(0xFF03141C)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Speak", fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = {
                                val cmd = commandText.trim()
                                if (cmd.isNotEmpty()) {
                                    app.orchestrator.submitCommand(cmd)
                                    commandText = ""
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = secondary, contentColor = Color(0xFF032018)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Run", fontWeight = FontWeight.Bold)
                        }
                    }

                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            "Play Store kholo",
                            "Chrome kholo",
                            "youtube.com kholo",
                            "Phone check karo",
                            "Camera video record"
                        ).forEach { sample ->
                            OutlinedButton(
                                onClick = { app.orchestrator.submitCommand(sample) },
                                border = BorderStroke(1.dp, KrishnaBorder),
                                shape = RoundedCornerShape(999.dp)
                            ) { Text(sample, fontSize = 11.sp, color = KrishnaText) }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(primary.copy(alpha = 0.09f), RoundedCornerShape(12.dp))
                            .border(1.dp, primary.copy(alpha = 0.28f), RoundedCornerShape(12.dp))
                            .padding(10.dp)
                    ) { Text(reply, color = KrishnaText, fontSize = 13.sp) }
                }
            }
        }

        // Health cards
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("24/7 PHONE HEALTH", color = KrishnaMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                IconButton(onClick = { KrishnaRuntimeState.updateHealth(app.healthMonitor.capture()) }, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = primary, modifier = Modifier.size(16.dp))
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                HealthMetricCard("Battery", "${health.batteryPercent}%", if (health.isCharging) "Charging" else "Battery", !health.isCharging && health.batteryPercent <= app.settings.lowBatteryPercent, Modifier.weight(1f))
                HealthMetricCard("Temp", "${"%.1f".format(health.temperatureCelsius)}°C", if (health.temperatureCelsius >= app.settings.tempAlertCelsius) "High!" else "Normal", health.temperatureCelsius >= app.settings.tempAlertCelsius, Modifier.weight(1f))
                HealthMetricCard("RAM Free", "${"%.1f".format(health.ramFreeMb / 1024f)}G", health.networkStatus, false, Modifier.weight(1f))
            }
        }

        if (notifications.isNotEmpty()) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = KrishnaCard), border = BorderStroke(1.dp, KrishnaBorder), shape = RoundedCornerShape(14.dp)) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("RECENT NOTIFICATIONS (OTP REDACTED)", color = primary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        notifications.take(3).forEach { n ->
                            Text("[${n.appLabel}] ${n.title}: ${n.text}", color = KrishnaText, fontSize = 12.sp, maxLines = 2)
                        }
                    }
                }
            }
        }

        item { Text("LIVE ACTION LOG", color = KrishnaMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp) }
        if (logs.isEmpty()) {
            item { Text("Koi log nahi hai abhi. Upar quick button ya mic try karein!", color = KrishnaMuted, fontSize = 12.sp) }
        } else {
            items(logs.take(25), key = { it.id }) { LogRow(it) }
        }
    }
}

@Composable
private fun AppsAndWebTab(app: KrishnaApp) {
    val context = LocalContext.current
    val primary = MaterialTheme.colorScheme.primary
    var webInput by remember { mutableStateOf("") }
    var playInput by remember { mutableStateOf("") }
    var appFilter by remember { mutableStateOf("") }

    val allApps = remember(context) {
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        runCatching {
            pm.queryIntentActivities(mainIntent, 0)
                .mapNotNull { info ->
                    val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                    if (pkg == context.packageName) return@mapNotNull null
                    InstalledAppItem(label = info.loadLabel(pm).toString(), packageName = pkg)
                }
                .distinctBy { it.packageName }
                .sortedBy { it.label.lowercase() }
        }.getOrDefault(emptyList())
    }

    val filtered = remember(allApps, appFilter) {
        val q = appFilter.trim().lowercase()
        if (q.isEmpty()) allApps else allApps.filter { it.label.lowercase().contains(q) || it.packageName.lowercase().contains(q) }
    }

    LazyColumn(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Card(colors = CardDefaults.cardColors(containerColor = KrishnaCard), border = BorderStroke(1.dp, KrishnaBorder), shape = RoundedCornerShape(16.dp)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Language, contentDescription = null, tint = primary)
                        Text("Chrome & Websites Launcher", color = primary, fontWeight = FontWeight.Bold)
                    }
                    OutlinedTextField(
                        value = webInput,
                        onValueChange = { webInput = it },
                        placeholder = { Text("Website ya search (e.g. youtube.com, cricket score)", color = KrishnaMuted) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = {
                            val input = webInput.trim()
                            if (input.isEmpty()) app.orchestrator.submitCommand("Chrome kholo")
                            else if (input.contains('.') && !input.contains(' ')) app.orchestrator.openWebsite(input)
                            else app.orchestrator.searchWebInChrome(input)
                        }, modifier = Modifier.weight(1f)) { Text("Open in Chrome") }
                        OutlinedButton(onClick = { app.orchestrator.openWebsite("https://www.google.com") }) { Text("Google") }
                    }
                }
            }
        }

        item {
            Card(colors = CardDefaults.cardColors(containerColor = KrishnaCard), border = BorderStroke(1.dp, KrishnaBorder), shape = RoundedCornerShape(16.dp)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Shop, contentDescription = null, tint = KrishnaEmerald)
                        Text("Google Play Store Launcher", color = KrishnaEmerald, fontWeight = FontWeight.Bold)
                    }
                    OutlinedTextField(
                        value = playInput,
                        onValueChange = { playInput = it },
                        placeholder = { Text("App search (e.g. WhatsApp, Telegram, CapCut)", color = KrishnaMuted) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { app.orchestrator.openPlayStore(playInput) }, modifier = Modifier.weight(1f)) {
                            Text(if (playInput.isBlank()) "Open Play Store" else "Search Play Store")
                        }
                    }
                }
            }
        }

        item {
            Text("ALL INSTALLED & SIDELOADED APPS (${allApps.size})", color = KrishnaMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = appFilter,
                onValueChange = { appFilter = it },
                placeholder = { Text("Search any app...", color = KrishnaMuted) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }

        items(filtered, key = { it.packageName }) { item ->
            Card(
                colors = CardDefaults.cardColors(containerColor = KrishnaSurface),
                border = BorderStroke(1.dp, KrishnaBorder),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().clickable {
                    app.orchestrator.submitCommand("open ${item.packageName}")
                }
            ) {
                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(item.label, color = KrishnaText, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Text(item.packageName, color = KrishnaMuted, fontFamily = FontFamily.Monospace, fontSize = 10.sp)
                    }
                    Text("Open", color = primary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun HealthMetricCard(label: String, value: String, sub: String, alert: Boolean, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = if (alert) KrishnaAmber.copy(alpha = 0.14f) else KrishnaCard),
        border = BorderStroke(1.dp, if (alert) KrishnaAmber else KrishnaBorder),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(label, color = KrishnaMuted, fontSize = 11.sp)
            Text(value, color = KrishnaText, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text(sub, color = if (alert) KrishnaAmber else KrishnaEmerald, fontSize = 10.sp)
        }
    }
}

@Composable
private fun LogRow(entry: ActionLogEntry) {
    val formatter = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }
    val tagColor = when (entry.level) {
        LogLevel.OK -> KrishnaEmerald
        LogLevel.WARN -> KrishnaAmber
        LogLevel.BLOCK -> KrishnaCoral
        LogLevel.INFO -> MaterialTheme.colorScheme.primary
    }
    Row(
        modifier = Modifier.fillMaxWidth().background(KrishnaSurface, RoundedCornerShape(10.dp)).padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text(formatter.format(Date(entry.timestampMs)), color = KrishnaMuted, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
        Text(entry.tag, color = tagColor, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 11.sp)
        Text(entry.message, color = KrishnaText, fontSize = 12.sp, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun PermissionsTab(
    app: KrishnaApp,
    onRequestRuntimePermissions: () -> Unit,
    onToggleWakeWord: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val primary = MaterialTheme.colorScheme.primary
    val lifecycleOwner = LocalLifecycleOwner.current
    val accessibilityOn by KrishnaRuntimeState.accessibilityConnected.collectAsState()
    val guardianOn by KrishnaRuntimeState.guardianRunning.collectAsState()
    val wakeOn by KrishnaRuntimeState.wakeWordRunning.collectAsState()

    var refreshTick by remember { mutableIntStateOf(0) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refreshTick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val corePermsGranted = remember(refreshTick, context) {
        val mic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val cam = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        val notif = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else true
        mic && cam && notif
    }
    val notifListenerOn = remember(refreshTick, context) {
        NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
    }
    val batteryIgnored = remember(refreshTick, context) {
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    LazyColumn(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("PHONE SETUP CHECKLIST", color = primary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text("Permissions ON karte hi badges GREEN ho jayenge:", color = KrishnaMuted, fontSize = 12.sp)
                }
                IconButton(onClick = { refreshTick++ }) { Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = primary) }
            }
        }
        item { PermissionCard("1. Mic, Camera & Notifications", "Voice sunne, camera kholne aur alerts dikhane ke liye.", corePermsGranted, if (corePermsGranted) "Granted" else "Grant", onRequestRuntimePermissions) }
        item {
            PermissionCard("2. Accessibility Service", "Sab apps mein click/type control (UPI/banking/Play Billing blocked).", accessibilityOn, if (accessibilityOn) "Active" else "Enable") {
                runCatching { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
            }
        }
        item {
            PermissionCard("3. Notification Listener", "Messages/alerts padhne ke liye (OTP auto-redacted).", notifListenerOn, if (notifListenerOn) "Active" else "Enable") {
                runCatching { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
            }
        }
        item {
            PermissionCard("4. Battery Unrestricted (24/7)", "Android ko background service band karne se rokne ke liye.", batteryIgnored, if (batteryIgnored) "Unrestricted" else "Allow") {
                val i = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}"))
                runCatching { context.startActivity(i) }.onFailure {
                    runCatching { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
                }
            }
        }
        item {
            PermissionCard("5. 24/7 Guardian + Watchdog", "Boot restart + 15-min WorkManager recovery + health alerts.", guardianOn, if (guardianOn) "Stop" else "Start") {
                if (guardianOn) {
                    app.settings.guardianEnabled = false
                    KrishnaGuardianService.stop(context)
                } else {
                    app.settings.guardianEnabled = true
                    GuardianWatchdogWorker.schedule(context)
                    KrishnaGuardianService.start(context)
                }
            }
        }
        item {
            PermissionCard("6. Hands-Free \"Hey ${app.settings.customWakeWord}\" Wake", "Optional lagatar voice wake (extra battery + green mic dot).", wakeOn, if (wakeOn) "Pause" else "Enable") {
                onToggleWakeWord(!wakeOn)
            }
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = primary.copy(alpha = 0.08f)), border = BorderStroke(1.dp, primary.copy(alpha = 0.35f)), shape = RoundedCornerShape(14.dp)) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text("Zero-Battery Voice Launch", color = primary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Spacer(Modifier.height(4.dp))
                    Text("• \"Hey Google, open KRISHNA AI\" boliye ya icon long-press karke Speak tap karein.\n• Quick Settings mein 'KRISHNA AI' tile add karein — kisi bhi app se 1-tap voice!", color = KrishnaText, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun PermissionCard(title: String, desc: String, enabled: Boolean, actionLabel: String, onClick: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = KrishnaCard),
        border = BorderStroke(1.dp, if (enabled) KrishnaEmerald.copy(alpha = 0.5f) else KrishnaBorder),
        shape = RoundedCornerShape(14.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(if (enabled) Icons.Default.CheckCircle else Icons.Default.Warning, contentDescription = null, tint = if (enabled) KrishnaEmerald else KrishnaAmber)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, color = KrishnaText, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Text(desc, color = KrishnaMuted, fontSize = 11.sp)
            }
            Spacer(Modifier.width(8.dp))
            Button(onClick = onClick) { Text(actionLabel, fontSize = 12.sp) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SettingsTab(app: KrishnaApp, onToggleWakeWord: (Boolean) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val primary = MaterialTheme.colorScheme.primary
    val wakeOn by KrishnaRuntimeState.wakeWordRunning.collectAsState()
    val currentTheme by KrishnaRuntimeState.accentTheme.collectAsState()

    var apiKey by remember { mutableStateOf(app.settings.geminiApiKey) }
    var showKey by remember { mutableStateOf(false) }
    var selectedModel by remember { mutableStateOf(app.settings.geminiModel) }
    var assistantName by remember { mutableStateOf(app.settings.assistantName) }
    var wakeWordText by remember { mutableStateOf(app.settings.customWakeWord) }
    var speechRate by remember { mutableFloatStateOf(app.settings.speechRate) }
    var voiceEnabled by remember { mutableStateOf(app.settings.voiceRepliesEnabled) }
    var bootStart by remember { mutableStateOf(app.settings.autoStartOnBoot) }
    var proactiveAlerts by remember { mutableStateOf(app.settings.proactiveAlertsEnabled) }
    var trustedSet by remember { mutableStateOf(app.settings.trustedPackages) }
    var appFilter by remember { mutableStateOf("") }
    var savedMsg by remember { mutableStateOf("") }
    var testing by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<Pair<Boolean, String>?>(null) }

    val installedApps = remember(context) {
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        runCatching {
            pm.queryIntentActivities(mainIntent, 0)
                .mapNotNull { info ->
                    val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                    if (pkg == context.packageName || SecurityPolicy.isPackageBlocked(pkg)) return@mapNotNull null
                    InstalledAppItem(label = info.loadLabel(pm).toString(), packageName = pkg)
                }
                .distinctBy { it.packageName }
                .sortedBy { it.label.lowercase() }
        }.getOrDefault(emptyList())
    }
    val filteredApps = remember(installedApps, appFilter) {
        val q = appFilter.trim().lowercase()
        if (q.isEmpty()) installedApps else installedApps.filter { it.label.lowercase().contains(q) || it.packageName.lowercase().contains(q) }
    }

    LazyColumn(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Customization card
        item {
            Card(colors = CardDefaults.cardColors(containerColor = KrishnaCard), border = BorderStroke(1.dp, KrishnaBorder), shape = RoundedCornerShape(16.dp)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Customize KRISHNA AI", color = primary, fontWeight = FontWeight.Bold)
                    Text("Theme Accent:", color = KrishnaMuted, fontSize = 12.sp)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        AccentTheme.entries.forEach { t ->
                            FilterChip(
                                selected = currentTheme == t,
                                onClick = {
                                    app.settings.accentTheme = t
                                    KrishnaRuntimeState.setAccentTheme(t)
                                },
                                label = { Text(t.label, fontSize = 12.sp) }
                            )
                        }
                    }
                    OutlinedTextField(value = assistantName, onValueChange = { assistantName = it }, label = { Text("Assistant Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = wakeWordText, onValueChange = { wakeWordText = it }, label = { Text("Custom Wake Word (e.g. krishna)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Text("Voice Speed: ${"%.2f".format(speechRate)}x", color = KrishnaMuted, fontSize = 12.sp)
                    Slider(value = speechRate, onValueChange = { speechRate = it; app.settings.speechRate = it; app.voiceEngine.speechRate = it }, valueRange = 0.8f..1.4f)
                    Button(onClick = {
                        app.settings.assistantName = assistantName
                        app.settings.customWakeWord = wakeWordText
                        savedMsg = "Customization saved!"
                    }) { Text("Save Customization") }
                }
            }
        }

        // Gemini AI card
        item {
            Card(colors = CardDefaults.cardColors(containerColor = KrishnaCard), border = BorderStroke(1.dp, KrishnaBorder), shape = RoundedCornerShape(16.dp)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Google AI / Gemini Brain", color = primary, fontWeight = FontWeight.Bold)
                    Text(
                        if (app.settings.usingEncryptedStorage) "Key encrypted locally (AES-256)."
                        else "Private app storage used.",
                        color = KrishnaMuted, fontSize = 11.sp
                    )
                    OutlinedTextField(
                        value = apiKey, onValueChange = { apiKey = it }, label = { Text("Gemini API Key") },
                        visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                        singleLine = true, modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { showKey = !showKey }) { Text(if (showKey) "Hide" else "Show") }
                        Button(onClick = { app.settings.geminiApiKey = apiKey; savedMsg = "API Key saved!" }) { Text("Save Key") }
                        OutlinedButton(enabled = !testing, onClick = {
                            app.settings.geminiApiKey = apiKey
                            testing = true; testResult = null
                            scope.launch {
                                testResult = app.geminiClient.testConnection(apiKey, selectedModel)
                                testing = false
                            }
                        }) { Text(if (testing) "..." else "Test") }
                    }
                    if (testing) LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = primary)
                    testResult?.let { (ok, msg) -> Text(msg, color = if (ok) KrishnaEmerald else KrishnaCoral, fontSize = 12.sp) }

                    SecureSettingsStore.AVAILABLE_MODELS.forEach { (modelId, label) ->
                        Row(
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                                .background(if (selectedModel == modelId) primary.copy(alpha = 0.14f) else KrishnaSurface)
                                .clickable { selectedModel = modelId; app.settings.geminiModel = modelId }
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(modelId, color = KrishnaText, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                                Text(label, color = KrishnaMuted, fontSize = 11.sp)
                            }
                            if (selectedModel == modelId) Icon(Icons.Default.CheckCircle, contentDescription = null, tint = primary)
                        }
                    }
                    if (savedMsg.isNotEmpty()) Text(savedMsg, color = KrishnaEmerald, fontSize = 12.sp)
                }
            }
        }

        // Voice & 24/7 behavior
        item {
            Card(colors = CardDefaults.cardColors(containerColor = KrishnaCard), border = BorderStroke(1.dp, KrishnaBorder), shape = RoundedCornerShape(16.dp)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Voice & 24/7 Behavior", color = primary, fontWeight = FontWeight.Bold)
                    ToggleRow("Hands-Free Wake Word (extra battery)", wakeOn) { onToggleWakeWord(it) }
                    ToggleRow("Hinglish Voice Replies (TTS)", voiceEnabled) { voiceEnabled = it; app.settings.voiceRepliesEnabled = it }
                    ToggleRow("Auto-Start after Restart", bootStart) { bootStart = it; app.settings.autoStartOnBoot = it }
                    ToggleRow("Proactive Heat & Battery Alerts", proactiveAlerts) { proactiveAlerts = it; app.settings.proactiveAlertsEnabled = it }
                    OutlinedButton(onClick = {
                        app.voiceEngine.speechRate = speechRate
                        app.voiceEngine.speak("Namaste Sir! Main ${app.settings.assistantName} hoon, sab systems online hain.")
                    }) {
                        Icon(Icons.Default.Build, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Test Voice")
                    }
                }
            }
        }

        // Trusted apps linker
        item {
            Card(colors = CardDefaults.cardColors(containerColor = KrishnaCard), border = BorderStroke(1.dp, KrishnaBorder), shape = RoundedCornerShape(16.dp)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Trusted Apps (${installedApps.size})", color = primary, fontWeight = FontWeight.Bold)
                    Text("Auto-Execute mode ke liye apps toggle karein:", color = KrishnaMuted, fontSize = 11.sp)
                    OutlinedTextField(value = appFilter, onValueChange = { appFilter = it }, placeholder = { Text("Search apps...", color = KrishnaMuted) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    filteredApps.take(40).forEach { item ->
                        val enabled = trustedSet.contains(item.packageName)
                        ToggleRow("${item.label} (${item.packageName})", enabled) { on ->
                            val next = trustedSet.toMutableSet().apply { if (on) add(item.packageName) else remove(item.packageName) }
                            trustedSet = next; app.settings.trustedPackages = next
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = KrishnaText, fontSize = 12.sp, modifier = Modifier.weight(1f).padding(end = 8.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
