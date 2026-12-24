package me.rerere.rikkahub.ui.components.message

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import me.rerere.ai.ui.UIMessagePart
import me.rerere.common.http.jsonObjectOrNull
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.ArrowLeft01
import me.rerere.hugeicons.stroke.Cancel01
import me.rerere.hugeicons.stroke.CommandLine
import me.rerere.hugeicons.stroke.Search01
import me.rerere.hugeicons.stroke.Tools
import me.rerere.rikkahub.ui.modifier.shimmer
import me.rerere.ui.components.DotLoading

private val TimelineSheetBg = Color(0xFF141416)
private val TimelineCardBg = Color(0xFF1C1C20)
private val TimelineBorder = Color.White.copy(alpha = 0.08f)

private data class FormattedToolStep(
    val title: String,
    val subtitle: String,
    val inputText: String,
    val outputText: String,
    val isCommand: Boolean = false,
    val isSearch: Boolean = false,
)

private fun formatToolNameParts(rawName: String): Pair<String, String> {
    if (rawName.startsWith("mcp__")) {
        val rest = rawName.removePrefix("mcp__")
        val sep = rest.indexOf("__")
        if (sep > 0) {
            val server = rest.substring(0, sep).replace('_', ' ')
            val action = rest.substring(sep + 2).replace('_', ' ')
                .replaceFirstChar { it.uppercase() }
            return server to action
        }
    }
    return when (rawName) {
        "workspace_shell" -> "Terminal" to "Ran command"
        "workspace_read_file" -> "Workspace" to "Read file"
        "workspace_write_file" -> "Workspace" to "Wrote file"
        "workspace_edit_file" -> "Workspace" to "Edited file"
        "generate_image" -> "Image Gen" to "Generated image"
        "send_agent_dm" -> "Agent DM" to "Messaged agent"
        "create_agent" -> "KaizenManas" to "Created agent"
        "create_group" -> "KaizenManas" to "Created group"
        "list_agents_and_groups" -> "KaizenManas" to "Listed agents"
        "configure_agent_permissions" -> "Permissions" to "Updated policy"
        "search_web" -> "Web" to "Searched web"
        "session_search" -> "History" to "Searched chats"
        "todo_manage" -> "Tasks" to "Updated todos"
        "obsidian_list_notes" -> "Obsidian" to "Listed notes"
        "obsidian_read_note" -> "Obsidian" to "Read note"
        "obsidian_write_note" -> "Obsidian" to "Wrote note"
        "obsidian_move_note" -> "Obsidian" to "Moved note"
        "obsidian_delete_note" -> "Obsidian" to "Deleted note"
        "obsidian_search_vault" -> "Obsidian" to "Searched vault"
        "obsidian_list_backlinks" -> "Obsidian" to "Listed backlinks"
        "obsidian_daily_note" -> "Obsidian" to "Daily note"
        "obsidian_list_tags" -> "Obsidian" to "Listed tags"
        else -> "Tool" to rawName.replace('_', ' ').replaceFirstChar { it.uppercase() }
    }
}

private fun buildRunSummaryText(steps: List<ThinkingStep>): String {
    val labels = mutableListOf<String>()
    var commandCount = 0
    var fileCount = 0

    steps.forEach { step ->
        when (step) {
            is ThinkingStep.ToolStep -> {
                val name = step.tool.toolName
                when (name) {
                    "workspace_shell" -> commandCount++
                    "workspace_read_file", "workspace_write_file", "workspace_edit_file" -> fileCount++
                    "generate_image" -> labels.add("generated image")
                    "send_agent_dm" -> labels.add("messaged agent")
                    "search_web" -> labels.add("searched web")
                    else -> {
                        if (name.startsWith("mcp__")) {
                            val (server, _) = formatToolNameParts(name)
                            labels.add("used $server")
                        } else {
                            labels.add("used ${name.replace('_', ' ')}")
                        }
                    }
                }
            }
            is ThinkingStep.ServerToolStep -> {
                labels.add("used ${step.tool.toolName.replace('_', ' ')}")
            }
            else -> Unit
        }
    }

    val distinct = labels.distinct().toMutableList()
    if (commandCount > 0) {
        distinct.add(if (commandCount == 1) "ran a command" else "ran $commandCount commands")
    }
    if (fileCount > 0) {
        distinct.add(if (fileCount == 1) "edited a file" else "touched $fileCount files")
    }
    if (distinct.isEmpty()) return "Thought process"

    val shown = distinct.take(3)
    val extra = distinct.size - shown.size
    val joined = shown.joinToString(", ").replaceFirstChar { it.uppercase() }
    return if (extra > 0) "$joined, and $extra more step${if (extra == 1) "" else "s"}" else joined
}

