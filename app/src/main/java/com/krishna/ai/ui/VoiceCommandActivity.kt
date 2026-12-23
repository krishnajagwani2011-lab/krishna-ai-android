package com.krishna.ai.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.krishna.ai.KrishnaApp
import com.krishna.ai.core.AgentStatus
import com.krishna.ai.core.KrishnaRuntimeState
import com.krishna.ai.core.LogLevel
import com.krishna.ai.ui.theme.KrishnaBorder
import com.krishna.ai.ui.theme.KrishnaCard
import com.krishna.ai.ui.theme.KrishnaMuted
import com.krishna.ai.ui.theme.KrishnaText
import com.krishna.ai.ui.theme.KrishnaTheme

class VoiceCommandActivity : ComponentActivity() {

    private lateinit var app: KrishnaApp
    private val statusLabel = mutableStateOf("Sun raha hoon Sir... Command boliye")
    private val listeningState = mutableStateOf(false)

    private val micPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) beginListening()
        else statusLabel.value = "Mic permission required. Main app se grant kijiye."
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        app = application as KrishnaApp

        setContent {
            KrishnaTheme {
                val primary = MaterialTheme.colorScheme.primary
                val pulseTransition = rememberInfiniteTransition(label = "voicePulse")
                val scale by pulseTransition.animateFloat(
                    initialValue = 1f,
                    targetValue = if (listeningState.value) 1.16f else 1.03f,
                    animationSpec = infiniteRepeatable(tween(800, easing = LinearEasing), RepeatMode.Reverse),
                    label = "micScale"
                )

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xA402060E))
                        .padding(22.dp),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = KrishnaCard),
                        border = BorderStroke(1.dp, primary),
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .scale(scale)
                                    .clip(CircleShape)
                                    .border(2.dp, primary, CircleShape)
                                    .background(Brush.radialGradient(listOf(primary.copy(alpha = 0.65f), KrishnaCard))),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Mic, contentDescription = "Listening", tint = Color.White, modifier = Modifier.size(32.dp))
                            }
                            Spacer(Modifier.height(14.dp))
                            Text(
                                text = "${app.settings.assistantName.uppercase()} VOICE",
                                color = primary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                letterSpacing = 1.sp
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(statusLabel.value, color = KrishnaText, fontSize = 14.sp)
                            Spacer(Modifier.height(16.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        app.voiceEngine.stopListening()
                                        finish()
                                    },
                                    border = BorderStroke(1.dp, KrishnaBorder),
                                    modifier = Modifier.weight(1f)
                                ) { Text("Close", color = KrishnaMuted) }
                                Button(
                                    onClick = { ensureMicAndListen() },
                                    colors = ButtonDefaults.buttonColors(containerColor = primary, contentColor = Color(0xFF03141C)),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(if (listeningState.value) "Listening..." else "Speak Again", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
        ensureMicAndListen()
    }

    private fun ensureMicAndListen() {
        val granted = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (granted) beginListening() else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    private fun beginListening() {
        KrishnaRuntimeState.setForegroundVoiceActive(true)
        listeningState.value = true
        statusLabel.value = "Sun raha hoon Sir... Command boliye"
        KrishnaRuntimeState.setStatus(AgentStatus.LISTENING)
        app.voiceEngine.startListening(
            onResult = { transcript ->
                KrishnaRuntimeState.setForegroundVoiceActive(false)
                listeningState.value = false
                statusLabel.value = "\"$transcript\""
                app.orchestrator.submitCommand(transcript)
                finish()
            },
            onError = { err ->
                KrishnaRuntimeState.setForegroundVoiceActive(false)
                listeningState.value = false
                statusLabel.value = err
                KrishnaRuntimeState.setStatus(AgentStatus.IDLE)
                KrishnaRuntimeState.addLog("MIC", err, LogLevel.WARN)
            }
        )
    }

    override fun onDestroy() {
        KrishnaRuntimeState.setForegroundVoiceActive(false)
        app.voiceEngine.stopListening()
        super.onDestroy()
    }
}
