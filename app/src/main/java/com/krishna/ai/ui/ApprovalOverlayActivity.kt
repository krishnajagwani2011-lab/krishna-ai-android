package com.krishna.ai.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.krishna.ai.KrishnaApp
import com.krishna.ai.core.KrishnaRuntimeState
import com.krishna.ai.ui.theme.KrishnaBg
import com.krishna.ai.ui.theme.KrishnaBorder
import com.krishna.ai.ui.theme.KrishnaCard
import com.krishna.ai.ui.theme.KrishnaEmerald
import com.krishna.ai.ui.theme.KrishnaMuted
import com.krishna.ai.ui.theme.KrishnaText
import com.krishna.ai.ui.theme.KrishnaTheme

class ApprovalOverlayActivity : ComponentActivity() {

    private lateinit var app: KrishnaApp
    private val voiceHint = mutableStateOf("Tap buttons ya Mic se \"Haan / Bhej do\" ya \"Cancel\" boliye")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        app = application as KrishnaApp

        setContent {
            KrishnaTheme {
                val primary = MaterialTheme.colorScheme.primary
                val pending by KrishnaRuntimeState.pendingApproval.collectAsState()
                val current = pending
                if (current == null) {
                    finish()
                    return@KrishnaTheme
                }

                Box(
                    modifier = Modifier.fillMaxSize().background(Color(0xB802060E)).padding(20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = KrishnaCard),
                        border = BorderStroke(1.dp, primary),
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(20.dp)) {
                            Text(current.title, color = KrishnaText, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(8.dp))
                            Text(current.description, color = KrishnaMuted, fontSize = 14.sp)
                            Spacer(Modifier.height(12.dp))
                            Box(
                                modifier = Modifier.fillMaxWidth().background(KrishnaBg, RoundedCornerShape(12.dp)).padding(12.dp)
                            ) {
                                Text(current.detail, color = primary, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                            }
                            Spacer(Modifier.height(10.dp))
                            Text(voiceHint.value, color = KrishnaMuted, fontSize = 11.sp)
                            Spacer(Modifier.height(16.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(onClick = { listenForApprovalVoice() }, border = BorderStroke(1.dp, primary)) {
                                    Icon(Icons.Default.Mic, contentDescription = "Voice", tint = primary, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Voice", color = primary, fontSize = 12.sp)
                                }
                                Spacer(Modifier.weight(1f))
                                OutlinedButton(
                                    onClick = { KrishnaRuntimeState.resolveApproval(false); finish() },
                                    border = BorderStroke(1.dp, KrishnaBorder)
                                ) { Text("Cancel", color = KrishnaText) }
                                Button(
                                    onClick = { KrishnaRuntimeState.resolveApproval(true); finish() },
                                    colors = ButtonDefaults.buttonColors(containerColor = KrishnaEmerald, contentColor = Color(0xFF032018))
                                ) { Text("Approve", fontWeight = FontWeight.Bold) }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun listenForApprovalVoice() {
        val granted = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            voiceHint.value = "Mic permission nahi hai — buttons se confirm kijiye."
            return
        }
        voiceHint.value = "Sun raha hoon: \"Haan / Bhej do\" ya \"Cancel\" boliye..."
        app.voiceEngine.startListening(
            onResult = { phrase ->
                val lower = phrase.lowercase()
                val approved = listOf("haan", "han", "yes", "ok", "okay", "approve", "bhej", "kar do", "upload", "post", "send", "go")
                    .any { lower.contains(it) }
                val rejected = listOf("nahi", "nahin", "no", "cancel", "stop", "ruk", "mat", "reject")
                    .any { lower.contains(it) }
                when {
                    rejected -> { KrishnaRuntimeState.resolveApproval(false); finish() }
                    approved -> { KrishnaRuntimeState.resolveApproval(true); finish() }
                    else -> voiceHint.value = "Samajh nahi aaya (\"$phrase\"). \"Haan\" ya \"Cancel\" boliye."
                }
            },
            onError = { voiceHint.value = it }
        )
    }

    override fun onDestroy() {
        app.voiceEngine.stopListening()
        if (isFinishing && KrishnaRuntimeState.pendingApproval.value != null) {
            KrishnaRuntimeState.resolveApproval(false)
        }
        super.onDestroy()
    }

    companion object {
        fun launch(context: Context) {
            context.startActivity(
                Intent(context, ApprovalOverlayActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            )
        }
    }
}
