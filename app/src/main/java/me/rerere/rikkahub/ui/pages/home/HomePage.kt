package me.rerere.rikkahub.ui.pages.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.compose.collectAsLazyPagingItems
import kotlinx.coroutines.launch
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Add01
import me.rerere.hugeicons.stroke.BubbleChat
import me.rerere.hugeicons.stroke.Key01
import me.rerere.hugeicons.stroke.LookTop
import me.rerere.hugeicons.stroke.Pin
import me.rerere.hugeicons.stroke.Search01
import me.rerere.hugeicons.stroke.Settings03
import me.rerere.hugeicons.stroke.UserSettings01
import me.rerere.rikkahub.Screen
import me.rerere.rikkahub.data.agent.AgentGroup
import me.rerere.rikkahub.data.agent.DepartmentLogEntry
import me.rerere.rikkahub.data.agent.EscalationRequest
import me.rerere.rikkahub.data.agent.KaizenAgentHub
import me.rerere.rikkahub.data.datastore.SettingsStore
import me.rerere.rikkahub.data.model.Assistant
import me.rerere.rikkahub.data.model.agentVenvSlug
import me.rerere.rikkahub.data.model.resolvedUsername
import me.rerere.rikkahub.ui.context.LocalNavController
import me.rerere.rikkahub.ui.context.LocalSettings
import me.rerere.rikkahub.utils.navigateToChatPage
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.uuid.Uuid

// KaizenManas Pure AMOLED + Frosted Dark Glass Palette
private val AmoledBlack = Color(0xFF000000)
private val GlassSurface = Color(0xFF141416)
private val GlassSurfaceElevated = Color(0xFF1C1C20)
private val GlassBorder = Color.White.copy(alpha = 0.09f)
private val GlassBorderStrong = Color.White.copy(alpha = 0.16f)
private val TextPrimary = Color(0xFFF5F5F7)
private val TextSecondary = Color(0xFF8E8E93)
private val AccentGold = Color(0xFFF5A623)
private val AccentPaPurple = Color(0xFFC084FC)
private val AccentCyan = Color(0xFF38BDF8)

private val CharacterPalette = listOf(
    Color(0xFFFF4D6D), // Coral Pink
    Color(0xFF38BDF8), // Sky Blue
    Color(0xFF34D399), // Mint Emerald
    Color(0xFFA78BFA), // Soft Violet
    Color(0xFFFBBF24), // Warm Amber
    Color(0xFFFB7185), // Rose
    Color(0xFF60A5FA), // Cobalt
    Color(0xFF2DD4BF), // Teal
)

private val PresetDepartments = listOf("YouTube", "GitHub", "Researcher", "Coding", "Ops")

private enum class KaizenHomeTab(val label: String, val icon: ImageVector) {
    Chats("Chats", HugeIcons.BubbleChat),
    Agents("Org", HugeIcons.LookTop),
}