private fun ThinkingStep.ToolStep.toFormatted(): FormattedToolStep {
    val (server, action) = formatToolNameParts(tool.toolName)
    val json = runCatching { me.rerere.rikkahub.utils.JsonInstant.parseToJsonElement(tool.input).jsonObjectOrNull }.getOrNull()
    val desc = json?.get("description")?.jsonPrimitive?.contentOrNull
        ?: json?.get("command")?.jsonPrimitive?.contentOrNull
        ?: json?.get("prompt")?.jsonPrimitive?.contentOrNull
        ?: json?.get("query")?.jsonPrimitive?.contentOrNull
        ?: json?.get("path")?.jsonPrimitive?.contentOrNull
        ?: json?.get("target_agent_name")?.jsonPrimitive?.contentOrNull
        ?: tool.input.take(120)

    val title = if (tool.toolName.startsWith("mcp__")) {
        "Used $server: $action"
    } else if (tool.toolName == "workspace_shell") {
        "Ran command"
    } else {
        "$server: $action"
    }

    val outputText = tool.output
        .filterIsInstance<UIMessagePart.Text>()
        .joinToString("\n\n") { it.text }
        .ifBlank { if (tool.isExecuted) "(Completed with no text output)" else "Running..." }

    return FormattedToolStep(
        title = title,
        subtitle = desc.trim().take(120),
        inputText = tool.input.ifBlank { "{}" },
        outputText = outputText,
        isCommand = tool.toolName == "workspace_shell",
        isSearch = tool.toolName.contains("search", ignoreCase = true),
    )
}

/**
 * Claude-style minimalist single-line inline tool run summary ("Used NiPlex MCP, ran 2 commands ›").
 * Tapping opens a frosted dark glass timeline sheet; tapping any tool step drills into full input/output.
 */
@Composable
fun KaizenToolRunTimelineRow(
    steps: List<ThinkingStep>,
    loading: Boolean,
    modifier: Modifier = Modifier,
) {
    val summaryText = remember(steps) { buildRunSummaryText(steps) }
    var showSheet by remember { mutableStateOf(false) }

    Surface(
        onClick = { showSheet = true },
        shape = RoundedCornerShape(999.dp),
        color = Color(0xFF141416).copy(alpha = 0.80f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.09f)),
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (loading) {
                DotLoading(size = 8.dp)
            }
            Text(
                text = "$summaryText  ›",
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFFD1D1D6),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f, fill = false)
                    .shimmer(isLoading = loading),
            )
        }
    }

    if (showSheet) {
        KaizenToolTimelineBottomSheet(
            summaryTitle = summaryText,
            steps = steps,
            onDismiss = { showSheet = false },
        )
    }
}

@Composable
private fun KaizenToolTimelineBottomSheet(
    summaryTitle: String,
    steps: List<ThinkingStep>,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Expanded,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )
    var selectedDetail by remember { mutableStateOf<FormattedToolStep?>(null) }

    ModalBottomSheet(
        sheetState = sheetState,
        onDismissRequest = onDismiss,
        containerColor = TimelineSheetBg,
    ) {
        if (selectedDetail != null) {
            val detail = selectedDetail!!
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 320.dp, max = 640.dp)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    IconButton(onClick = { selectedDetail = null }) {
                        Icon(
                            imageVector = HugeIcons.ArrowLeft01,
                            contentDescription = "Back",
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Text(
                        text = detail.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = TimelineCardBg,
                        border = BorderStroke(1.dp, TimelineBorder),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = "INPUT",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                letterSpacing = 0.8.sp,
                            )
                            Text(
                                text = detail.inputText,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                lineHeight = 18.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = TimelineCardBg,
                        border = BorderStroke(1.dp, TimelineBorder),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = "OUTPUT",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                letterSpacing = 0.8.sp,
                            )
                            Text(
                                text = detail.outputText,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                lineHeight = 18.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 240.dp, max = 560.dp)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = HugeIcons.Cancel01,
                            contentDescription = "Close",
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Text(
                        text = summaryTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    steps.forEach { step ->
                        when (step) {
                            is ThinkingStep.ReasoningStep -> {
                                val snippet = step.reasoning.reasoning.trim().lineSequence().firstOrNull().orEmpty().take(120)
                                if (snippet.isNotBlank()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 8.dp, vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f))
                                        )
                                        Text(
                                            text = snippet,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }

                            is ThinkingStep.ToolStep -> {
                                val formatted = remember(step.tool) { step.toFormatted() }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { selectedDetail = formatted }
                                        .padding(horizontal = 4.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = TimelineCardBg,
                                        border = BorderStroke(1.dp, TimelineBorder),
                                        modifier = Modifier.size(28.dp),
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = when {
                                                    formatted.isCommand -> HugeIcons.CommandLine
                                                    formatted.isSearch -> HugeIcons.Search01
                                                    else -> HugeIcons.Tools
                                                },
                                                contentDescription = null,
                                                modifier = Modifier.size(15.dp),
                                                tint = MaterialTheme.colorScheme.onSurface,
                                            )
                                        }
                                    }
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        Text(
                                            text = formatted.title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                        if (formatted.subtitle.isNotBlank()) {
                                            Text(
                                                text = formatted.subtitle,
                                                fontFamily = FontFamily.Monospace,
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "›",
                                        fontSize = 18.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }

                            is ThinkingStep.ServerToolStep -> {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 4.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Icon(
                                        imageVector = HugeIcons.Tools,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        text = "Used ${step.tool.toolName.replace('_', ' ')}",
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                }
                            }

                            is ThinkingStep.NoticeStep -> {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 8.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(7.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFF60A5FA))
                                    )
                                    Text(
                                        text = step.notice.title,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
