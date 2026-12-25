package com.krishna.ai.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.krishna.ai.ui.theme.KrishnaCoral
import com.krishna.ai.ui.theme.KrishnaMuted
import com.krishna.ai.ui.theme.KrishnaText

/**
 * Mandatory Google ID Login Gate shown on launch before unlocking the KRISHNA AI dashboard.
 */
@Composable
fun GoogleSignInGate(
    assistantName: String,
    loading: Boolean,
    errorText: String?,
    configured: Boolean,
    onSignInClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF05060A))
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            KrishnaOrb3D(
                orbState = if (loading) OrbVisualState.THINKING else OrbVisualState.IDLE,
                size = 210.dp
            )
            Text(
                text = assistantName.uppercase(),
                color = Color(0xFF00E5FF),
                fontSize = 26.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 3.sp
            )
            Text(
                text = "Personal AI Friend • Cloud Sync • Live Voice",
                color = KrishnaMuted,
                fontSize = 12.sp,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(6.dp))
            if (!errorText.isNullOrBlank()) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF2B111B)),
                    border = BorderStroke(1.dp, KrishnaCoral),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = errorText,
                        color = KrishnaText,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
            if (!configured) {
                Text(
                    text = "Firebase config (google-services.json) missing in this build.",
                    color = KrishnaCoral,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center
                )
            }
            Button(
                onClick = onSignInClick,
                enabled = !loading && configured,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF00E5FF),
                    contentColor = Color(0xFF03141C)
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                if (loading) {
                    CircularProgressIndicator(
                        color = Color(0xFF03141C),
                        strokeWidth = 2.dp,
                        modifier = Modifier.padding(end = 8.dp)
                    )
                }
                Text(
                    text = if (loading) "Signing in..." else "Sign in with Google",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = "Sign in required to unlock dashboard.\nYour memories & notes sync privately under your Google account in Firestore.",
                color = KrishnaMuted,
                fontSize = 11.sp,
                textAlign = TextAlign.Center
            )
        }
    }
}
