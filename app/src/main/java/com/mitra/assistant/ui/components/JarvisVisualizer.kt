package com.mitra.assistant.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mitra.assistant.data.AssistantPhase
import com.mitra.assistant.ui.theme.MitraColors
import kotlin.math.abs
import kotlin.math.sin

/**
 * Animated circular JARVIS arc-reactor visualizer with integrated ON/OFF button.
 */
@Composable
fun JarvisVisualizer(
    phase: AssistantPhase,
    audioLevel: Float,
    isRunning: Boolean,
    onTogglePower: () -> Unit,
    modifier: Modifier = Modifier
) {
    val targetAccent = when (phase) {
        AssistantPhase.OFF -> Color(0xFF2D4363)
        AssistantPhase.STARTING,
        AssistantPhase.WAKE_WORD_LISTENING -> MitraColors.Cyan
        AssistantPhase.COMMAND_LISTENING -> Color(0xFF18FFFF)
        AssistantPhase.PROCESSING -> MitraColors.ElectricBlue
        AssistantPhase.AWAITING_CONFIRMATION -> MitraColors.Amber
        AssistantPhase.SPEAKING -> MitraColors.CyanSoft
        AssistantPhase.ERROR -> MitraColors.Danger
    }
    val accent by animateColorAsState(targetAccent, tween(350), label = "orbAccent")
    val smoothLevel by animateFloatAsState(
        targetValue = if (isRunning) audioLevel.coerceIn(0f, 1f) else 0f,
        animationSpec = tween(90),
        label = "smoothAudio"
    )

    val infinite = rememberInfiniteTransition(label = "hudOrbit")
    val slowRotation by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(18000, easing = LinearEasing)),
        label = "slowRot"
    )
    val counterRotation by infinite.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(tween(11000, easing = LinearEasing)),
        label = "counterRot"
    )
    val breathe by infinite.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            tween(1800, easing = FastOutSlowInEasing),
            RepeatMode.Reverse
        ),
        label = "breathe"
    )

    Box(
        modifier = modifier.size(236.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(236.dp)) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val maxR = size.minDimension / 2f

            // Ambient radial glow
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        accent.copy(alpha = if (isRunning) 0.28f + smoothLevel * 0.22f else 0.08f),
                        accent.copy(alpha = 0.04f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = maxR
                ),
                radius = maxR,
                center = center
            )

            // Outer segmented ring
            rotate(if (isRunning) slowRotation else 0f, pivot = center) {
                val outerR = maxR * 0.90f
                val stroke = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                for (i in 0 until 4) {
                    drawArc(
                        color = accent.copy(alpha = if (isRunning) 0.85f else 0.35f),
                        startAngle = i * 90f + 12f,
                        sweepAngle = 56f,
                        useCenter = false,
                        topLeft = Offset(center.x - outerR, center.y - outerR),
                        size = Size(outerR * 2f, outerR * 2f),
                        style = stroke
                    )
                }
            }

            // Counter-rotating dashed telemetry ring
            rotate(if (isRunning) counterRotation else 0f, pivot = center) {
                val midR = maxR * 0.77f
                val stroke = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                for (i in 0 until 12) {
                    drawArc(
                        color = MitraColors.ElectricBlue.copy(alpha = if (isRunning) 0.65f else 0.25f),
                        startAngle = i * 30f + 5f,
                        sweepAngle = 14f,
                        useCenter = false,
                        topLeft = Offset(center.x - midR, center.y - midR),
                        size = Size(midR * 2f, midR * 2f),
                        style = stroke
                    )
                }
            }

            // Audio-reactive halo ring
            val reactiveR = maxR * (0.62f + if (isRunning) (smoothLevel * 0.14f) else 0f) *
                (if (isRunning) breathe else 1f)
            drawCircle(
                color = accent.copy(alpha = if (isRunning) 0.35f + smoothLevel * 0.45f else 0.16f),
                radius = reactiveR,
                center = center,
                style = Stroke(width = (2.dp + (smoothLevel * 3f).dp).toPx())
            )
        }

        // Central tactile ON / OFF button
        Box(
            modifier = Modifier
                .size(116.dp)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        listOf(
                            if (isRunning) accent.copy(alpha = 0.28f) else MitraColors.SurfaceElevated,
                            MitraColors.Surface
                        )
                    )
                )
                .border(
                    width = 2.dp,
                    color = accent.copy(alpha = if (isRunning) 0.95f else 0.45f),
                    shape = CircleShape
                )
                .clickable(onClick = onTogglePower),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    imageVector = when {
                        phase == AssistantPhase.ERROR -> Icons.Rounded.Warning
                        isRunning -> Icons.Rounded.Mic
                        else -> Icons.Rounded.PowerSettingsNew
                    },
                    contentDescription = if (isRunning) "Turn off Mitra" else "Turn on Mitra",
                    tint = accent,
                    modifier = Modifier.size(34.dp)
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (isRunning) "ON" else "OFF",
                    color = if (isRunning) accent else MitraColors.TextSecondary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    letterSpacing = 2.sp
                )
            }
        }
    }
}

/**
 * Live audio waveform strip driven by actual SpeechRecognizer/AudioRecord RMS level.
 */
@Composable
fun AudioWaveformBar(
    audioLevel: Float,
    isActive: Boolean,
    modifier: Modifier = Modifier
) {
    val infinite = rememberInfiniteTransition(label = "wavePhase")
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (Math.PI * 2).toFloat(),
        animationSpec = infiniteRepeatable(tween(1200, easing = LinearEasing)),
        label = "waveOsc"
    )
    val smoothLevel by animateFloatAsState(
        targetValue = if (isActive) audioLevel.coerceIn(0.08f, 1f) else 0.04f,
        animationSpec = tween(80),
        label = "waveAmp"
    )

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(34.dp)
    ) {
        val barCount = 29
        val spacing = size.width / barCount
        val barWidth = spacing * 0.48f
        val midY = size.height / 2f

        for (i in 0 until barCount) {
            val centerFactor = 1f - abs((i - barCount / 2f) / (barCount / 2f))
            val wave = if (isActive) {
                (0.45f + 0.55f * abs(sin(phase + i * 0.55f))).toFloat()
            } else {
                0.25f
            }
            val barH = (size.height * 0.88f * smoothLevel * wave * (0.28f + 0.72f * centerFactor))
                .coerceAtLeast(3.dp.toPx())

            drawRoundRect(
                color = if (isActive) {
                    MitraColors.Cyan.copy(alpha = 0.45f + 0.55f * centerFactor)
                } else {
                    MitraColors.SurfaceBorder
                },
                topLeft = Offset(i * spacing + (spacing - barWidth) / 2f, midY - barH / 2f),
                size = Size(barWidth, barH),
                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
            )
        }
    }
}
