package com.krishna.ai.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.krishna.ai.core.AgentStatus
import com.krishna.ai.live.LiveConnState
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

enum class OrbVisualState(val label: String, val defaultColor: Color, val rotationMs: Int, val pulseMs: Int) {
    IDLE("Tap or say Hey Krishna", Color(0xFF00E5FF), 14000, 1400),
    LISTENING("Listening...", Color(0xFF00B0FF), 8000, 1000),
    THINKING("Thinking...", Color(0xFF7C4DFF), 3500, 600),
    EXECUTING("Executing...", Color(0xFF00E676), 5000, 900),
    SPEAKING("Speaking...", Color(0xFF22D3EE), 5000, 800),
    ATTENTION("Needs Confirmation", Color(0xFFF59E0B), 9000, 1200),
    ERROR("Attention Needed", Color(0xFFFB7185), 11000, 1100)
}

private data class SpherePoint3D(val x: Float, val y: Float, val z: Float)

fun AgentStatus.toOrbVisualState(): OrbVisualState = when (this) {
    AgentStatus.IDLE -> OrbVisualState.IDLE
    AgentStatus.LISTENING -> OrbVisualState.LISTENING
    AgentStatus.THINKING -> OrbVisualState.THINKING
    AgentStatus.ACTING -> OrbVisualState.EXECUTING
    AgentStatus.SPEAKING -> OrbVisualState.SPEAKING
    AgentStatus.WAITING_APPROVAL -> OrbVisualState.ATTENTION
    AgentStatus.BLOCKED, AgentStatus.ERROR -> OrbVisualState.ERROR
}

fun LiveConnState.toOrbVisualState(): OrbVisualState = when (this) {
    LiveConnState.IDLE -> OrbVisualState.IDLE
    LiveConnState.CONNECTING -> OrbVisualState.THINKING
    LiveConnState.LIVE -> OrbVisualState.LISTENING
    LiveConnState.SPEAKING -> OrbVisualState.SPEAKING
    LiveConnState.ERROR -> OrbVisualState.ERROR
}

/**
 * 3D Fibonacci-sphere particle orb shared by Core and Live tabs.
 * Pure Jetpack Compose Canvas + depth-sorted golden-ratio sphere (no external 3D libs).
 */
@Composable
fun KrishnaOrb3D(
    orbState: OrbVisualState,
    modifier: Modifier = Modifier,
    size: Dp = 192.dp,
    accentOverride: Color? = null,
    micLevel: Float = 0f,
    onClick: (() -> Unit)? = null
) {
    val coreColor = if (orbState == OrbVisualState.IDLE && accentOverride != null) {
        accentOverride
    } else {
        orbState.defaultColor
    }

    val points = remember {
        val count = 260
        val goldenRatio = (1.0 + sqrt(5.0)) / 2.0
        List(count) { i ->
            val theta = 2.0 * PI * i / goldenRatio
            val phi = acos(1.0 - 2.0 * (i + 0.5) / count)
            SpherePoint3D(
                x = (sin(phi) * cos(theta)).toFloat(),
                y = (sin(phi) * sin(theta)).toFloat(),
                z = cos(phi).toFloat()
            )
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "krishna_orb3d")
    val angleY by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(orbState.rotationMs, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orbAngleY"
    )
    val angleX by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(orbState.rotationMs * 2, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orbAngleX"
    )
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.07f,
        animationSpec = infiniteRepeatable(
            animation = tween(orbState.pulseMs, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orbPulse"
    )

    val boxModifier = modifier
        .size(size)
        .clip(CircleShape)
        .semantics { contentDescription = orbState.label }
        .let { if (onClick != null) it.clickable(onClick = onClick) else it }

    Box(modifier = boxModifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = this.size.width / 2f
            val cy = this.size.height / 2f
            val rmsBoost = 1f + micLevel.coerceIn(0f, 1f) * 0.14f
            val baseRadius = (this.size.minDimension / 2.7f) * pulse * rmsBoost

            // Soft radial outer halo
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        coreColor.copy(alpha = 0.28f),
                        coreColor.copy(alpha = 0.06f),
                        Color.Transparent
                    ),
                    center = Offset(cx, cy),
                    radius = baseRadius * 1.45f
                ),
                radius = baseRadius * 1.45f,
                center = Offset(cx, cy)
            )

            val cosY = cos(angleY)
            val sinY = sin(angleY)
            val cosX = cos(angleX)
            val sinX = sin(angleX)

            val projected = points.map { p ->
                val x1 = p.x * cosY - p.z * sinY
                val z1 = p.x * sinY + p.z * cosY
                val y2 = p.y * cosX - z1 * sinX
                val z2 = p.y * sinX + z1 * cosX

                val perspective = 2.6f / (2.6f - z2)
                Triple(
                    cx + x1 * baseRadius * perspective,
                    cy + y2 * baseRadius * perspective,
                    z2
                )
            }.sortedBy { it.third }

            for ((sx, sy, z) in projected) {
                val depth = ((z + 1f) / 2f).coerceIn(0f, 1f)
                val dotRadius = 1.6f + depth * 3.4f
                val alpha = 0.14f + depth * 0.86f
                drawCircle(
                    color = coreColor.copy(alpha = alpha),
                    radius = dotRadius,
                    center = Offset(sx, sy)
                )
            }

            // Crisp plasma center glint
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.45f),
                        coreColor.copy(alpha = 0.16f),
                        Color.Transparent
                    ),
                    center = Offset(cx, cy),
                    radius = baseRadius * 0.36f
                ),
                radius = baseRadius * 0.36f,
                center = Offset(cx, cy)
            )
        }
    }
}