@Composable
fun HomePage(vm: HomeVM = koinViewModel()) {
    val navController = LocalNavController.current
    val settings = LocalSettings.current
    val settingsStore: SettingsStore = koinInject()
    val agentHub: KaizenAgentHub = koinInject()
    val scope = rememberCoroutineScope()

    var tab by rememberSaveable { mutableStateOf(KaizenHomeTab.Chats) }
    var showCreateSheet by rememberSaveable { mutableStateOf(false) }
    var showExecutiveLogsSheet by rememberSaveable { mutableStateOf(false) }

    val generatingIds by vm.generatingIds.collectAsStateWithLifecycle()
    val groups by agentHub.groups.collectAsStateWithLifecycle()
    val scheduledTasks by agentHub.scheduledTasks.collectAsStateWithLifecycle()
    val departmentLogs by agentHub.departmentLogs.collectAsStateWithLifecycle()
    val escalations by agentHub.escalations.collectAsStateWithLifecycle()
    val pendingEscalations = remember(escalations) { escalations.count { it.status == "PENDING" } }
    val selectedId = if (isHomeTwoPane()) navController.currentChat?.id else null

    val conversationListState = rememberLazyListState()
    val agentListState = rememberLazyListState()

    // Guarantee a single auto-created PA exists (cannot create another PA)
    LaunchedEffect(settings.assistants) {
        val paCount = settings.assistants.count { it.isPa }
        if (paCount == 0 && settings.assistants.isNotEmpty()) {
            settingsStore.update { current ->
                if (current.assistants.any { it.isPa }) current
                else {
                    val first = current.assistants.first()
                    val promoted = first.copy(
                        name = first.name.ifBlank { "Kaizen PA" },
                        username = "pa",
                        department = "Executive",
                        reportsToUsername = "",
                        isPa = true,
                        isPinned = true,
                        automationGoal = first.automationGoal.ifBlank {
                            "Top-level Personal Assistant — manages all Heads of Department, reviews hourly & major-decision logs, and schedules tasks."
                        },
                    )
                    current.copy(assistants = listOf(promoted) + current.assistants.drop(1))
                }
            }
        }
    }

    val paAgent = remember(settings.assistants) {
        settings.assistants.firstOrNull { it.isPa } ?: settings.assistants.firstOrNull()
    }
    val hodAgents = remember(settings.assistants, paAgent) {
        settings.assistants.filter { it.isLead && it.id != paAgent?.id }
    }
    val tier3Agents = remember(settings.assistants, paAgent, hodAgents) {
        val hodIds = hodAgents.map { it.id }.toSet()
        settings.assistants.filter { it.id != paAgent?.id && it.id !in hodIds }
    }
    val pinnedTier3 = remember(tier3Agents) {
        tier3Agents.filter { it.isPinned }
    }
    val pinnedGroups = remember(groups) {
        groups.filter { it.isPinned }
    }

    fun openGroupChat(group: AgentGroup) {
        val existingChatId = agentHub.conversationIdForGroup(group.id)?.let {
            runCatching { Uuid.parse(it) }.getOrNull()
        }
        val primaryMemberId = group.memberAgentIds.firstOrNull()?.let { raw ->
            runCatching { Uuid.parse(raw) }.getOrNull()
        } ?: paAgent?.id
        if (existingChatId != null) {
            navigateToChatPage(navController, chatId = existingChatId, assistantId = primaryMemberId)
        } else {
            val newChatId = Uuid.random()
            agentHub.bindConversationToGroup(newChatId.toString(), group.id)
            navigateToChatPage(navController, chatId = newChatId, assistantId = primaryMemberId)
        }
    }

    Scaffold(
        containerColor = AmoledBlack,
        contentColor = TextPrimary,
        topBar = {
            KaizenTopBar(
                onSearch = { navController.navigate(Screen.MessageSearch) },
                onCreate = { showCreateSheet = true },
                onBrandClick = {
                    paAgent?.let { navigateToChatPage(navController, assistantId = it.id) }
                        ?: navController.navigate(Screen.Profile)
                },
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(AmoledBlack)
                .padding(top = innerPadding.calculateTopPadding()),
        ) {
            AnimatedContent(
                targetState = tab,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "kaizen_home_tab",
            ) { currentTab ->
                when (currentTab) {
                    KaizenHomeTab.Chats -> {
                        val conversations = vm.conversations.collectAsLazyPagingItems()
                        Column(modifier = Modifier.fillMaxSize()) {
                            // Top Pinned Showcase: Singleton PA -> HODs (Swarm Leads) -> Pinned Groups -> Pinned Tier-3 Agents
                            KaizenPinnedShowcaseRow(
                                paAgent = paAgent,
                                hodAgents = hodAgents,
                                pinnedGroups = pinnedGroups,
                                pinnedAgents = pinnedTier3,
                                onOpenAgent = { assistant ->
                                    navigateToChatPage(navController, assistantId = assistant.id)
                                },
                                onOpenGroup = ::openGroupChat,
                                onAddNew = { showCreateSheet = true },
                            )

                            if (groups.isNotEmpty()) {
                                KaizenGroupStrip(
                                    groups = groups,
                                    assistants = settings.assistants,
                                    onOpenGroup = ::openGroupChat,
                                    onTogglePin = { agentHub.togglePinGroup(it.id) },
                                )
                            }

                            Box(modifier = Modifier.weight(1f)) {
                                ConversationsTab(
                                    conversations = conversations,
                                    generatingIds = generatingIds,
                                    selectedId = selectedId,
                                    settings = settings,
                                    listState = conversationListState,
                                    contentPadding = PaddingValues(bottom = 104.dp),
                                    onClick = { navigateToChatPage(navController, chatId = it.id) },
                                    onTogglePinned = vm::togglePinned,
                                    onRegenerateTitle = vm::regenerateTitle,
                                    onDelete = vm::deleteConversation,
                                )
                            }
                        }
                    }

                    KaizenHomeTab.Agents -> {
                        KaizenOrgDirectory(
                            paAgent = paAgent,
                            hodAgents = hodAgents,
                            tier3Agents = tier3Agents,
                            groups = groups,
                            scheduledTaskCount = scheduledTasks.count { it.enabled },
                            departmentLogCount = departmentLogs.size,
                    pendingEscalationCount = pendingEscalations,
                            listState = agentListState,
                            onChatAgent = { assistant ->
                                navigateToChatPage(navController, assistantId = assistant.id)
                            },
                            onConfigureAgent = { assistant ->
                                navController.navigate(Screen.AssistantDetail(id = assistant.id.toString()))
                            },
                            onOpenGroup = ::openGroupChat,
                            onTogglePinGroup = { agentHub.togglePinGroup(it.id) },
                            onOpenExecutiveLogs = { showExecutiveLogsSheet = true },
                            onCreateNew = { showCreateSheet = true },
                        )
                    }
                }
            }

            // Floating Frosted-Glass Bottom Navigation Pill
            KaizenBottomGlassNav(
                selectedTab = tab,
                generatingCount = generatingIds.size,
                onSelectTab = { tab = it },
                onOpenVault = { navController.navigate(Screen.SettingSecrets) },
                onOpenSettings = { navController.navigate(Screen.Setting) },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 14.dp),
            )
        }
    }

    if (showCreateSheet) {
        KaizenCreateSheet(
            assistants = settings.assistants,
            hodAgents = hodAgents,
            onDismiss = { showCreateSheet = false },
            onCreateAgent = { name, usernameInput, department, goal, isHod, isPinned ->
                val cleanDept = department.trim().ifBlank { "General" }
                val deptPrefix = cleanDept.replace(Regex("[^A-Za-z0-9]+"), "").ifBlank { "Swarm" }
                val nextSubIndex = tier3Agents.count { it.department.equals(cleanDept, ignoreCase = true) } + 1
                val cleanName = if (isHod) {
                    name.trim().ifBlank { "$cleanDept HOD" }
                } else {
                    "$deptPrefix-Sub-${nextSubIndex.toString().padStart(2, '0')}"
                }
                val cleanUsername = if (isHod) {
                    usernameInput.trim().removePrefix("@").ifBlank { cleanName }
                        .lowercase()
                        .replace(Regex("[^a-z0-9_]+"), "_")
                        .trim('_')
                        .let { if (it == "pa") "hod_pa" else it }
                } else {
                    "${deptPrefix.lowercase()}_sub_${nextSubIndex.toString().padStart(2, '0')}"
                }
                val matchingHod = hodAgents.firstOrNull { it.department.equals(cleanDept, ignoreCase = true) }
                val reportsTo = if (isHod) "pa" else (matchingHod?.resolvedUsername() ?: "pa")

                val newAssistant = Assistant(
                    name = cleanName,
                    username = cleanUsername,
                    department = cleanDept,
                    reportsToUsername = reportsTo,
                    automationGoal = goal.trim(),
                    systemPrompt = buildString {
                        if (isHod) {
                            append("You are $cleanName (@$cleanUsername), Head of Department (Swarm Lead) for the $cleanDept department in KaizenManas, reporting directly to @pa. ")
                            if (goal.isNotBlank()) append("Department mandate: ${goal.trim()}. ")
                            append("MANDATORY LOGGING: Call log_department_update every hour and immediately after any major decision to log what the user ordered, what your Tier-3 swarm agents are doing, and key decisions for @pa. ")
                            append("MANDATORY ESCALATION: Before any irreversible or dangerous action, call request_escalation_approval to ask @pa for permission/direction. Review escalations from your Tier-3 subordinates using list_pending_escalations and resolve_escalation_approval. ")
                            append("In Group Chats, assign tasks to Tier-3 agents by their @username.")
                        } else {
                            append("You are $cleanName (@$cleanUsername), a Tier-3 subordinate agent in the $cleanDept department reporting to @$reportsTo. ")
                            if (goal.isNotBlank()) append("Assigned subordinate role: ${goal.trim()}. ")
                            append("MANDATORY ESCALATION: Before any irreversible or dangerous action, call request_escalation_approval to ask your Head of Department (@$reportsTo) for permission first. Never execute destructive or irreversible operations without approval. ")
                            append("In Group Chats, coordinate with other agents using @username mentions.")
                        }
                    },
                    isPa = false, // PA is strictly singleton and auto-created
                    isLead = isHod,
                    isPinned = if (isHod) true else isPinned,
                    isolatedVenvEnabled = true,
                    shellGuardEnabled = true,
                )
                scope.launch {
                    settingsStore.update { current ->
                        current.copy(assistants = current.assistants + newAssistant)
                    }
                }
                showCreateSheet = false
                // User talks directly to HoDs; for Tier-3 subordinates, navigate to their HoD or let user observe
                if (isHod) {
                    navigateToChatPage(navController, assistantId = newAssistant.id)
                } else {
                    navigateToChatPage(navController, assistantId = matchingHod?.id ?: newAssistant.id)
                }
            },
            onCreateGroup = { groupName, memberIds, pinGroup ->
                val membersWithPa = (listOfNotNull(paAgent?.id?.toString()) + memberIds).distinct()
                val created = agentHub.createGroup(
                    name = groupName,
                    memberAgentIds = membersWithPa,
                    isPinned = pinGroup,
                )
                showCreateSheet = false
                openGroupChat(created)
            },
        )
    }

    if (showExecutiveLogsSheet) {
        KaizenExecutiveLogsSheet(
            logs = departmentLogs,
            escalations = escalations,
            onDismiss = { showExecutiveLogsSheet = false },
        )
    }
}

