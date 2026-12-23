package com.krishna.ai.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import com.krishna.ai.core.KrishnaRuntimeState

val KrishnaBg = Color(0xFF050911)
val KrishnaSurface = Color(0xFF0B1320)
val KrishnaCard = Color(0xFF101C2E)
val KrishnaBorder = Color(0xFF213650)
val KrishnaCyan = Color(0xFF22D3EE)
val KrishnaGold = Color(0xFFF59E0B)
val KrishnaEmerald = Color(0xFF10B981)
val KrishnaAmber = Color(0xFFF59E0B)
val KrishnaCoral = Color(0xFFF43F5E)
val KrishnaText = Color(0xFFEEF6FF)
val KrishnaMuted = Color(0xFF93A8C0)

@Composable
fun KrishnaTheme(content: @Composable () -> Unit) {
    val accent by KrishnaRuntimeState.accentTheme.collectAsState()
    val scheme = darkColorScheme(
        primary = Color(accent.primaryHex),
        onPrimary = Color(0xFF03141C),
        secondary = Color(accent.secondaryHex),
        onSecondary = Color(0xFF031E18),
        tertiary = KrishnaGold,
        background = KrishnaBg,
        onBackground = KrishnaText,
        surface = KrishnaSurface,
        onSurface = KrishnaText,
        surfaceVariant = KrishnaCard,
        onSurfaceVariant = KrishnaMuted,
        error = KrishnaCoral,
        outline = KrishnaBorder
    )
    MaterialTheme(colorScheme = scheme, content = content)
}
