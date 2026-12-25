package me.rerere.rikkahub.ui.components.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.roundToInt

data class AgentCursorEvent(
    val xPx: Float,
    val yPx: Float,
    val label: String = "Agent",
    val isClicking: Boolean = false,
    val visible: Boolean = true,
    val timestampMs: Long = System.currentTimeMillis(),
)

/**
 * Global event bus for the visual Agent Mouse Cursor so Phone Use and Lemur Browser actions
 * show a live animated pointer + click ripple on screen.
 */
object AgentCursorBus {
    private val _state = MutableStateFlow(AgentCursorEvent(0f, 0f, visible = false))
    val state: StateFlow<AgentCursorEvent> = _state.asStateFlow()

    fun moveTo(xPx: Float, yPx: Float, label: String, clicking: Boolean = false) {
        _state.value = AgentCursorEvent(
            xPx = xPx,
            yPx = yPx,
            label = label,
            isClicking = clicking,
            visible = true,
            timestampMs = System.currentTimeMillis(),
        )
    }

    fun hide() {
        _state.value = _state.value.copy(visible = false)
    }
}

/**
 * Non-interactive visual mouse overlay that glides to the agent's active (x, y) coordinates
 * with a glowing pointer, click ripple, and tiny action badge.
 */
@Composable
fun AgentCursorOverlay(modifier: Modifier = Modifier) {
    val cursor by AgentCursorBus.state.collectAsState()

    // Auto-hide cursor 3.5s after last agent action
    LaunchedEffect(cursor.timestampMs, cursor.visible) {
        if (cursor.visible) {
            delay(3_500L)
            AgentCursorBus.hide()
        }
    }

    val animX by animateFloatAsState(
        targetValue = cursor.xPx,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioNoBouncy),
        label = "cursor_x",
    )
    val animY by animateFloatAsState(
        targetValue = cursor.yPx,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioNoBouncy),
        label = "cursor_y",
    )

    val density = LocalDensity.current
    Box(modifier = modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = cursor.visible,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            Row(
                modifier = Modifier.offset {
                    IntOffset(animX.roundToInt(), animY.roundToInt())
                },
                verticalAlignment = Alignment.Top,
            ) {
                Canvas(modifier = Modifier.size(28.dp)) {
                    if (cursor.isClicking) {
                        drawCircle(
                            color = Color(0xFF38BDF8).copy(alpha = 0.35f),
                            radius = size.minDimension * 0.48f,
                            center = androidx.compose.ui.geometry.Offset(4.dp.toPx(), 4.dp.toPx()),
                        )
                        drawCircle(
                            color = Color(0xFF7DD3FC),
                            radius = size.minDimension * 0.30f,
                            center = androidx.compose.ui.geometry.Offset(4.dp.toPx(), 4.dp.toPx()),
                            style = Stroke(width = 1.6.dp.toPx()),
                        )
                    }
                    // Crisp mouse pointer arrow
                    val pointer = Path().apply {
                        moveTo(2.dp.toPx(), 2.dp.toPx())
                        lineTo(2.dp.toPx(), 20.dp.toPx())
                        lineTo(7.5.dp.toPx(), 15.5.dp.toPx())
                        lineTo(12.dp.toPx(), 22.dp.toPx())
                        lineTo(14.5.dp.toPx(), 20.5.dp.toPx())
                        lineTo(10.dp.toPx(), 14.dp.toPx())
                        lineTo(16.5.dp.toPx(), 13.5.dp.toPx())
                        close()
                    }
                    drawPath(path = pointer, color = Color(0xFF0B0B0E))
                    drawPath(
                        path = pointer,
                        color = Color(0xFF7DD3FC),
                        style = Stroke(width = 1.5.dp.toPx()),
                    )
                }

                if (cursor.label.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xE6141416),
                        border = BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = 0.55f)),
                        modifier = Modifier.padding(top = 12.dp),
                    ) {
                        Text(
                            text = cursor.label,
                            color = Color(0xFFF5F5F7),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                        )
                    }
                }
            }
        }
    }
}
