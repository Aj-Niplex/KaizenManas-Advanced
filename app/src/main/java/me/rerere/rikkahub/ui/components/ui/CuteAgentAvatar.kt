package me.rerere.rikkahub.ui.components.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.sin

/**
 * Cute animated KaizenManas agent companion with blinking/moving eyes and a tiny glowing
 * computer screen + typing paws when actively working or running tools.
 */
@Composable
fun CuteAgentAvatar(
    isWorking: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 32.dp,
    accentColor: Color = Color(0xFF7DD3FC),
) {
    val transition = rememberInfiniteTransition(label = "cute_agent")

    // Eye horizontal scan (-1f..1f)
    val eyeScan by transition.animateFloat(
        initialValue = -1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isWorking) 1100 else 2800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "eye_scan",
    )

    // Periodic blink phase (0f..1f; blink happens when > 0.92f)
    val blinkPhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "blink_phase",
    )

    // Typing / gentle bounce phase
    val workPhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (Math.PI * 2.0).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isWorking) 520 else 1800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "work_phase",
    )

    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val bounceY = sin(workPhase) * (if (isWorking) h * 0.025f else h * 0.015f)

        // Head / body capsule (frosted dark glass with cute rounded silhouette)
        val headW = w * 0.76f
        val headH = if (isWorking) h * 0.58f else h * 0.68f
        val headLeft = (w - headW) / 2f
        val headTop = (if (isWorking) h * 0.08f else h * 0.16f) + bounceY

        drawRoundRect(
            color = Color(0xFF1E1E24),
            topLeft = Offset(headLeft, headTop),
            size = Size(headW, headH),
            cornerRadius = CornerRadius(w * 0.24f, w * 0.24f),
        )
        drawRoundRect(
            color = accentColor.copy(alpha = if (isWorking) 0.75f else 0.45f),
            topLeft = Offset(headLeft, headTop),
            size = Size(headW, headH),
            cornerRadius = CornerRadius(w * 0.24f, w * 0.24f),
            style = Stroke(width = w * 0.045f),
        )

        // Cute tiny antenna dot on top
        drawCircle(
            color = accentColor,
            radius = w * 0.055f,
            center = Offset(w * 0.5f, (headTop - h * 0.05f).coerceAtLeast(w * 0.06f)),
        )

        // Eyes (look slightly down toward laptop when working, scan side-to-side, blink periodically)
        val isBlinking = blinkPhase > 0.92f
        val eyeOffsetX = eyeScan * (w * 0.055f)
        val eyeCenterY = headTop + headH * (if (isWorking) 0.56f else 0.50f)
        val leftEyeX = headLeft + headW * 0.33f + eyeOffsetX
        val rightEyeX = headLeft + headW * 0.67f + eyeOffsetX
        val eyeRadius = w * 0.085f

        if (isBlinking) {
            drawLine(
                color = Color.White,
                start = Offset(leftEyeX - eyeRadius, eyeCenterY),
                end = Offset(leftEyeX + eyeRadius, eyeCenterY),
                strokeWidth = w * 0.055f,
            )
            drawLine(
                color = Color.White,
                start = Offset(rightEyeX - eyeRadius, eyeCenterY),
                end = Offset(rightEyeX + eyeRadius, eyeCenterY),
                strokeWidth = w * 0.055f,
            )
        } else {
            // Eye whites / glowing cyan irises + cute white specular highlight
            drawCircle(color = accentColor, radius = eyeRadius, center = Offset(leftEyeX, eyeCenterY))
            drawCircle(color = accentColor, radius = eyeRadius, center = Offset(rightEyeX, eyeCenterY))
            drawCircle(
                color = Color.White,
                radius = eyeRadius * 0.38f,
                center = Offset(leftEyeX - eyeRadius * 0.25f, eyeCenterY - eyeRadius * 0.25f),
            )
            drawCircle(
                color = Color.White,
                radius = eyeRadius * 0.38f,
                center = Offset(rightEyeX - eyeRadius * 0.25f, eyeCenterY - eyeRadius * 0.25f),
            )
        }

        // Cute mini glowing computer + typing paws when working
        if (isWorking) {
            val laptopW = w * 0.68f
            val laptopH = h * 0.26f
            val laptopLeft = (w - laptopW) / 2f
            val laptopTop = h * 0.66f

            // Glowing laptop back / screen frame
            drawRoundRect(
                color = Color(0xFF101820),
                topLeft = Offset(laptopLeft, laptopTop),
                size = Size(laptopW, laptopH),
                cornerRadius = CornerRadius(w * 0.08f, w * 0.08f),
            )
            drawRoundRect(
                color = accentColor.copy(alpha = 0.85f),
                topLeft = Offset(laptopLeft, laptopTop),
                size = Size(laptopW, laptopH),
                cornerRadius = CornerRadius(w * 0.08f, w * 0.08f),
                style = Stroke(width = w * 0.035f),
            )

            // Animated tiny code lines inside screen
            val line1W = laptopW * (0.35f + 0.25f * ((sin(workPhase) + 1f) / 2f))
            val line2W = laptopW * (0.28f + 0.30f * ((sin(workPhase + 1.8f) + 1f) / 2f))
            drawLine(
                color = accentColor,
                start = Offset(laptopLeft + laptopW * 0.14f, laptopTop + laptopH * 0.36f),
                end = Offset(laptopLeft + laptopW * 0.14f + line1W, laptopTop + laptopH * 0.36f),
                strokeWidth = w * 0.04f,
            )
            drawLine(
                color = Color(0xFF4ADE80),
                start = Offset(laptopLeft + laptopW * 0.14f, laptopTop + laptopH * 0.68f),
                end = Offset(laptopLeft + laptopW * 0.14f + line2W, laptopTop + laptopH * 0.68f),
                strokeWidth = w * 0.04f,
            )

            // Cute alternating typing paws on left/right of laptop
            val leftPawY = laptopTop + laptopH * 0.55f + sin(workPhase) * (h * 0.045f)
            val rightPawY = laptopTop + laptopH * 0.55f - sin(workPhase) * (h * 0.045f)
            drawCircle(
                color = Color(0xFFE5E5EA),
                radius = w * 0.07f,
                center = Offset(laptopLeft - w * 0.02f, leftPawY),
            )
            drawCircle(
                color = Color(0xFFE5E5EA),
                radius = w * 0.07f,
                center = Offset(laptopLeft + laptopW + w * 0.02f, rightPawY),
            )
        }
    }
}
