package me.rerere.rikkahub.ui.pages.chat

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.rerere.rikkahub.data.agent.AgentActivityEvent
import me.rerere.rikkahub.data.agent.KaizenAgentHub
import org.koin.compose.koinInject

private val ActivityGlassColor = Color(0xFF141416)
private val ActivityBorderColor = Color.White.copy(alpha = 0.10f)

/**
 * Inline "Chatted with N agents >" strip displayed above the chat composer in both DMs and Group Chats.
 * Tapping opens a frosted glass popup showing agent-to-agent delegation transcripts without disturbing the chat.
 */
@Composable
fun KaizenAgentActivityStrip(
    conversationId: String,
    modifier: Modifier = Modifier,
) {
    val agentHub: KaizenAgentHub = koinInject()
    val allActivities by agentHub.activities.collectAsStateWithLifecycle()
    val threadActivities = remember(allActivities, conversationId) {
        allActivities.filter { it.conversationId == conversationId }
    }
    if (threadActivities.isEmpty()) return

    val distinctAgentCount = remember(threadActivities) {
        threadActivities.flatMap { listOf(it.fromAgentName, it.toAgentName) }.distinct().size
    }
    var showPopup by remember { mutableStateOf(false) }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = ActivityGlassColor.copy(alpha = 0.92f),
            border = BorderStroke(1.dp, ActivityBorderColor),
            modifier = Modifier.clickable { showPopup = true },
        ) {
            Text(
                text = "✦ Chatted with $distinctAgentCount agent${if (distinctAgentCount == 1) "" else "s"} ›",
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            )
        }
    }

    if (showPopup) {
        AgentActivityPopupDialog(
            agentCount = distinctAgentCount,
            events = threadActivities,
            onDismiss = { showPopup = false },
        )
    }
}

@Composable
private fun AgentActivityPopupDialog(
    agentCount: Int,
    events: List<AgentActivityEvent>,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ActivityGlassColor,
        title = {
            Text(
                text = "Agent Activity · $agentCount agent${if (agentCount == 1) "" else "s"}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
        },
        text = {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(events, key = { it.id }) { event ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFF1C1C20),
                        border = BorderStroke(1.dp, ActivityBorderColor),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = "${event.fromAgentName} → ${event.toAgentName}",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(0xFF60A5FA),
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = event.transcript.ifBlank { event.summary },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        },
    )
}
