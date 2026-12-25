package me.rerere.rikkahub.ui.components.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import me.rerere.rikkahub.ui.theme.KawaiiAmoledTokens

/**
 * Animated behavioral modes for KaizenManas cute agent companions:
 * - [IDLE] / [THINKING]: Cute glowing AI circle with blinking/scanning eyes & rosy blush
 * - [CALLING_TOOL]: Holding a tiny glowing phone handset to its ear with ringing sound arcs
 * - [RUNNING_TERMINAL]: Working on a glowing mini computer screen with animated code lines & typing paws
 * - [SPEAKING]: Lip-syncing animated mouth with floating pastel speech sparkles
 */
enum class AgentAvatarState {
    IDLE,
    THINKING,
    CALLING_TOOL,
    RUNNING_TERMINAL,
    SPEAKING,
}

/**
 * Infers the appropriate [AgentAvatarState] from live chat status text or speaking flags.
 */
fun inferAgentAvatarState(
    processingStatus: String? = null,
    isSpeaking: Boolean = false,
    isStreaming: Boolean = false,
    isLoading: Boolean = false,
): AgentAvatarState {
    val status = processingStatus?.lowercase().orEmpty()
    return when {
        status.contains("terminal") || status.contains("shell") || status.contains("bash") ||
            status.contains("command") || status.contains("exec") || status.contains("python") ||
            status.contains("rootfs") || status.contains("workspace") -> AgentAvatarState.RUNNING_TERMINAL
        status.contains("tool") || status.contains("search") || status.contains("call") ||
            status.contains("mcp") || status.contains("browser") || status.contains("obsidian") ||
            status.contains("agent") || status.contains("dm") -> AgentAvatarState.CALLING_TOOL
        isSpeaking || isStreaming -> AgentAvatarState.SPEAKING
        isLoading || status.isNotBlank() -> AgentAvatarState.THINKING
        else -> AgentAvatarState.IDLE
    }
}

/**
 * Backwards-compatible overload mapping [isWorking] to [AgentAvatarState.RUNNING_TERMINAL] / [AgentAvatarState.IDLE].
 */
@Composable
fun CuteAgentAvatar(
    isWorking: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 32.dp,
    accentColor: Color = KawaiiAmoledTokens.SkyCloud,
) {
    CuteAgentAvatar(
        state = if (isWorking) AgentAvatarState.RUNNING_TERMINAL else AgentAvatarState.IDLE,
        modifier = modifier,
        size = size,
        accentColor = accentColor,
    )
}

/**
 * Cute animated KaizenManas AI companion (ChatGPT / Duet / Meta Muse vibe) with blinking eyes,
 * rosy blush dots, glowing AI halo, phone-call animation on tool calls, computer animation on
 * terminal runs, and lip-sync animation while streaming or speaking TTS.
 */
