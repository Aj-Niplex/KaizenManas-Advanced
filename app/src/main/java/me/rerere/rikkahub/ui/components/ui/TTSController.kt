package me.rerere.rikkahub.ui.components.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Cancel01
import me.rerere.hugeicons.stroke.Pause
import me.rerere.hugeicons.stroke.Play
import me.rerere.rikkahub.ui.context.LocalTTSState
import me.rerere.rikkahub.ui.context.LocalToaster
import me.rerere.rikkahub.ui.hooks.CustomTtsState
import me.rerere.rikkahub.ui.theme.KawaiiAmoledTokens
import me.rerere.tts.model.PlaybackState
import me.rerere.tts.model.PlaybackStatus
import me.rerere.ui.overlay.DraggableOverlay
import me.rerere.ui.toast.ToastType
import kotlin.math.cos
import kotlin.math.sin

private val GrokPillBackground = Color(0xF0161619)
private val GrokPillBorder = Color(0xFF2C2C32)
private val GrokPrimaryButtonBg = Color(0xFF2B2B31)
private val GrokSecondaryButtonBg = Color(0xFF212126)
private val GrokIconTint = Color(0xFFF5F5F7)
private val GrokMutedText = Color(0xFF9E9EA8)
private val GrokProgressTrack = Color(0xFF2E2E34)
private val GrokProgressFill = Color(0xFFFFFFFF)

private val SpeedSteps = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)

@Composable
fun TTSController(modifier: Modifier = Modifier) {
    val ttsState = LocalTTSState.current
    val toaster = LocalToaster.current

    val isSpeaking by ttsState.isSpeaking.collectAsState()
    val playbackState by ttsState.playbackState.collectAsState()
    val spokenChunks by ttsState.spokenChunks.collectAsState()
    var isVisible by remember { mutableStateOf(false) }
    var isExpanded by remember { mutableStateOf(false) }
    var elapsedSeconds by remember { mutableLongStateOf(0L) }

    LaunchedEffect(ttsState, toaster) {
        ttsState.error.collect { error ->
            if (error != null) {
                toaster.show(message = error, type = ToastType.Error)
            }
        }
    }

    LaunchedEffect(isSpeaking, playbackState.status) {
        if (isSpeaking || playbackState.status == PlaybackStatus.Playing || playbackState.status == PlaybackStatus.Buffering) {
            isVisible = true
        }
        if (playbackState.status == PlaybackStatus.Idle) {
            elapsedSeconds = 0L
        }
    }

    // Smooth 1s elapsed timer while actively playing
    LaunchedEffect(isVisible, playbackState.status) {
        if (!isVisible) {
            elapsedSeconds = 0L
            return@LaunchedEffect
        }
        while (playbackState.status == PlaybackStatus.Playing) {
            delay(1_000L)
            elapsedSeconds += 1L
        }
    }

    DraggableOverlay(
        modifier = modifier
            .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))
            .padding(top = 64.dp, end = 8.dp),
        alignment = Alignment.TopEnd,
    ) {
        AnimatedVisibility(
            visible = isVisible,
            enter = fadeIn() + slideInVertically { it / 2 },
            exit = fadeOut() + slideOutVertically { it / 2 },
        ) {
            GrokStyleTtsPill(
                playbackState = playbackState,
                elapsedSeconds = elapsedSeconds,
                ttsState = ttsState,
                isExpanded = isExpanded,
                spokenChunks = spokenChunks,
                onToggleExpand = { isExpanded = !isExpanded },
                onRewind = {
                    ttsState.rewind(15_000L)
                    elapsedSeconds = (elapsedSeconds - 15L).coerceAtLeast(0L)
                },
                onForward = {
                    ttsState.fastForward(15_000L)
                    elapsedSeconds += 15L
                },
                onClose = {
                    ttsState.stop()
                    elapsedSeconds = 0L
                    isVisible = false
                },
            )
        }
    }
}