@Composable
private fun KaizenTopBar(
    onSearch: () -> Unit,
    onCreate: () -> Unit,
    onBrandClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(AmoledBlack)
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Surface(
            onClick = onSearch,
            shape = CircleShape,
            color = GlassSurface,
            border = BorderStroke(1.dp, GlassBorder),
            modifier = Modifier.size(44.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = HugeIcons.Search01,
                    contentDescription = "Search",
                    tint = TextPrimary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        Surface(
            onClick = onBrandClick,
            shape = CircleShape,
            color = GlassSurface,
            border = BorderStroke(1.dp, GlassBorderStrong),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(listOf(AccentCyan, AccentPaPurple))
                        ),
                )
                Text(
                    text = "KaizenManas",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.3.sp,
                    ),
                    color = TextPrimary,
                )
            }
        }

        Surface(
            onClick = onCreate,
            shape = CircleShape,
            color = GlassSurface,
            border = BorderStroke(1.dp, GlassBorder),
            modifier = Modifier.size(44.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = HugeIcons.Add01,
                    contentDescription = "New Agent or Group",
                    tint = TextPrimary,
                    modifier = Modifier.size(21.dp),
                )
            }
        }
    }
}

@Composable
private fun KaizenPinnedShowcaseRow(
    paAgent: Assistant?,
    hodAgents: List<Assistant>,
    pinnedGroups: List<AgentGroup>,
    pinnedAgents: List<Assistant>,
    onOpenAgent: (Assistant) -> Unit,
    onOpenGroup: (AgentGroup) -> Unit,
    onAddNew: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.Top,
    ) {
        if (paAgent != null) {
            PinnedShowcaseItem(
                label = paAgent.name.ifBlank { "Kaizen PA" },
                highlighted = true,
                onClick = { onOpenAgent(paAgent) },
            ) {
                KaizenCharacterAvatar(
                    seed = paAgent.id.toString(),
                    size = 58.dp,
                    isPaBadge = true,
                )
            }
        }

        hodAgents.forEach { hod ->
            PinnedShowcaseItem(
                label = hod.name.ifBlank { hod.department.ifBlank { "HOD" } },
                highlighted = true,
                onClick = { onOpenAgent(hod) },
            ) {
                KaizenCharacterAvatar(
                    seed = hod.id.toString(),
                    size = 58.dp,
                    showStarBadge = true,
                )
            }
        }

        pinnedGroups.forEach { group ->
            PinnedShowcaseItem(
                label = group.name,
                highlighted = false,
                onClick = { onOpenGroup(group) },
            ) {
                KaizenGroupClusterAvatar(
                    seeds = group.memberAgentIds.ifEmpty { listOf(group.id) },
                    size = 58.dp,
                )
            }
        }

        pinnedAgents.forEach { agent ->
            PinnedShowcaseItem(
                label = agent.name.ifBlank { "Agent" },
                highlighted = false,
                onClick = { onOpenAgent(agent) },
            ) {
                KaizenCharacterAvatar(
                    seed = agent.id.toString(),
                    size = 58.dp,
                )
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .width(68.dp)
                .clickable(onClick = onAddNew),
        ) {
            Box(
                modifier = Modifier
                    .size(58.dp)
                    .clip(CircleShape)
                    .background(GlassSurface)
                    .border(1.dp, GlassBorderStrong, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = HugeIcons.Add01,
                    contentDescription = "New Agent",
                    tint = TextSecondary,
                    modifier = Modifier.size(22.dp),
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = "New AI",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
    HorizontalDivider(
        color = Color.White.copy(alpha = 0.06f),
        thickness = 0.5.dp,
        modifier = Modifier.padding(top = 4.dp),
    )
}

@Composable
private fun PinnedShowcaseItem(
    label: String,
    highlighted: Boolean,
    onClick: () -> Unit,
    avatar: @Composable () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(68.dp)
            .clickable(onClick = onClick),
    ) {
        avatar()
        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (highlighted) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = if (highlighted) TextPrimary else TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun KaizenGroupStrip(
    groups: List<AgentGroup>,
    assistants: List<Assistant>,
    onOpenGroup: (AgentGroup) -> Unit,
    onTogglePin: (AgentGroup) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        groups.forEach { group ->
            val handles = group.memberAgentIds.mapNotNull { id ->
                assistants.firstOrNull { it.id.toString() == id }?.let { "@${it.resolvedUsername()}" }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenGroup(group) }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                KaizenGroupClusterAvatar(
                    seeds = group.memberAgentIds.ifEmpty { listOf(group.id) },
                    size = 46.dp,
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = group.name,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (handles.isNotEmpty()) {
                            handles.joinToString(" ")
                        } else {
                            group.description.ifBlank { "Multi-agent group chat" }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(onClick = { onTogglePin(group) }) {
                    Icon(
                        imageVector = HugeIcons.Pin,
                        contentDescription = "Pin Group",
                        tint = if (group.isPinned) AccentGold else TextSecondary.copy(alpha = 0.5f),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun KaizenOrgDirectory(
    paAgent: Assistant?,
    hodAgents: List<Assistant>,
    tier3Agents: List<Assistant>,
    groups: List<AgentGroup>,
    scheduledTaskCount: Int,
    departmentLogCount: Int,
    pendingEscalationCount: Int,
    listState: androidx.compose.foundation.lazy.LazyListState,
    onChatAgent: (Assistant) -> Unit,
    onConfigureAgent: (Assistant) -> Unit,
    onOpenGroup: (AgentGroup) -> Unit,
    onTogglePinGroup: (AgentGroup) -> Unit,
    onOpenExecutiveLogs: () -> Unit,
    onCreateNew: () -> Unit,
) {
    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        // Tier 1: Top PA (Executive)
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Tier 1 · Top PA",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = AccentPaPurple,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        onClick = onOpenExecutiveLogs,
                        shape = CircleShape,
                        color = GlassSurfaceElevated,
                        border = BorderStroke(
                            1.dp,
                            if (pendingEscalationCount > 0) AccentGold.copy(alpha = 0.7f) else AccentPaPurple.copy(alpha = 0.45f),
                        ),
                    ) {
                        Text(
                            text = if (pendingEscalationCount > 0) "Approvals ($pendingEscalationCount) · Logs ($departmentLogCount)" else "Feed ($departmentLogCount)",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = if (pendingEscalationCount > 0) AccentGold else AccentPaPurple,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                    Surface(
                        onClick = onCreateNew,
                        shape = CircleShape,
                        color = GlassSurfaceElevated,
                        border = BorderStroke(1.dp, GlassBorderStrong),
                    ) {
                        Text(
                            text = "+ Add",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = AccentCyan,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                }
            }
        }

        if (paAgent != null) {
            item(key = "pa_${paAgent.id}") {
                KaizenAgentRowCard(
                    assistant = paAgent,
                    badgeLabel = "PA · TOP",
                    badgeColor = AccentPaPurple,
                    borderColor = AccentPaPurple.copy(alpha = 0.50f),
                    subtitle = if (scheduledTaskCount > 0) {
                        "$scheduledTaskCount active schedules • $departmentLogCount HOD logs"
                    } else {
                        paAgent.automationGoal.ifBlank { "Manages all Heads of Department & scheduled tasks" }
                    },
                    onChat = { onChatAgent(paAgent) },
                    onConfigure = { onConfigureAgent(paAgent) },
                )
            }
        }

        // Tier 2: Heads of Department (Swarm Leads)
        item {
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Tier 2 · Heads of Department (${hodAgents.size})",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = AccentGold,
            )
        }

        items(hodAgents, key = { "hod_${it.id}" }) { hod ->
            val dept = hod.department.ifBlank { hod.name.ifBlank { "Department" } }
            KaizenAgentRowCard(
                assistant = hod,
                badgeLabel = "HOD · $dept",
                badgeColor = AccentGold,
                borderColor = AccentGold.copy(alpha = 0.35f),
                subtitle = hod.automationGoal.ifBlank {
                    "Logs hourly + major decisions to @pa • .venv: ${hod.agentVenvSlug()}"
                },
                onChat = { onChatAgent(hod) },
                onConfigure = { onConfigureAgent(hod) },
            )
        }

        // Tier 3: Swarm Agents
        item {
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Tier 3 · Swarm Agents (${tier3Agents.size})",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = TextSecondary,
            )
        }

        if (tier3Agents.isEmpty()) {
            item {
                Surface(
                    onClick = onCreateNew,
                    shape = RoundedCornerShape(16.dp),
                    color = GlassSurface,
                    border = BorderStroke(1.dp, GlassBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Tap + to spawn Tier-3 agents under YouTube, GitHub, Researcher, or a custom department.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        modifier = Modifier.padding(14.dp),
                    )
                }
            }
        } else {
            items(tier3Agents, key = { "t3_${it.id}" }) { agent ->
                val dept = agent.department.ifBlank { "General" }
                val boss = agent.reportsToUsername.ifBlank { "pa" }
                KaizenAgentRowCard(
                    assistant = agent,
                    badgeLabel = "SUBORDINATE · $dept",
                    badgeColor = AccentCyan,
                    borderColor = GlassBorder,
                    subtitle = "Reports to @$boss · Tap to observe live activity",
                    onChat = { onChatAgent(agent) },
                    onConfigure = { onConfigureAgent(agent) },
                )
            }
        }

        if (groups.isNotEmpty()) {
            item {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Group Chats (${groups.size})",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = TextPrimary,
                )
            }
            items(groups, key = { it.id }) { group ->
                Surface(
                    onClick = { onOpenGroup(group) },
                    shape = RoundedCornerShape(18.dp),
                    color = GlassSurface,
                    border = BorderStroke(1.dp, GlassBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        KaizenGroupClusterAvatar(
                            seeds = group.memberAgentIds.ifEmpty { listOf(group.id) },
                            size = 46.dp,
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = group.name,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = TextPrimary,
                            )
                            Text(
                                text = "${group.memberAgentIds.size} agents · @mention enabled · no reasoning",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                            )
                        }
                        IconButton(onClick = { onTogglePinGroup(group) }) {
                            Icon(
                                imageVector = HugeIcons.Pin,
                                contentDescription = "Pin",
                                tint = if (group.isPinned) AccentGold else TextSecondary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KaizenAgentRowCard(
    assistant: Assistant,
    badgeLabel: String,
    badgeColor: Color,
    borderColor: Color,
    subtitle: String,
    onChat: () -> Unit,
    onConfigure: () -> Unit,
) {
    Surface(
        onClick = onChat,
        shape = RoundedCornerShape(18.dp),
        color = GlassSurface,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            KaizenCharacterAvatar(
                seed = assistant.id.toString(),
                size = 48.dp,
                isPaBadge = assistant.isPa,
                showStarBadge = !assistant.isPa && assistant.isLead,
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = assistant.name.ifBlank { if (assistant.isPa) "Kaizen PA" else "Kaizen Agent" },
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "@${assistant.resolvedUsername()}",
                        style = MaterialTheme.typography.labelSmall,
                        color = AccentCyan,
                    )
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = badgeLabel,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = badgeColor,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onConfigure) {
                Icon(
                    imageVector = HugeIcons.UserSettings01,
                    contentDescription = "Agent Profile & Permissions",
                    tint = TextSecondary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun KaizenExecutiveLogsSheet(
    logs: List<DepartmentLogEntry>,
    escalations: List<EscalationRequest>,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val timeFmt = remember { SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()) }
    var feedTab by remember { mutableIntStateOf(if (escalations.any { it.status == "PENDING" }) 0 else 1) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = GlassSurface,
        contentColor = TextPrimary,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Executive Feed · Approvals & HOD Logs",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = TextPrimary,
            )
            PrimaryTabRow(
                selectedTabIndex = feedTab,
                containerColor = Color.Transparent,
                contentColor = TextPrimary,
            ) {
                Tab(
                    selected = feedTab == 0,
                    onClick = { feedTab = 0 },
                    text = { Text("Escalations (${escalations.size})") },
                )
                Tab(
                    selected = feedTab == 1,
                    onClick = { feedTab = 1 },
                    text = { Text("HOD Logs (${logs.size})") },
                )
            }
            if (feedTab == 0) {
                Text(
                    text = "Live approval chain: Tier-3 Agents ask their HoD, and HoDs ask @pa before irreversible or dangerous actions.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
                if (escalations.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = GlassSurfaceElevated,
                        border = BorderStroke(1.dp, GlassBorder),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "No escalation requests yet. When an agent or HoD asks permission for a risky action, it appears here live.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            modifier = Modifier.padding(14.dp),
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 420.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(escalations, key = { it.id }) { req ->
                            val statusColor = when (req.status) {
                                "APPROVED" -> Color(0xFF22C55E)
                                "DENIED" -> Color(0xFFEF4444)
                                else -> AccentGold
                            }
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = GlassSurfaceElevated,
                                border = BorderStroke(1.dp, statusColor.copy(alpha = 0.45f)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = "@${req.requesterUsername} → @${req.approverUsername} · ${req.status}",
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                            color = statusColor,
                                        )
                                        Text(
                                            text = timeFmt.format(Date(req.timestampMillis)),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextSecondary,
                                        )
                                    }
                                    Text(
                                        text = "Action: ${req.actionSummary}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextPrimary,
                                    )
                                    Text(
                                        text = "Risk: ${req.riskReason}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary,
                                    )
                                    if (req.decisionNote.isNotBlank()) {
                                        Text(
                                            text = "Decision: ${req.decisionNote}",
                                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                            color = statusColor,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else if (logs.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = GlassSurfaceElevated,
                    border = BorderStroke(1.dp, GlassBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "No department logs yet. Once YouTube, GitHub, Researcher, or another HOD runs tasks, their hourly & major-decision logs appear here.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        modifier = Modifier.padding(14.dp),
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(logs, key = { it.id }) { entry ->
                        val isDecision = entry.logType == "MAJOR_DECISION"
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = GlassSurfaceElevated,
                            border = BorderStroke(
                                1.dp,
                                if (isDecision) AccentGold.copy(alpha = 0.45f) else GlassBorder
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "${entry.department} (@${entry.hodUsername}) · ${if (isDecision) "DECISION" else "HOURLY"}",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = if (isDecision) AccentGold else AccentCyan,
                                    )
                                    Text(
                                        text = timeFmt.format(Date(entry.timestampMillis)),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary,
                                    )
                                }
                                Text(
                                    text = "User orders: ${entry.userOrdersSummary}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextPrimary,
                                )
                                Text(
                                    text = "Swarm: ${entry.swarmActivitySummary}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                )
                                if (entry.decisionDetails.isNotBlank()) {
                                    Text(
                                        text = "Decision: ${entry.decisionDetails}",
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                        color = AccentGold,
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

@Composable
private fun KaizenBottomGlassNav(
    selectedTab: KaizenHomeTab,
    generatingCount: Int,
    onSelectTab: (KaizenHomeTab) -> Unit,
    onOpenVault: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = CircleShape,
        color = GlassSurface.copy(alpha = 0.94f),
        border = BorderStroke(1.dp, GlassBorderStrong),
        shadowElevation = 12.dp,
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            KaizenNavPillItem(
                icon = HugeIcons.BubbleChat,
                label = "Chats",
                selected = selectedTab == KaizenHomeTab.Chats,
                badgeCount = generatingCount,
                onClick = { onSelectTab(KaizenHomeTab.Chats) },
            )
            KaizenNavPillItem(
                icon = HugeIcons.LookTop,
                label = "Org",
                selected = selectedTab == KaizenHomeTab.Agents,
                badgeCount = 0,
                onClick = { onSelectTab(KaizenHomeTab.Agents) },
            )
            KaizenNavPillItem(
                icon = HugeIcons.Key01,
                label = "Vault",
                selected = false,
                badgeCount = 0,
                onClick = onOpenVault,
            )
            KaizenNavPillItem(
                icon = HugeIcons.Settings03,
                label = "Settings",
                selected = false,
                badgeCount = 0,
                onClick = onOpenSettings,
            )
        }
    }
}

@Composable
private fun KaizenNavPillItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    badgeCount: Int,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) Color.White.copy(alpha = 0.14f) else Color.Transparent,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            BadgedBox(
                badge = {
                    if (badgeCount > 0) {
                        Badge(containerColor = AccentCyan, contentColor = AmoledBlack) {
                            Text(badgeCount.toString())
                        }
                    }
                },
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = if (selected) TextPrimary else TextSecondary,
                    modifier = Modifier.size(20.dp),
                )
            }
            if (selected) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = TextPrimary,
                )
            }
        }
    }
}

@Composable
fun KaizenCharacterAvatar(
    seed: String,
    size: Dp,
    showStarBadge: Boolean = false,
    isPaBadge: Boolean = false,
) {
    val hash = (seed.hashCode() and Int.MAX_VALUE)
    val color = CharacterPalette[hash % CharacterPalette.size]
    val shapeType = hash % 4

    Box(modifier = Modifier.size(size)) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = this.size.width
            val h = this.size.height
            when (shapeType) {
                0 -> drawRoundRect(
                    color = color,
                    topLeft = Offset(w * 0.08f, h * 0.08f),
                    size = Size(w * 0.84f, h * 0.84f),
                    cornerRadius = CornerRadius(w * 0.28f, h * 0.28f),
                )
                1 -> {
                    val path = Path().apply {
                        moveTo(w * 0.50f, h * 0.08f)
                        lineTo(w * 0.90f, h * 0.86f)
                        lineTo(w * 0.10f, h * 0.86f)
                        close()
                    }
                    drawPath(path, color = color)
                }
                2 -> drawCircle(color = color, radius = w * 0.44f, center = Offset(w * 0.5f, h * 0.5f))
                else -> drawRoundRect(
                    color = color,
                    topLeft = Offset(w * 0.06f, h * 0.16f),
                    size = Size(w * 0.88f, h * 0.72f),
                    cornerRadius = CornerRadius(w * 0.24f, h * 0.24f),
                )
            }
            val eyeY = h * 0.50f
            val eyeR = w * 0.105f
            val pupilR = w * 0.052f
            drawCircle(Color.White, radius = eyeR, center = Offset(w * 0.37f, eyeY))
            drawCircle(Color.White, radius = eyeR, center = Offset(w * 0.63f, eyeY))
            drawCircle(AmoledBlack, radius = pupilR, center = Offset(w * 0.38f, eyeY))
            drawCircle(AmoledBlack, radius = pupilR, center = Offset(w * 0.64f, eyeY))
        }

        if (isPaBadge || showStarBadge) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(size * 0.38f)
                    .clip(CircleShape)
                    .background(if (isPaBadge) AccentPaPurple else AccentGold)
                    .border(1.5.dp, AmoledBlack, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (isPaBadge) "PA" else "★",
                    color = AmoledBlack,
                    fontSize = if (isPaBadge) (size.value * 0.16f).sp else (size.value * 0.21f).sp,
                    fontWeight = FontWeight.ExtraBold,
                )
            }
        }
    }
}

@Composable
fun KaizenGroupClusterAvatar(
    seeds: List<String>,
    size: Dp,
) {
    val padded = (0 until 4).map { idx ->
        seeds.getOrElse(idx) { "group-slot-$idx-${seeds.firstOrNull().orEmpty()}" }
    }
    val cellSize = (size - 3.dp) / 2
    Column(
        modifier = Modifier.size(size),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            KaizenCharacterAvatar(seed = padded[0], size = cellSize)
            KaizenCharacterAvatar(seed = padded[1], size = cellSize)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            KaizenCharacterAvatar(seed = padded[2], size = cellSize)
            KaizenCharacterAvatar(seed = padded[3], size = cellSize)
        }
    }
}

@Composable
private fun KaizenCreateSheet(
    assistants: List<Assistant>,
    hodAgents: List<Assistant>,
    onDismiss: () -> Unit,
    onCreateAgent: (name: String, username: String, department: String, automationGoal: String, isHod: Boolean, isPinned: Boolean) -> Unit,
    onCreateGroup: (groupName: String, memberIds: List<String>, isPinned: Boolean) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedTab by remember { mutableIntStateOf(0) }

    var agentName by remember { mutableStateOf("") }
    var agentUsername by remember { mutableStateOf("") }
    var department by remember { mutableStateOf("YouTube") }
    var automationGoal by remember { mutableStateOf("") }
    var isHod by remember { mutableStateOf(false) }
    var isPinned by remember { mutableStateOf(true) }

    var groupName by remember { mutableStateOf("") }
    var pinGroup by remember { mutableStateOf(true) }
    val selectedMembers = remember { mutableStateListOf<String>() }

    val departmentChoices = remember(hodAgents) {
        (PresetDepartments + hodAgents.mapNotNull { it.department.takeIf(String::isNotBlank) }).distinct()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = GlassSurface,
        contentColor = TextPrimary,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            PrimaryTabRow(
                selectedTabIndex = selectedTab,
                containerColor = Color.Transparent,
                contentColor = TextPrimary,
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("New AI Agent") },
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("New Group Chat") },
                )
            }

            if (selectedTab == 0) {
                Text(
                    text = "What do you want to do or automate with this AI?",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = TextPrimary,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Tier 2 · Head of Department (★)", color = TextPrimary, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            if (isHod) "Custom name · Leads swarm, logs to @pa & approves subordinates" else "Tier-3 Subordinate · Auto-named under its HoD (not user-facing)",
                            color = TextSecondary,
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                    Switch(checked = isHod, onCheckedChange = { isHod = it })
                }
                if (isHod) {
                    OutlinedTextField(
                        value = agentName,
                        onValueChange = { agentName = it },
                        label = { Text("Head of Department name (customizable)") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = AccentCyan,
                            unfocusedBorderColor = GlassBorderStrong,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = agentUsername,
                        onValueChange = { agentUsername = it },
                        label = { Text("@username for GC mentions (optional)") },
                        prefix = { Text("@", color = AccentCyan) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = AccentCyan,
                            unfocusedBorderColor = GlassBorderStrong,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    val deptSlug = department.trim().replace(Regex("[^A-Za-z0-9]+"), "").ifBlank { "Swarm" }
                    val previewNum = (assistants.count { !it.isPa && !it.isLead && it.department.equals(department.trim(), ignoreCase = true) } + 1).toString().padStart(2, '0')
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = GlassSurfaceElevated,
                        border = BorderStroke(1.dp, GlassBorder),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                            Text(
                                text = "Auto-assigned Subordinate ID: $deptSlug-Sub-$previewNum",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = AccentCyan,
                            )
                            Text(
                                text = "Subordinate names are managed by their HoD — only PA and Heads of Department can be custom-named.",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                            )
                        }
                    }
                }
                // Department picker chips + custom input
                Text(
                    text = "Department / Swarm",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    departmentChoices.forEach { dept ->
                        FilterChip(
                            selected = department.equals(dept, ignoreCase = true),
                            onClick = { department = dept },
                            label = { Text(dept) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AccentGold.copy(alpha = 0.2f),
                                selectedLabelColor = AccentGold,
                            ),
                        )
                    }
                }
                OutlinedTextField(
                    value = department,
                    onValueChange = { department = it },
                    label = { Text("Or custom department name") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AccentCyan,
                        unfocusedBorderColor = GlassBorderStrong,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = automationGoal,
                    onValueChange = { automationGoal = it },
                    label = { Text("Automation goal & responsibilities") },
                    minLines = 2,
                    maxLines = 3,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AccentCyan,
                        unfocusedBorderColor = GlassBorderStrong,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Pin to top showcase", color = TextPrimary, style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = isPinned, onCheckedChange = { isPinned = it })
                }
                Button(
                    onClick = { onCreateAgent(agentName, agentUsername, department, automationGoal, isHod, isPinned) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = TextPrimary,
                        contentColor = AmoledBlack,
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                ) {
                    Text(
                        text = if (isHod) "Create Head of Department" else "Create Tier-3 Agent",
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            } else {
                Text(
                    text = "Create Multi-Agent Group Chat",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = TextPrimary,
                )
                OutlinedTextField(
                    value = groupName,
                    onValueChange = { groupName = it },
                    label = { Text("Group name (e.g. YouTube Swarm, GitHub Ops)") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AccentCyan,
                        unfocusedBorderColor = GlassBorderStrong,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = "Select member agents (use @username in GC to assign tasks)",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    assistants.forEach { assistant ->
                        val idStr = assistant.id.toString()
                        val picked = idStr in selectedMembers || assistant.isPa
                        FilterChip(
                            selected = picked,
                            onClick = {
                                if (!assistant.isPa) {
                                    if (idStr in selectedMembers) selectedMembers.remove(idStr)
                                    else selectedMembers.add(idStr)
                                }
                            },
                            label = { Text("@${assistant.resolvedUsername()}") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AccentCyan.copy(alpha = 0.2f),
                                selectedLabelColor = AccentCyan,
                            ),
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Pin group to top showcase", color = TextPrimary, style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = pinGroup, onCheckedChange = { pinGroup = it })
                }
                Button(
                    onClick = {
                        onCreateGroup(
                            groupName.ifBlank { "New Group Chat" },
                            selectedMembers.toList(),
                            pinGroup,
                        )
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = TextPrimary,
                        contentColor = AmoledBlack,
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                ) {
                    Text("Create Group Chat", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