@Composable
fun CuteAgentAvatar(
    state: AgentAvatarState,
    modifier: Modifier = Modifier,
    size: Dp = 34.dp,
    accentColor: Color = when (state) {
        AgentAvatarState.IDLE -> KawaiiAmoledTokens.LavenderMist
        AgentAvatarState.THINKING -> KawaiiAmoledTokens.SkyCloud
        AgentAvatarState.CALLING_TOOL -> KawaiiAmoledTokens.PeachButter
        AgentAvatarState.RUNNING_TERMINAL -> KawaiiAmoledTokens.MintMacaron
        AgentAvatarState.SPEAKING -> KawaiiAmoledTokens.SakuraPink
    },
) {
    val isActive = state != AgentAvatarState.IDLE
    val transition = rememberInfiniteTransition(label = "cute_agent")

    val eyeScanState = transition.animateFloat(
        initialValue = -1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isActive) 1100 else 2800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "eye_scan",
    )

    val blinkPhaseState = transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "blink_phase",
    )

    val workPhaseState = transition.animateFloat(
        initialValue = 0f,
        targetValue = (Math.PI * 2.0).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isActive) 560 else 1900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "work_phase",
    )

    val ringRotationState = transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (state == AgentAvatarState.THINKING) 2400 else 7200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "ai_ring_rotation",
    )

    Canvas(modifier = modifier.size(size)) {
        val eyeScan = eyeScanState.value
        val blinkPhase = blinkPhaseState.value
        val workPhase = workPhaseState.value
        val ringRotation = ringRotationState.value

        val w = this.size.width
        val h = this.size.height
        val cx = w / 2f
        val cy = h / 2f
        val bounceY = sin(workPhase) * (if (isActive) h * 0.028f else h * 0.015f)

        // Outer glowing AI circle halo (replaces harsh beating heart)
        if (state == AgentAvatarState.THINKING || state == AgentAvatarState.SPEAKING) {
            rotate(degrees = ringRotation, pivot = Offset(cx, cy)) {
                drawCircle(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            KawaiiAmoledTokens.SakuraPink,
                            KawaiiAmoledTokens.LavenderMist,
                            KawaiiAmoledTokens.SkyCloud,
                            KawaiiAmoledTokens.MintMacaron,
                            KawaiiAmoledTokens.SakuraPink,
                        ),
                        center = Offset(cx, cy),
                    ),
                    radius = w * 0.47f,
                    center = Offset(cx, cy),
                    style = Stroke(width = w * 0.055f),
                )
            }
        }

        val isTerminal = state == AgentAvatarState.RUNNING_TERMINAL
        val headRadius = if (isTerminal) w * 0.31f else w * 0.37f
        val headCenterY = (if (isTerminal) h * 0.37f else h * 0.50f) + bounceY

        // Soft AI circular face orb
        drawCircle(
            color = KawaiiAmoledTokens.GlassSurfaceElevated,
            radius = headRadius,
            center = Offset(cx, headCenterY),
        )
        drawCircle(
            color = accentColor.copy(alpha = if (isActive) 0.82f else 0.50f),
            radius = headRadius,
            center = Offset(cx, headCenterY),
            style = Stroke(width = w * 0.042f),
        )

        // Cute tiny sparkle antenna dot on top
        drawCircle(
            color = accentColor,
            radius = w * 0.048f,
            center = Offset(cx, (headCenterY - headRadius - h * 0.04f).coerceAtLeast(w * 0.055f)),
        )

        // Eyes
        val isBlinking = blinkPhase > 0.92f
        val eyeOffsetX = eyeScan * (w * 0.045f)
        val eyeY = headCenterY - headRadius * (if (state == AgentAvatarState.SPEAKING) 0.16f else 0.06f)
        val leftEyeX = cx - headRadius * 0.34f + eyeOffsetX
        val rightEyeX = cx + headRadius * 0.34f + eyeOffsetX
        val eyeRadius = w * 0.072f

        // Rosy sakura cheek blush dots
        drawCircle(
            color = KawaiiAmoledTokens.SakuraPink.copy(alpha = 0.48f),
            radius = w * 0.052f,
            center = Offset(cx - headRadius * 0.54f, eyeY + eyeRadius * 1.25f),
        )
        drawCircle(
            color = KawaiiAmoledTokens.SakuraPink.copy(alpha = 0.48f),
            radius = w * 0.052f,
            center = Offset(cx + headRadius * 0.54f, eyeY + eyeRadius * 1.25f),
        )

        if (isBlinking) {
            drawLine(
                color = Color.White,
                start = Offset(leftEyeX - eyeRadius, eyeY),
                end = Offset(leftEyeX + eyeRadius, eyeY),
                strokeWidth = w * 0.048f,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = Color.White,
                start = Offset(rightEyeX - eyeRadius, eyeY),
                end = Offset(rightEyeX + eyeRadius, eyeY),
                strokeWidth = w * 0.048f,
                cap = StrokeCap.Round,
            )
        } else {
            drawCircle(color = accentColor, radius = eyeRadius, center = Offset(leftEyeX, eyeY))
            drawCircle(color = accentColor, radius = eyeRadius, center = Offset(rightEyeX, eyeY))
            drawCircle(
                color = Color.White,
                radius = eyeRadius * 0.38f,
                center = Offset(leftEyeX - eyeRadius * 0.24f, eyeY - eyeRadius * 0.24f),
            )
            drawCircle(
                color = Color.White,
                radius = eyeRadius * 0.38f,
                center = Offset(rightEyeX - eyeRadius * 0.24f, eyeY - eyeRadius * 0.24f),
            )
        }

        // State-specific animations!
        when (state) {
            AgentAvatarState.SPEAKING -> {
                // Cute animated lip-sync mouth oscillating smoothly
                val mouthOpen = 0.25f + 0.75f * abs(sin(workPhase * 1.5f))
                val mouthW = headRadius * (0.28f + 0.14f * mouthOpen)
                val mouthH = headRadius * (0.10f + 0.22f * mouthOpen)
                val mouthY = headCenterY + headRadius * 0.30f
                drawOval(
                    color = KawaiiAmoledTokens.SakuraPink,
                    topLeft = Offset(cx - mouthW / 2f, mouthY - mouthH / 2f),
                    size = Size(mouthW, mouthH),
                )
                // Floating speech sparkles on right side
                val pulse = (sin(workPhase) + 1f) / 2f
                drawCircle(
                    color = KawaiiAmoledTokens.SkyCloud.copy(alpha = 0.5f + 0.5f * pulse),
                    radius = w * 0.04f,
                    center = Offset(w * 0.88f, h * 0.24f - pulse * h * 0.06f),
                )
                drawCircle(
                    color = KawaiiAmoledTokens.SakuraPink.copy(alpha = 0.9f - 0.4f * pulse),
                    radius = w * 0.032f,
                    center = Offset(w * 0.93f, h * 0.40f - pulse * h * 0.04f),
                )
            }

            AgentAvatarState.CALLING_TOOL -> {
                // Cute tiny curved phone handset held up to the right ear + animated ringing arcs
                val phoneWobble = sin(workPhase * 2f) * 6f
                val phoneX = cx + headRadius * 0.72f
                val phoneY = headCenterY + headRadius * 0.05f
                rotate(degrees = -18f + phoneWobble, pivot = Offset(phoneX, phoneY)) {
                    drawRoundRect(
                        color = KawaiiAmoledTokens.PeachButter,
                        topLeft = Offset(phoneX - w * 0.08f, phoneY - h * 0.17f),
                        size = Size(w * 0.16f, h * 0.34f),
                        cornerRadius = CornerRadius(w * 0.08f, w * 0.08f),
                    )
                    drawCircle(
                        color = Color(0xFF1A1424),
                        radius = w * 0.035f,
                        center = Offset(phoneX, phoneY - h * 0.09f),
                    )
                }
                // Ringing wave arcs radiating from the phone
                val ringPulse = (sin(workPhase * 1.5f) + 1f) / 2f
                drawArc(
                    color = KawaiiAmoledTokens.PeachButter.copy(alpha = 0.45f + 0.5f * ringPulse),
                    startAngle = -50f,
                    sweepAngle = 80f,
                    useCenter = false,
                    topLeft = Offset(phoneX - w * 0.02f, phoneY - h * 0.22f),
                    size = Size(w * 0.22f, h * 0.22f),
                    style = Stroke(width = w * 0.038f, cap = StrokeCap.Round),
                )
                // Tiny happy talking mouth
                drawLine(
                    color = Color.White.copy(alpha = 0.85f),
                    start = Offset(cx - headRadius * 0.14f, headCenterY + headRadius * 0.32f),
                    end = Offset(cx + headRadius * 0.14f, headCenterY + headRadius * 0.32f),
                    strokeWidth = w * 0.04f,
                    cap = StrokeCap.Round,
                )
            }

            AgentAvatarState.RUNNING_TERMINAL -> {
                // Cute mini glowing computer + animated code lines + typing paws
                val laptopW = w * 0.70f
                val laptopH = h * 0.28f
                val laptopLeft = (w - laptopW) / 2f
                val laptopTop = h * 0.65f

                drawRoundRect(
                    color = Color(0xFF0E161C),
                    topLeft = Offset(laptopLeft, laptopTop),
                    size = Size(laptopW, laptopH),
                    cornerRadius = CornerRadius(w * 0.08f, w * 0.08f),
                )
                drawRoundRect(
                    color = KawaiiAmoledTokens.MintMacaron.copy(alpha = 0.88f),
                    topLeft = Offset(laptopLeft, laptopTop),
                    size = Size(laptopW, laptopH),
                    cornerRadius = CornerRadius(w * 0.08f, w * 0.08f),
                    style = Stroke(width = w * 0.035f),
                )

                val line1W = laptopW * (0.34f + 0.28f * ((sin(workPhase) + 1f) / 2f))
                val line2W = laptopW * (0.26f + 0.32f * ((sin(workPhase + 1.8f) + 1f) / 2f))
                drawLine(
                    color = KawaiiAmoledTokens.SkyCloud,
                    start = Offset(laptopLeft + laptopW * 0.14f, laptopTop + laptopH * 0.36f),
                    end = Offset(laptopLeft + laptopW * 0.14f + line1W, laptopTop + laptopH * 0.36f),
                    strokeWidth = w * 0.042f,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = KawaiiAmoledTokens.MintMacaron,
                    start = Offset(laptopLeft + laptopW * 0.14f, laptopTop + laptopH * 0.68f),
                    end = Offset(laptopLeft + laptopW * 0.14f + line2W, laptopTop + laptopH * 0.68f),
                    strokeWidth = w * 0.042f,
                    cap = StrokeCap.Round,
                )

                val leftPawY = laptopTop + laptopH * 0.55f + sin(workPhase) * (h * 0.05f)
                val rightPawY = laptopTop + laptopH * 0.55f - sin(workPhase) * (h * 0.05f)
                drawCircle(
                    color = KawaiiAmoledTokens.TextPrimary,
                    radius = w * 0.068f,
                    center = Offset(laptopLeft - w * 0.02f, leftPawY),
                )
                drawCircle(
                    color = KawaiiAmoledTokens.TextPrimary,
                    radius = w * 0.068f,
                    center = Offset(laptopLeft + laptopW + w * 0.02f, rightPawY),
                )
            }

            AgentAvatarState.IDLE, AgentAvatarState.THINKING -> {
                // Cute tiny smile arc
                drawArc(
                    color = Color.White.copy(alpha = 0.85f),
                    startAngle = 20f,
                    sweepAngle = 140f,
                    useCenter = false,
                    topLeft = Offset(cx - headRadius * 0.22f, headCenterY + headRadius * 0.14f),
                    size = Size(headRadius * 0.44f, headRadius * 0.26f),
                    style = Stroke(width = w * 0.038f, cap = StrokeCap.Round),
                )
            }
        }
    }
}