@Composable
private fun GrokStyleTtsPill(
    playbackState: PlaybackState,
    elapsedSeconds: Long,
    ttsState: CustomTtsState,
    isExpanded: Boolean,
    spokenChunks: List<String>,
    onToggleExpand: () -> Unit,
    onRewind: () -> Unit,
    onForward: () -> Unit,
    onClose: () -> Unit,
) {
    val progress = computeOverallProgress(playbackState)
    val displaySeconds = if (playbackState.totalChunks <= 1 && playbackState.positionMs > 0L) {
        playbackState.positionMs / 1_000L
    } else {
        elapsedSeconds
    }

    val activeLine = if (spokenChunks.isNotEmpty()) {
        val idx = (progress * spokenChunks.size).toInt().coerceIn(0, spokenChunks.lastIndex)
        spokenChunks[idx]
    } else null

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = KawaiiAmoledTokens.GlassSurfaceElevated,
        border = BorderStroke(1.dp, KawaiiAmoledTokens.SakuraPink.copy(alpha = 0.35f)),
        shadowElevation = 10.dp,
        modifier = Modifier
            .padding(horizontal = 8.dp)
            .animateContentSize(),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GrokPlayPauseButton(
                    playbackState = playbackState,
                    ttsState = ttsState,
                )

                if (isExpanded) {
                    Seek15Button(isForward = false, onClick = onRewind)
                    Seek15Button(isForward = true, onClick = onForward)
                    GrokSpeedButton(
                        speed = playbackState.speed,
                        onClick = {
                            val currentIdx = SpeedSteps.indexOfFirst { kotlin.math.abs(it - playbackState.speed) < 0.05f }
                            val nextSpeed = SpeedSteps[(currentIdx + 1) % SpeedSteps.size]
                            ttsState.setSpeed(nextSpeed)
                        },
                    )
                }

                Text(
                    text = formatElapsedTime(displaySeconds),
                    color = KawaiiAmoledTokens.SkyCloud,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(onClick = onToggleExpand)
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                )

                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(KawaiiAmoledTokens.LavenderMist.copy(alpha = 0.16f))
                        .clickable(onClick = onToggleExpand),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (isExpanded) "−" else "+",
                        color = KawaiiAmoledTokens.LavenderMist,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }

                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(GrokSecondaryButtonBg)
                        .clickable(onClick = onClose),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = HugeIcons.Cancel01,
                        contentDescription = "Stop TTS",
                        tint = GrokIconTint,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }

            if (isExpanded && !activeLine.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = KawaiiAmoledTokens.ButterCream.copy(alpha = 0.14f),
                    modifier = Modifier
                        .widthIn(max = 260.dp)
                        .padding(horizontal = 10.dp)
                        .padding(bottom = 6.dp),
                ) {
                    Text(
                        text = activeLine,
                        color = KawaiiAmoledTokens.ButterCream,
                        fontSize = 11.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }

            Box(
                modifier = Modifier
                    .widthIn(min = if (isExpanded) 220.dp else 110.dp)
                    .padding(horizontal = 14.dp)
                    .padding(bottom = 4.dp)
                    .height(2.dp)
                    .clip(CircleShape)
                    .background(GrokProgressTrack),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress.coerceIn(0f, 1f))
                        .height(2.dp)
                        .clip(CircleShape)
                        .background(KawaiiAmoledTokens.SakuraPink),
                )
            }
        }
    }
}

@Composable
private fun GrokPlayPauseButton(
    playbackState: PlaybackState,
    ttsState: CustomTtsState,
) {
    val isPlaying = playbackState.status == PlaybackStatus.Playing
    val isBuffering = playbackState.status == PlaybackStatus.Buffering

    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(GrokPrimaryButtonBg)
            .clickable {
                if (isPlaying) {
                    ttsState.pause()
                } else {
                    ttsState.resume()
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        if (isBuffering) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                color = GrokIconTint,
                strokeWidth = 2.dp,
                trackColor = Color.Transparent,
            )
        } else {
            Icon(
                imageVector = if (isPlaying) HugeIcons.Pause else HugeIcons.Play,
                contentDescription = if (isPlaying) "Pause" else "Play",
                tint = GrokIconTint,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun Seek15Button(
    isForward: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(GrokSecondaryButtonBg)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(20.dp)) {
            val strokeWidth = 1.6.dp.toPx()
            val inset = 2.dp.toPx()
            val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
            val topLeft = Offset(inset, inset)

            // Draw open circular arc (~290 degrees)
            val startAngle = if (isForward) -65f else -115f
            val sweepAngle = if (isForward) 295f else -295f
            drawArc(
                color = GrokIconTint,
                startAngle = startAngle,
                sweepAngle = sweepAngle,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
            )

            // Small directional arrowhead at the top of the arc
            val rad = Math.toRadians(startAngle.toDouble())
            val cx = size.width / 2f
            val cy = size.height / 2f
            val r = arcSize.width / 2f
            val tipX = cx + (r * cos(rad)).toFloat()
            val tipY = cy + (r * sin(rad)).toFloat()
            val arrowLen = 3.2.dp.toPx()
            val path = Path().apply {
                if (isForward) {
                    moveTo(tipX - arrowLen, tipY - arrowLen * 0.2f)
                    lineTo(tipX, tipY)
                    lineTo(tipX - arrowLen * 0.35f, tipY + arrowLen)
                } else {
                    moveTo(tipX + arrowLen, tipY - arrowLen * 0.2f)
                    lineTo(tipX, tipY)
                    lineTo(tipX + arrowLen * 0.35f, tipY + arrowLen)
                }
            }
            drawPath(
                path = path,
                color = GrokIconTint,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
            )
        }
        Text(
            text = "15",
            color = GrokIconTint,
            fontSize = 8.sp,
            fontWeight = FontWeight.Bold,
            lineHeight = 8.sp,
        )
    }
}

@Composable
private fun GrokSpeedButton(
    speed: Float,
    onClick: () -> Unit,
) {
    val label = when {
        kotlin.math.abs(speed - speed.toInt()) < 0.01f -> "${speed.toInt()}x"
        else -> "${"%.2f".format(speed).trimEnd('0')}x"
    }
    Box(
        modifier = Modifier
            .height(34.dp)
            .clip(RoundedCornerShape(17.dp))
            .background(GrokSecondaryButtonBg)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = GrokIconTint,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

private fun computeOverallProgress(playbackState: PlaybackState): Float {
    val chunkFraction = if (playbackState.durationMs > 0L) {
        (playbackState.positionMs.toFloat() / playbackState.durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val total = playbackState.totalChunks.coerceAtLeast(1)
    val completed = (playbackState.currentChunkIndex - 1).coerceIn(0, total - 1)
    return ((completed + chunkFraction) / total.toFloat()).coerceIn(0f, 1f)
}

private fun formatElapsedTime(totalSeconds: Long): String {
    val safe = totalSeconds.coerceAtLeast(0L)
    val mins = safe / 60L
    val secs = safe % 60L
    return "%d:%02d".format(mins, secs)
}
