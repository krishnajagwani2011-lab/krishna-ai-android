package com.krishna.ai.ui

import android.graphics.SurfaceTexture
import android.view.TextureView
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ScreenShare
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.StopScreenShare
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.krishna.ai.KrishnaApp
import com.krishna.ai.core.KrishnaRuntimeState
import com.krishna.ai.live.LiveConnState
import com.krishna.ai.mummy.FamilyMood
import com.krishna.ai.ui.theme.KrishnaAmber
import com.krishna.ai.ui.theme.KrishnaBorder
import com.krishna.ai.ui.theme.KrishnaCard
import com.krishna.ai.ui.theme.KrishnaCoral
import com.krishna.ai.ui.theme.KrishnaEmerald
import com.krishna.ai.ui.theme.KrishnaMuted
import com.krishna.ai.ui.theme.KrishnaSurface
import com.krishna.ai.ui.theme.KrishnaText

/**
 * Dedicated Real-Time Gemini Live (`gemini-3.8-live`) interface:
 * - Bidirectional streaming 16 kHz / 24 kHz PCM voice via WebSocket (with barge-in interruption)
 * - Live Camera2 preview + <= 1 FPS JPEG streaming
 * - Android MediaProjection Screen Sharing (explicit consent + persistent notification)
 * - Honest live badges, timer, frame counter, transcripts, and text fallback.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LiveModeTab(
    app: KrishnaApp,
    onSelectFamilyMood: (FamilyMood) -> Unit,
    onStartLiveVoice: () -> Unit,
    onStartLiveCamera: () -> Unit,
    onStartScreenShare: () -> Unit,
    onStopScreenShare: () -> Unit,
    onOpenAiStudio: () -> Unit,
    onOpenAiSettings: () -> Unit
) {
    val live = app.liveSession
    val connState by live.connState.collectAsState()
    val micMuted by live.micMuted.collectAsState()
    val camActive by live.cameraActive.collectAsState()
    val screenActive by live.screenActive.collectAsState()
    val micLevel by live.micLevel.collectAsState()
    val elapsedSec by live.elapsedSec.collectAsState()
    val framesSent by live.framesSent.collectAsState()
    val errorText by live.errorText.collectAsState()
    val transcripts by live.transcripts.collectAsState()
    val activeProfile by KrishnaRuntimeState.activeFamilyMood.collectAsState()
    var textFallback by remember { mutableStateOf("") }

    val accent = Color(activeProfile.accentHex)
    val needsKey = app.settings.geminiApiKey.isBlank() && app.settings.backendUrl.isBlank()
    val isLive = connState == LiveConnState.LIVE || connState == LiveConnState.SPEAKING

    DisposableEffect(Unit) {
        onDispose {
            // Stop camera preview cleanly if user switches away from Live screen
            if (camActive) live.stopCamera()
            live.attachCameraTexture(null)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("KRISHNA LIVE • ${connState.label}", color = if (isLive) KrishnaEmerald else accent, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text(formatDuration(elapsedSec), color = KrishnaMuted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        item {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                FamilyMood.entries.forEach { mood ->
                    FilterChip(
                        selected = activeProfile == mood,
                        onClick = { onSelectFamilyMood(mood) },
                        label = { Text(mood.label, fontSize = 10.sp) }
                    )
                }
            }
            Text("Voice: ${activeProfile.liveVoiceName} • Profile-isolated memory (${activeProfile.name})", color = KrishnaMuted, fontSize = 10.sp)
        }

        if (needsKey) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = KrishnaSurface), border = BorderStroke(1.dp, KrishnaAmber)) {
                    Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Live API Setup Needed", color = KrishnaAmber, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        Text("Live streaming uses Gemini Live (`gemini-3.8-live`) via your Backend ephemeral token or local encrypted API key.", color = KrishnaMuted, fontSize = 11.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = onOpenAiStudio, modifier = Modifier.weight(1f)) {
                                Text("Get Key (AI Studio)", fontSize = 11.sp)
                            }
                            OutlinedButton(onClick = onOpenAiSettings, modifier = Modifier.weight(1f)) {
                                Text("Settings", fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }

        errorText?.let { err ->
            item {
                Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF2B111B)), border = BorderStroke(1.dp, KrishnaCoral)) {
                    Text(err, color = KrishnaText, fontSize = 11.sp, modifier = Modifier.fillMaxWidth().padding(10.dp))
                }
            }
        }

        item {
            LiveEnergyCore(connState = connState, accent = accent, micLevel = micLevel)
            Spacer(Modifier.height(6.dp))
            LiveRmsWaveform(level = micLevel, active = isLive, color = accent)
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                LivePill("MIC: ${if (!isLive) "Off" else if (micMuted) "Muted" else "ON"}", if (isLive && !micMuted) KrishnaEmerald else KrishnaMuted)
                LivePill("CAM: ${if (camActive) "ON (<=1fps)" else "Off"}", if (camActive) KrishnaEmerald else KrishnaMuted)
                LivePill("SCREEN: ${if (screenActive) "LIVE (<=1fps)" else "Off"}", if (screenActive) KrishnaAmber else KrishnaMuted)
                if (framesSent > 0) LivePill("Frames: $framesSent", accent)
            }
        }

        // Camera2 live preview shown cleanly whenever Camera is toggled ON
        if (camActive) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.Black),
                    border = BorderStroke(1.dp, accent),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().height(210.dp)
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        AndroidView(
                            factory = { ctx ->
                                TextureView(ctx).apply {
                                    surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                                        override fun onSurfaceTextureAvailable(surface: SurfaceTexture, w: Int, h: Int) {
                                            live.attachCameraTexture(surface)
                                        }
                                        override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, w: Int, h: Int) {}
                                        override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
                                            live.attachCameraTexture(null)
                                            return true
                                        }
                                        override fun onSurfaceTextureUpdated(surface: SurfaceTexture) {}
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                        IconButton(
                            onClick = { live.flipCamera() },
                            modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).background(Color(0x99050911), RoundedCornerShape(50))
                        ) {
                            Icon(Icons.Default.Cameraswitch, contentDescription = "Flip Camera", tint = Color.White)
                        }
                    }
                }
            }
        }

        item {
            // 3 Primary Live Controls: LIVE VOICE, LIVE CAMERA, SHARE SCREEN
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onStartLiveVoice,
                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color(0xFF03141C)),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.GraphicEq, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("LIVE VOICE", fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
                Button(
                    onClick = { if (camActive) live.stopCamera() else onStartLiveCamera() },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (camActive) KrishnaEmerald else KrishnaCard,
                        contentColor = if (camActive) Color(0xFF03141C) else KrishnaText
                    ),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(if (camActive) Icons.Default.VideocamOff else Icons.Default.Videocam, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (camActive) "STOP CAM" else "CAMERA", fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
                Button(
                    onClick = { if (screenActive) onStopScreenShare() else onStartScreenShare() },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (screenActive) KrishnaAmber else KrishnaCard,
                        contentColor = if (screenActive) Color(0xFF03141C) else KrishnaText
                    ),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(if (screenActive) Icons.AutoMirrored.Filled.StopScreenShare else Icons.AutoMirrored.Filled.ScreenShare, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (screenActive) "STOP SCR" else "SCREEN", fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        }

        if (isLive) {
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { live.toggleMicMute() }, modifier = Modifier.weight(1f)) {
                        Icon(if (micMuted) Icons.Default.MicOff else Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (micMuted) "Unmute" else "Mute", fontSize = 11.sp)
                    }
                    OutlinedButton(onClick = { live.interruptAi() }, modifier = Modifier.weight(1f)) {
                        Text("Interrupt AI", fontSize = 11.sp, color = KrishnaAmber)
                    }
                    Button(
                        onClick = { live.endSession() },
                        colors = ButtonDefaults.buttonColors(containerColor = KrishnaCoral, contentColor = Color.White),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.CallEnd, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("End", fontSize = 11.sp)
                    }
                }
            }
        }

        item {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = textFallback,
                    onValueChange = { textFallback = it },
                    placeholder = { Text("Text fallback in live session...", fontSize = 12.sp) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = {
                    if (textFallback.isNotBlank()) {
                        live.sendLiveText(textFallback)
                        textFallback = ""
                    }
                }) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send live text", tint = accent)
                }
            }
        }

        items(transcripts.takeLast(12)) { item ->
            Card(
                colors = CardDefaults.cardColors(containerColor = if (item.role == "You") accent.copy(alpha = 0.16f) else KrishnaCard),
                border = BorderStroke(1.dp, KrishnaBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text(item.role, color = if (item.role == "You") accent else KrishnaEmerald, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Text(item.text, color = KrishnaText, fontSize = 12.sp)
                }
            }
        }

        item {
            Text(
                "Transparency: Visual frames (Camera & Screen Share) stream as JPEG images at <= 1 FPS matching Gemini Live API specs. Screen Share strictly uses Android MediaProjection consent with a persistent Stop notification.",
                color = KrishnaMuted,
                fontSize = 10.sp
            )
        }
    }
}

@Composable
private fun LiveEnergyCore(connState: LiveConnState, accent: Color, micLevel: Float) {
    val inf = rememberInfiniteTransition(label = "liveOrb")
    val rot by inf.animateFloat(0f, 360f, infiniteRepeatable(tween(2200, easing = LinearEasing)), label = "r")
    val pulse by inf.animateFloat(0.88f, 1.06f, infiniteRepeatable(tween(800, easing = LinearEasing), RepeatMode.Reverse), label = "p")
    val ring = when (connState) {
        LiveConnState.SPEAKING -> KrishnaEmerald
        LiveConnState.CONNECTING -> KrishnaAmber
        LiveConnState.ERROR -> KrishnaCoral
        else -> accent
    }
    val boost = (1f + micLevel * 0.25f) * pulse
    Canvas(modifier = Modifier.size(132.dp)) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val r = size.minDimension * 0.44f
        drawCircle(Brush.radialGradient(listOf(ring.copy(alpha = 0.28f), Color.Transparent)), radius = r * 1.15f)
        drawArc(ring, rot, 130f, false, Offset(cx - r, cy - r), Size(r * 2, r * 2), style = Stroke(6f, cap = StrokeCap.Round))
        drawArc(accent.copy(alpha = 0.55f), -rot * 1.4f, 100f, false, Offset(cx - r * 0.8f, cy - r * 0.8f), Size(r * 1.6f, r * 1.6f), style = Stroke(4f, cap = StrokeCap.Round))
        drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.9f), ring, ring.copy(alpha = 0.1f))), radius = size.minDimension * 0.18f * boost)
    }
}

@Composable
private fun LiveRmsWaveform(level: Float, active: Boolean, color: Color) {
    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.height(26.dp)) {
        val weights = listOf(0.45f, 0.72f, 0.95f, 1.0f, 0.85f, 0.65f, 0.40f)
        weights.forEach { w ->
            val h = if (active) (5f + 20f * (level * w).coerceIn(0f, 1f)) else 4f
            Box(modifier = Modifier.width(5.dp).height(h.dp).clip(RoundedCornerShape(4.dp)).background(if (active) color else KrishnaBorder))
        }
    }
}

@Composable
private fun LivePill(text: String, color: Color) {
    Box(modifier = Modifier.clip(RoundedCornerShape(50)).background(color.copy(alpha = 0.14f)).padding(horizontal = 9.dp, vertical = 3.dp)) {
        Text(text, color = color, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
    }
}

private fun formatDuration(totalSec: Long): String {
    val m = totalSec / 60
    val s = totalSec % 60
    return "%02d:%02d".format(m, s)
}