/**
 * Dreamy breathing pastel aura ring with rotating sweep gradient and subtle orbiting sparkle dots,
 * wrapping a circular avatar. Replaces harsh jagged Cookie12Sided shapes on hero profile screens.
 */
@Composable
fun KawaiiAuraAvatar(
    modifier: Modifier = Modifier,
    size: Dp = 148.dp,
    content: @Composable () -> Unit,
) {
    val transition = rememberInfiniteTransition(label = "kawaii_aura")
    val rotationState = transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "aura_rotation",
    )
    val pulseState = transition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "aura_pulse",
    )

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val angle = rotationState.value
            val pulse = pulseState.value
            val cx = this.size.width / 2f
            val cy = this.size.height / 2f
            val baseRadius = (minOf(this.size.width, this.size.height) / 2f)

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        KawaiiAmoledTokens.LavenderMist.copy(alpha = 0.24f * pulse),
                        KawaiiAmoledTokens.SakuraPink.copy(alpha = 0.10f * pulse),
                        Color.Transparent,
                    ),
                    center = Offset(cx, cy),
                    radius = baseRadius * 1.08f,
                ),
                radius = baseRadius * 1.08f,
                center = Offset(cx, cy),
            )

            rotate(degrees = angle, pivot = Offset(cx, cy)) {
                drawCircle(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            KawaiiAmoledTokens.SakuraPink,
                            KawaiiAmoledTokens.LavenderMist,
                            KawaiiAmoledTokens.SkyCloud,
                            KawaiiAmoledTokens.MintMacaron,
                            KawaiiAmoledTokens.SakuraPink,
                        ),
                        center = Offset(cx, cy),
                    ),
                    radius = baseRadius * 0.80f,
                    center = Offset(cx, cy),
                    style = Stroke(width = 3.dp.toPx()),
                )
            }

            val rad1 = Math.toRadians(angle.toDouble())
            val rad2 = Math.toRadians((angle + 180f).toDouble())
            val orbitR = baseRadius * 0.90f
            drawCircle(
                color = KawaiiAmoledTokens.SakuraPink.copy(alpha = 0.9f),
                radius = 3.5.dp.toPx() * pulse,
                center = Offset(
                    x = cx + (cos(rad1) * orbitR).toFloat(),
                    y = cy + (sin(rad1) * orbitR).toFloat(),
                ),
            )
            drawCircle(
                color = KawaiiAmoledTokens.SkyCloud.copy(alpha = 0.85f),
                radius = 2.8.dp.toPx() * pulse,
                center = Offset(
                    x = cx + (cos(rad2) * orbitR).toFloat(),
                    y = cy + (sin(rad2) * orbitR).toFloat(),
                ),
            )
        }

        Box(
            modifier = Modifier
                .size(size * 0.72f)
                .clip(CircleShape)
                .background(KawaiiAmoledTokens.GlassSurfaceElevated)
                .padding(4.dp),
            contentAlignment = Alignment.Center,
        ) {
            content()
        }
    }
}
