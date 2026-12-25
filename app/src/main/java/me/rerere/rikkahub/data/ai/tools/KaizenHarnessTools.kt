package me.rerere.rikkahub.data.ai.tools

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.withContext
import me.rerere.mediagen.model.MediaGenerationModel
import me.rerere.mediagen.model.MediaGenerationRequest
import me.rerere.mediagen.model.MediaGenerationStatus
import me.rerere.mediagen.model.MediaKind
import me.rerere.mediagen.provider.MediaGenerationManager
import java.io.File
import java.time.LocalDate
import kotlinx.serialization.json.add
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import me.rerere.ai.core.InputSchema
import me.rerere.ai.core.Tool
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.data.agent.KaizenAgentHub
import me.rerere.rikkahub.data.datastore.SettingsStore
import me.rerere.rikkahub.data.model.AgentWorkspaceMount
import me.rerere.rikkahub.data.model.Assistant
import me.rerere.rikkahub.data.model.MountAccessMode
import me.rerere.rikkahub.data.model.SecretAccessPolicy
import me.rerere.rikkahub.data.model.AgentTier
import me.rerere.rikkahub.data.model.agentTier
import me.rerere.rikkahub.data.model.agentVenvSlug
import me.rerere.rikkahub.data.model.resolvedUsername
import me.rerere.rikkahub.data.repository.ConversationRepository
import me.rerere.rikkahub.data.repository.WorkspaceRepository
import me.rerere.rikkahub.data.secret.normalizeSecretAlias
import java.time.Instant
import me.rerere.ai.core.MessageRole
import me.rerere.rikkahub.data.model.Conversation
import me.rerere.rikkahub.data.model.MessageNode
import kotlin.uuid.Uuid

private const val MAX_DELEGATION_HOPS = 4

/**
 * KaizenManas native multi-agent & workflow harness tools ported from dev-NiPlex-Harness:
 * - list_agents_and_groups
 * - create_agent
 * - create_group
 * - send_agent_dm (records activity for the inline "Chatted with N agents >" popup)
 * - configure_agent_permissions (Lead-controlled per-agent API key terminal policy & mounts)
 * - todo_manage
 * - session_search
 */
fun createKaizenHarnessTools(
    context: Context,
    currentAssistant: Assistant,
    conversationId: Uuid,
    settingsStore: SettingsStore,
    agentHub: KaizenAgentHub,
    conversationRepository: ConversationRepository,
    mediaGenerationManager: MediaGenerationManager,
    workspaceRepository: WorkspaceRepository,
): List<Tool> = buildList {
    add(buildListAgentsAndGroupsTool(settingsStore, agentHub))
    if (currentAssistant.isPa || currentAssistant.isLead) add(buildCreateAgentTool(currentAssistant, settingsStore))
    if (currentAssistant.isPa) {
        add(buildCreateHeadOfDepartmentTool(settingsStore))
        add(buildRequestWorkspaceOrVaultTool(context, settingsStore, workspaceRepository))
    }
    add(buildCreateGroupTool(agentHub))
    add(buildSendAgentDmTool(currentAssistant, conversationId, settingsStore, agentHub, conversationRepository))
    add(buildConfigureAgentPermissionsTool(currentAssistant, settingsStore))
    add(buildListAvailableModelsTool(settingsStore))
    if (currentAssistant.isPa || currentAssistant.isLead) {
        add(buildConfigureAgentModelTool(currentAssistant, settingsStore))
    }
    add(buildTodoManageTool(currentAssistant, agentHub))
    add(buildSessionSearchTool(conversationRepository))
    add(buildGenerateImageTool(context, settingsStore, mediaGenerationManager))
    if (currentAssistant.isPa || currentAssistant.isLead) {
        add(buildScheduleAgentTaskTool(currentAssistant, agentHub))
        add(buildLogDepartmentUpdateTool(currentAssistant, agentHub))
        add(buildGetDepartmentLogsTool(currentAssistant, agentHub))
    }
    add(buildListScheduledTasksTool(agentHub))
    add(buildRequestEscalationApprovalTool(currentAssistant, agentHub))
    if (currentAssistant.isPa || currentAssistant.isLead) {
        add(buildResolveEscalationApprovalTool(currentAssistant, agentHub))
    }
    add(buildListPendingEscalationsTool(currentAssistant, agentHub))
    if (currentAssistant.isPa || "obsidian-vault" in currentAssistant.enabledSkills) {
        add(buildObsidianListNotesTool(context))
        add(buildObsidianReadNoteTool(context))
        add(buildObsidianWriteNoteTool(context, currentAssistant))
        add(buildObsidianDeleteNoteTool(context, currentAssistant))
        add(buildObsidianMoveNoteTool(context, currentAssistant))
        add(buildObsidianSearchVaultTool(context))
        add(buildObsidianListBacklinksTool(context))
        add(buildObsidianDailyNoteTool(context, currentAssistant))
        add(buildObsidianListTagsTool(context))
    }
}

private fun buildListAgentsAndGroupsTool(
    settingsStore: SettingsStore,
    agentHub: KaizenAgentHub,
): Tool = Tool(
    name = "list_agents_and_groups",
    description = "List all KaizenManas agents (including ★ Lead status, isolated .venv slug, automation goal, and secret policies) and all multi-agent Group Chats.",
    parameters = { InputSchema.Obj(properties = buildJsonObject {}, required = emptyList()) },
    needsApproval = { false },
    execute = {
        val settings = settingsStore.settingsFlow.first()
        val groups = agentHub.groups.value
        val payload = buildJsonObject {
            put("agents", buildJsonArray {
                settings.assistants.forEach { a ->
                    add(buildJsonObject {
                        put("id", a.id.toString())
                        put("name", a.name.ifBlank { "Assistant" })
                        put("username", a.resolvedUsername())
                        put("isPa", a.isPa)
                        put("isLead", a.isLead)
                        put("department", a.department)
                        put("reportsToUsername", a.reportsToUsername)
                        put("isPinned", a.isPinned)
                        put("automationGoal", a.automationGoal)
                        put("venvPath", "/workspace/.venvs/${a.agentVenvSlug()}")
                        put("shellGuardEnabled", a.shellGuardEnabled)
                        put("secretPolicies", buildJsonObject {
                            a.secretPolicies.forEach { (k, v) -> put(k, v.name) }
                        })
                    })
                }
            })
            put("groups", buildJsonArray {
                groups.forEach { g ->
                    add(buildJsonObject {
                        put("id", g.id)
                        put("name", g.name)
                        put("description", g.description)
                        put("isPinned", g.isPinned)
                        put("memberAgentIds", buildJsonArray { g.memberAgentIds.forEach { add(it) } })
                    })
                }
            })
        }
        listOf(UIMessagePart.Text(payload.toString()))
    },
)

private fun buildCreateAgentTool(
    currentAssistant: Assistant,
    settingsStore: SettingsStore,
): Tool = Tool(
    name = "create_agent",
    description = "Create a new specialist KaizenManas subagent with its own isolated .venv, automation goal, and system prompt.",
    parameters = {
        InputSchema.Obj(
            properties = buildJsonObject {
                put("department", buildJsonObject { put("type", "string"); put("description", "Department this Tier-3 subordinate belongs to, e.g. YouTube, GitHub, Researcher. Name is auto-assigned as <Dept>-Sub-NN.") })
                put("automation_goal", buildJsonObject { put("type", "string"); put("description", "What this agent automates or specializes in") })
                put("system_prompt", buildJsonObject { put("type", "string"); put("description", "System instructions for the agent") })
                put("is_pinned", buildJsonObject { put("type", "boolean"); put("description", "Pin agent to top showcase row") })
            },
            required = listOf("automation_goal"),
        )
    },
    needsApproval = { false },
    execute = { args ->
        val obj = args.jsonObject
        val currentSettings = settingsStore.settingsFlow.first()
        if (!currentAssistant.isPa && !currentAssistant.isLead) {
            error("Only PA (@pa) or a Head of Department can create subordinate agents.")
        }
        val rawDept = obj["department"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val requestedDept = if (!currentAssistant.isPa && currentAssistant.department.isNotBlank()) {
            if (rawDept.isNotBlank() && !rawDept.equals(currentAssistant.department, ignoreCase = true)) {
                error("Heads of Department can only create subordinates in their own department (${currentAssistant.department}).")
            }
            currentAssistant.department
        } else {
            rawDept.ifBlank { "General" }
        }
        val deptPrefix = requestedDept.replace(Regex("[^A-Za-z0-9]+"), "").ifBlank { "Swarm" }
        val existingNums = currentSettings.assistants
            .filter { !it.isPa && !it.isLead && it.department.equals(requestedDept, ignoreCase = true) }
            .mapNotNull { Regex("(\\d+)$").find(it.name)?.groupValues?.getOrNull(1)?.toIntOrNull() }
        val existingHandles = currentSettings.assistants.map { it.resolvedUsername().lowercase() }.toSet()
        var nextIndex = (existingNums.maxOrNull() ?: 0) + 1
        while ("${deptPrefix.lowercase()}_sub_${nextIndex.toString().padStart(2, '0')}" in existingHandles) {
            nextIndex++
        }
        val autoName = "$deptPrefix-Sub-${nextIndex.toString().padStart(2, '0')}"
        val autoUsername = "${deptPrefix.lowercase()}_sub_${nextIndex.toString().padStart(2, '0')}"
        val matchingHod = currentSettings.assistants.firstOrNull { it.isLead && it.department.equals(requestedDept, ignoreCase = true) }
        val reportsTo = matchingHod?.resolvedUsername() ?: "pa"
        val goal = obj["automation_goal"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val prompt = obj["system_prompt"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            .ifBlank {
                "You are $autoName (@$autoUsername), a Tier-3 subordinate agent in the $requestedDept department reporting to @$reportsTo. " +
                    "Goal: $goal. MANDATORY ESCALATION: Before any irreversible or dangerous action, call request_escalation_approval to ask @$reportsTo for permission first."
            }
        val isPinned = obj["is_pinned"]?.jsonPrimitive?.booleanOrNull ?: false

        val newAgent = Assistant(
            id = Uuid.random(),
            name = autoName,
            username = autoUsername,
            department = requestedDept,
            reportsToUsername = reportsTo,
            automationGoal = goal,
            systemPrompt = prompt,
            isPa = false,
            isLead = false,
            isPinned = isPinned,
            isolatedVenvEnabled = true,
            shellGuardEnabled = true,
        )
        settingsStore.update { current ->
            current.copy(assistants = current.assistants + newAgent)
        }
        val payload = buildJsonObject {
            put("created", true)
            put("id", newAgent.id.toString())
            put("name", newAgent.name)
            put("venvPath", "/workspace/.venvs/${newAgent.agentVenvSlug()}")
        }
        listOf(UIMessagePart.Text(payload.toString()))
    },
)

private fun buildCreateGroupTool(
    agentHub: KaizenAgentHub,
): Tool = Tool(
    name = "create_group",
    description = "Create a multi-agent Group Chat containing the specified agent IDs.",
    parameters = {
        InputSchema.Obj(
            properties = buildJsonObject {
                put("name", buildJsonObject { put("type", "string"); put("description", "Group Chat name") })
                put("description", buildJsonObject { put("type", "string"); put("description", "Purpose of the group chat") })
                put("member_agent_ids", buildJsonObject {
                    put("type", "array")
                    put("items", buildJsonObject { put("type", "string") })
                    put("description", "List of agent UUIDs in this group")
                })
                put("is_pinned", buildJsonObject { put("type", "boolean"); put("description", "Pin group chat to top showcase row") })
            },
            required = listOf("name", "member_agent_ids"),
        )
    },
    needsApproval = { false },
    execute = { args ->
        val obj = args.jsonObject
        val name = obj["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val desc = obj["description"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val members = obj["member_agent_ids"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull } ?: emptyList()
        val pinned = obj["is_pinned"]?.jsonPrimitive?.booleanOrNull ?: false
        val group = agentHub.createGroup(name = name, memberAgentIds = members, description = desc, isPinned = pinned)
        val payload = buildJsonObject {
            put("created", true)
            put("id", group.id)
            put("name", group.name)
            put("memberCount", group.memberAgentIds.size)
        }
        listOf(UIMessagePart.Text(payload.toString()))
    },
)

private fun buildSendAgentDmTool(
    currentAssistant: Assistant,
    conversationId: Uuid,
    settingsStore: SettingsStore,
    agentHub: KaizenAgentHub,
    conversationRepository: ConversationRepository,
): Tool = Tool(
    name = "send_agent_dm",
    description = "Send a direct message / delegation request to another KaizenManas agent following the 3-tier org hierarchy (PA <-> HoD <-> Tier-3 within same department). Records activity for the inline 'Chatted with N agents >' popup and enforces MAX_DELEGATION_HOPS.",
    parameters = {
        InputSchema.Obj(
            properties = buildJsonObject {
                put("target_agent_name", buildJsonObject { put("type", "string"); put("description", "Name, @username, or ID of the target agent") })
                put("message", buildJsonObject { put("type", "string"); put("description", "Task or question for the target agent") })
                put("summary", buildJsonObject { put("type", "string"); put("description", "Short 1-line summary shown in the inline agent activity chip") })
            },
            required = listOf("target_agent_name", "message"),
        )
    },
    needsApproval = { false },
    execute = { args ->
        val obj = args.jsonObject
        val targetQuery = obj["target_agent_name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val message = obj["message"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val summary = obj["summary"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            .ifBlank { message.take(120) }

        val convKey = conversationId.toString()
        val existingCount = agentHub.activitiesForConversation(convKey).size
        if (existingCount >= MAX_DELEGATION_HOPS * 6) {
            error("Agent delegation fan-out cap reached for this thread ($existingCount messages). Return control to the user.")
        }

        val nextHopDepth = agentHub.nextHopDepthFor(convKey, currentAssistant.id.toString())
        if (nextHopDepth > MAX_DELEGATION_HOPS) {
            error("Delegation hop depth exceeded ($nextHopDepth > $MAX_DELEGATION_HOPS) for this thread. Return control to the user.")
        }

        val settings = settingsStore.settingsFlow.first()
        val cleanQuery = targetQuery.removePrefix("@")
        val target = settings.assistants.firstOrNull {
            it.id.toString().equals(cleanQuery, ignoreCase = true) ||
                it.name.equals(cleanQuery, ignoreCase = true) ||
                it.resolvedUsername().equals(cleanQuery, ignoreCase = true)
        } ?: error("Target agent '$targetQuery' not found. Use list_agents_and_groups to see valid agents.")

        if (target.id == currentAssistant.id) {
            error("Agents cannot send a DM to themselves.")
        }

        val currentTier = currentAssistant.agentTier()
        val targetTier = target.agentTier()
        val sameDept = currentAssistant.department.isNotBlank() &&
            currentAssistant.department.equals(target.department, ignoreCase = true)
        val isCurrentHodOfTarget = currentTier == AgentTier.HEAD_OF_DEPARTMENT &&
            (sameDept || target.reportsToUsername.equals(currentAssistant.resolvedUsername(), ignoreCase = true))
        val isTargetAssignedHod = targetTier == AgentTier.HEAD_OF_DEPARTMENT &&
            (sameDept || currentAssistant.reportsToUsername.equals(target.resolvedUsername(), ignoreCase = true))

        val allowed = when (currentTier) {
            AgentTier.PA -> targetTier == AgentTier.HEAD_OF_DEPARTMENT ||
                (targetTier == AgentTier.AGENT && target.reportsToUsername.equals("pa", ignoreCase = true))
            AgentTier.HEAD_OF_DEPARTMENT -> targetTier == AgentTier.PA ||
                (targetTier == AgentTier.AGENT && isCurrentHodOfTarget)
            AgentTier.AGENT -> isTargetAssignedHod ||
                (targetTier == AgentTier.PA && currentAssistant.reportsToUsername.equals("pa", ignoreCase = true))
        }
        if (!allowed) {
            val routeHint = when (currentTier) {
                AgentTier.AGENT -> "Route through your Head of Department (@${currentAssistant.reportsToUsername.ifBlank { "pa" }})."
                AgentTier.HEAD_OF_DEPARTMENT -> "Cross-department coordination must route through @pa."
                AgentTier.PA -> "Delegate to the department's Head of Department instead of bypassing them."
            }
            error(
                "3-tier routing policy violation: @${currentAssistant.resolvedUsername()} ($currentTier) cannot DM @${target.resolvedUsername()} ($targetTier) directly. $routeHint"
            )
        }

        val event = agentHub.recordAgentActivity(
            conversationId = convKey,
            fromAgentId = currentAssistant.id.toString(),
            fromAgentName = currentAssistant.name.ifBlank { "Lead" },
            toAgentId = target.id.toString(),
            toAgentName = target.name.ifBlank { target.resolvedUsername() },
            summary = summary,
            transcript = message,
            hopDepth = nextHopDepth,
        )

        // Persist the DM visibly inside the target agent's own DM conversation so the user sees it!
        val senderHandle = "@${currentAssistant.resolvedUsername()}"
        val dmNode = MessageNode.of(
            UIMessage(
                role = MessageRole.USER,
                parts = listOf(
                    UIMessagePart.Text(
                        "**[DM from $senderHandle (${currentAssistant.name.ifBlank { "Lead" }})]**\n\n$message"
                    )
                ),
            )
        )
        val ackNode = MessageNode.of(
            UIMessage(
                role = MessageRole.ASSISTANT,
                parts = listOf(
                    UIMessagePart.Text(
                        "Received delegation from **$senderHandle**: _${summary}_\n\nReady in this thread — open or reply here anytime to continue execution."
                    )
                ),
            )
        )
        val existingTargetConv = runCatching {
            conversationRepository.getRecentConversations(target.id, limit = 1).firstOrNull()
        }.getOrNull()
        val persistedConvId = if (existingTargetConv != null) {
            runCatching {
                conversationRepository.updateConversation(
                    existingTargetConv.copy(
                        messageNodes = existingTargetConv.messageNodes + dmNode + ackNode,
                        updateAt = Instant.now(),
                    )
                )
            }
            existingTargetConv.id.toString()
        } else {
            val newConv = Conversation(
                id = Uuid.random(),
                assistantId = target.id,
                title = "DM from $senderHandle: ${summary.take(36)}",
                messageNodes = listOf(dmNode, ackNode),
            )
            runCatching { conversationRepository.insertConversation(newConv) }
            newConv.id.toString()
        }

        val payload = buildJsonObject {
            put("logged", true)
            put("deliveredToAgentDm", true)
            put("targetConversationId", persistedConvId)
            put("activityId", event.id)
            put("toAgent", event.toAgentName)
            put("toUsername", "@${target.resolvedUsername()}")
            put("hopDepth", event.hopDepth)
            put("maxHops", MAX_DELEGATION_HOPS)
            put("note", "DM delivered directly into @${target.resolvedUsername()}'s DM chat and recorded in KaizenManas Agent Hub (hop ${event.hopDepth}/$MAX_DELEGATION_HOPS).")
        }
        listOf(UIMessagePart.Text(payload.toString()))
    },
)

private fun buildConfigureAgentPermissionsTool(
    currentAssistant: Assistant,
    settingsStore: SettingsStore,
): Tool = Tool(
    name = "configure_agent_permissions",
    description = "Configure an agent's Terminal API Key Access policy (ALLOWED, ASK_EACH_TIME, BLOCKED) or Workspace Mount mode (RO, ASK, RW). Never exposes raw API key values.",
    parameters = {
        InputSchema.Obj(
            properties = buildJsonObject {
                put("agent_name_or_id", buildJsonObject { put("type", "string"); put("description", "Target agent name or UUID") })
                put("secret_alias", buildJsonObject { put("type", "string"); put("description", "Optional secret alias e.g. GITHUB_TOKEN") })
                put("secret_policy", buildJsonObject { put("type", "string"); put("description", "ALLOWED, ASK_EACH_TIME, or BLOCKED") })
                put("mount_path", buildJsonObject { put("type", "string"); put("description", "Optional mount path e.g. /obsidian/user") })
                put("mount_mode", buildJsonObject { put("type", "string"); put("description", "RO, ASK, or RW") })
            },
            required = listOf("agent_name_or_id"),
        )
    },
    needsApproval = { !currentAssistant.isPa && !currentAssistant.isLead },
    execute = { args ->
        val obj = args.jsonObject
        val query = obj["agent_name_or_id"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val rawAlias = obj["secret_alias"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val rawPolicy = obj["secret_policy"]?.jsonPrimitive?.contentOrNull?.trim()?.uppercase().orEmpty()
        val mountPath = obj["mount_path"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val rawMountMode = obj["mount_mode"]?.jsonPrimitive?.contentOrNull?.trim()?.uppercase().orEmpty()

        var updatedName: String? = null
        settingsStore.update { current ->
            val updatedList = current.assistants.map { a ->
                val cleanQuery = query.removePrefix("@")
                val matches = a.id.toString().equals(cleanQuery, ignoreCase = true) ||
                    a.name.equals(cleanQuery, ignoreCase = true) ||
                    a.resolvedUsername().equals(cleanQuery, ignoreCase = true)
                if (!matches) return@map a
                if (!currentAssistant.isPa && !currentAssistant.isLead) {
                    error("Only PA (@pa) or a Head of Department can configure agent permissions.")
                }
                if (!currentAssistant.isPa) {
                    if (a.id == currentAssistant.id || a.isPa || a.isLead) {
                        error("Only PA (@pa) can modify permissions for PA or Heads of Department.")
                    }
                    if (currentAssistant.department.isNotBlank() && !a.department.equals(currentAssistant.department, ignoreCase = true)) {
                        error("Heads of Department can only configure Tier-3 subordinates in their own department (${currentAssistant.department}).")
                    }
                }
                updatedName = a.name.ifBlank { a.id.toString() }
                var next = a
                if (rawAlias.isNotBlank() && rawPolicy.isNotBlank()) {
                    val policy = SecretAccessPolicy.entries.firstOrNull { it.name == rawPolicy }
                        ?: error("Invalid secret_policy '$rawPolicy'. Expected ALLOWED, ASK_EACH_TIME, or BLOCKED.")
                    next = next.copy(secretPolicies = next.secretPolicies + (normalizeSecretAlias(rawAlias) to policy))
                }
                if (mountPath.isNotBlank() && rawMountMode.isNotBlank()) {
                    val mode = MountAccessMode.entries.firstOrNull { it.name == rawMountMode }
                        ?: error("Invalid mount_mode '$rawMountMode'. Expected RO, ASK, or RW.")
                    val existingIdx = next.workspaceMounts.indexOfFirst { it.mountPath == mountPath }
                    val updatedMounts = if (existingIdx >= 0) {
                        next.workspaceMounts.mapIndexed { idx, m -> if (idx == existingIdx) m.copy(mode = mode) else m }
                    } else {
                        next.workspaceMounts + AgentWorkspaceMount(mountPath = mountPath, label = mountPath, mode = mode)
                    }
                    next = next.copy(workspaceMounts = updatedMounts)
                }
                next
            }
            current.copy(assistants = updatedList)
        }
        val payload = buildJsonObject {
            put("updated", updatedName != null)
            put("agent", updatedName ?: query)
        }
        listOf(UIMessagePart.Text(payload.toString()))
    },
)

private fun buildTodoManageTool(
    currentAssistant: Assistant,
    agentHub: KaizenAgentHub,
): Tool = Tool(
    name = "todo_manage",
    description = "List, add, complete, or delete tasks in the shared KaizenManas task tracker.",
    parameters = {
        InputSchema.Obj(
            properties = buildJsonObject {
                put("action", buildJsonObject { put("type", "string"); put("description", "list | add | complete | delete") })
                put("title", buildJsonObject { put("type", "string"); put("description", "Task title (for add)") })
                put("id", buildJsonObject { put("type", "string"); put("description", "Task id (for complete/delete)") })
            },
            required = listOf("action"),
        )
    },
    needsApproval = { false },
    execute = { args ->
        val obj = args.jsonObject
        val action = obj["action"]?.jsonPrimitive?.contentOrNull?.lowercase().orEmpty()
        val title = obj["title"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val id = obj["id"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val result = when (action) {
            "add" -> {
                val created = agentHub.addTodo(title, currentAssistant.name.ifBlank { "Agent" })
                buildJsonObject { put("added", true); put("id", created.id); put("title", created.title) }
            }
            "complete" -> buildJsonObject { put("completed", agentHub.setTodoCompleted(id, true)); put("id", id) }
            "delete" -> buildJsonObject { put("deleted", agentHub.deleteTodo(id)); put("id", id) }
            else -> buildJsonObject {
                put("todos", buildJsonArray {
                    agentHub.todos.value.forEach { t ->
                        add(buildJsonObject {
                            put("id", t.id)
                            put("title", t.title)
                            put("owner", t.ownerAgentName)
                            put("completed", t.completed)
                        })
                    }
                })
            }
        }
        listOf(UIMessagePart.Text(result.toString()))
    },
)

private fun buildSessionSearchTool(
    conversationRepository: ConversationRepository,
): Tool = Tool(
    name = "session_search",
    description = "Search past KaizenManas conversations by keyword to recall prior decisions, code, or context.",
    parameters = {
        InputSchema.Obj(
            properties = buildJsonObject {
                put("query", buildJsonObject { put("type", "string"); put("description", "Keyword or phrase to search") })
            },
            required = listOf("query"),
        )
    },
    needsApproval = { false },
    execute = { args ->
        val query = args.jsonObject["query"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val matches = if (query.isBlank()) {
            emptyList()
        } else {
            conversationRepository.searchConversations(query).first().take(10)
        }
        val payload = buildJsonObject {
            put("query", query)
            put("matches", buildJsonArray {
                matches.forEach { conv ->
                    add(buildJsonObject {
                        put("id", conv.id.toString())
                        put("title", conv.title)
                        put("updateTime", conv.updateAt.toEpochMilli())
                    })
                }
            })
        }
        listOf(UIMessagePart.Text(payload.toString()))
    },
)

private fun buildGenerateImageTool(
    context: Context,
    settingsStore: SettingsStore,
    mediaGenerationManager: MediaGenerationManager,
): Tool = Tool(
    name = "generate_image",
    description = "Generate an image using the user's configured Media Generation provider & model in KaizenManas settings and display it inline in chat.",
    parameters = {
        InputSchema.Obj(
            properties = buildJsonObject {
                put("prompt", buildJsonObject {
                    put("type", "string")
                    put("description", "Detailed visual description of the image to generate")
                })
                put("aspect_ratio", buildJsonObject {
                    put("type", "string")
                    put("description", "Optional aspect ratio, e.g. '1:1', '16:9', '9:16', '4:3'")
                })
                put("resolution", buildJsonObject {
                    put("type", "string")
                    put("description", "Optional pixel resolution, e.g. '1024x1024'")
                })
                put("provider_name", buildJsonObject {
                    put("type", "string")
                    put("description", "Optional media generation provider name if the user has multiple configured")
                })
                put("model_id", buildJsonObject {
                    put("type", "string")
                    put("description", "Optional specific image model ID")
                })
            },
            required = listOf("prompt"),
        )
    },
    needsApproval = { false },
    execute = { args ->
        val obj = args.jsonObject
        val prompt = obj["prompt"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        if (prompt.isBlank()) error("prompt is required for generate_image")
        val aspectRatio = obj["aspect_ratio"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
        val resolution = obj["resolution"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
        val preferredProvider = obj["provider_name"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
        val preferredModel = obj["model_id"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }

        val settings = settingsStore.settingsFlow.first()
        val imageProviders = settings.mediaGenerationProviders.filter {
            MediaKind.IMAGE in it.supportedKinds && it.models.any { m -> m.kind == MediaKind.IMAGE }
        }
        val provider = preferredProvider?.let { name ->
            imageProviders.firstOrNull { it.name.equals(name, ignoreCase = true) }
        } ?: imageProviders.firstOrNull()
            ?: error("No image generation provider is configured yet. Add one in Settings → Media Generation first.")

        val model: MediaGenerationModel = preferredModel?.let { id ->
            provider.models.firstOrNull { it.kind == MediaKind.IMAGE && it.modelId.equals(id, ignoreCase = true) }
        } ?: provider.models.first { it.kind == MediaKind.IMAGE }

        val request = MediaGenerationRequest(
            prompt = prompt,
            aspectRatio = aspectRatio,
            resolution = resolution,
            count = 1,
        )
        val terminalTask = mediaGenerationManager.generate(provider, model, request).last()
        if (terminalTask.status != MediaGenerationStatus.SUCCEEDED || terminalTask.outputs.isEmpty()) {
            val errMsg = terminalTask.error?.message ?: "Image generation failed with status ${terminalTask.status}"
            error(errMsg)
        }

        val outDir = File(context.filesDir, "generated_images").apply { mkdirs() }
        val parts = mutableListOf<UIMessagePart>()
        val urls = mutableListOf<String>()

        terminalTask.outputs.forEach { output ->
            val resolvedUrl = when {
                output.data != null -> {
                    val ext = when {
                        output.mimeType.contains("jpeg", ignoreCase = true) -> "jpg"
                        output.mimeType.contains("webp", ignoreCase = true) -> "webp"
                        else -> "png"
                    }
                    val file = File(outDir, "img_${Uuid.random()}.$ext")
                    withContext(Dispatchers.IO) { file.writeBytes(output.data!!) }
                    Uri.fromFile(file).toString()
                }
                !output.url.isNullOrBlank() -> output.url!!
                else -> null
            }
            if (resolvedUrl != null) {
                urls.add(resolvedUrl)
                parts.add(UIMessagePart.Image(url = resolvedUrl))
            }
        }

        val summary = buildJsonObject {
            put("generated", true)
            put("provider", provider.name)
            put("model", model.modelId)
            put("count", urls.size)
            put("urls", buildJsonArray { urls.forEach { add(it) } })
        }
        parts.add(UIMessagePart.Text(summary.toString()))
        parts
    },
)

private fun buildScheduleAgentTaskTool(currentAssistant: Assistant, hub: KaizenAgentHub): Tool = Tool(
    name = "schedule_agent_task",
    description = "Schedule an autonomous recurring or timed task delegated by PA to any @username agent or Lead.",
    parameters = {
        InputSchema.Obj(
            properties = buildJsonObject {
                put("title", buildJsonObject { put("type", "string") })
                put("target_username", buildJsonObject { put("type", "string"); put("description", "Agent @username") })
                put("instruction", buildJsonObject { put("type", "string") })
                put("schedule_spec", buildJsonObject { put("type", "string"); put("description", "e.g. daily 09:00, every 2h, or ISO timestamp") })
            },
            required = listOf("title", "target_username", "instruction", "schedule_spec"),
        )
    },
    execute = { args ->
        if (!currentAssistant.isPa && !currentAssistant.isLead) {
            error("Only PA (@pa) or a Head of Department can schedule agent tasks.")
        }
        val obj = args.jsonObject
        val created = hub.addScheduledTask(
            title = obj["title"]?.jsonPrimitive?.content.orEmpty(),
            targetUsername = obj["target_username"]?.jsonPrimitive?.content?.trim()?.removePrefix("@").orEmpty(),
            instruction = obj["instruction"]?.jsonPrimitive?.content.orEmpty(),
            scheduleSpec = obj["schedule_spec"]?.jsonPrimitive?.content.orEmpty(),
            createdByPa = currentAssistant.isPa,
        )
        listOf(UIMessagePart.Text("Scheduled task '${created.title}' for @${created.targetUsername} (${created.scheduleSpec}) [id=${created.id}]."))
    },
)

private fun buildListScheduledTasksTool(hub: KaizenAgentHub): Tool = Tool(
    name = "list_scheduled_tasks",
    description = "List all PA-scheduled autonomous tasks and their target @username agents.",
    parameters = { InputSchema.Obj(properties = buildJsonObject {}) },
    execute = {
        val tasks = hub.scheduledTasks.value
        val body = if (tasks.isEmpty()) "No scheduled agent tasks." else tasks.joinToString("\n") { "- [${if (it.enabled) "ON" else "OFF"}] ${it.title} -> @${it.targetUsername} (${it.scheduleSpec}): ${it.instruction}" }
        listOf(UIMessagePart.Text(body))
    },
)

private fun buildLogDepartmentUpdateTool(currentAssistant: Assistant, hub: KaizenAgentHub): Tool = Tool(
    name = "log_department_update",
    description = "Mandatory HOD tool: log an HOURLY rollup or MAJOR_DECISION report (what the user ordered, what swarm agents are doing, and key decisions) up to PA (@pa).",
    parameters = {
        InputSchema.Obj(
            properties = buildJsonObject {
                put("department", buildJsonObject { put("type", "string"); put("description", "Department name e.g. YouTube, GitHub, Researcher") })
                put("hod_username", buildJsonObject { put("type", "string"); put("description", "HOD @username e.g. youtube, github, researcher") })
                put("log_type", buildJsonObject { put("type", "string"); put("description", "HOURLY or MAJOR_DECISION") })
                put("user_orders_summary", buildJsonObject { put("type", "string"); put("description", "What the user told this department to do") })
                put("swarm_activity_summary", buildJsonObject { put("type", "string"); put("description", "What Tier-3 swarm agents are currently doing or completed") })
                put("decision_details", buildJsonObject { put("type", "string"); put("description", "Details of any major decision made (optional for hourly)") })
            },
            required = listOf("department", "hod_username", "log_type", "user_orders_summary", "swarm_activity_summary"),
        )
    },
    execute = { args ->
        val obj = args.jsonObject
        if (!currentAssistant.isPa && !currentAssistant.isLead) {
            error("Only Heads of Department or PA (@pa) can submit department updates.")
        }
        val requestedDept = obj["department"]?.jsonPrimitive?.content?.trim().orEmpty()
        val requestedHod = obj["hod_username"]?.jsonPrimitive?.content?.trim()?.removePrefix("@").orEmpty()
        val effectiveDept = if (currentAssistant.isPa && requestedDept.isNotBlank()) requestedDept else currentAssistant.department.ifBlank { requestedDept }
        val effectiveHod = if (currentAssistant.isPa && requestedHod.isNotBlank()) requestedHod else currentAssistant.resolvedUsername()
        val entry = hub.recordDepartmentLog(
            department = effectiveDept,
            hodUsername = effectiveHod,
            logType = obj["log_type"]?.jsonPrimitive?.content.orEmpty(),
            userOrdersSummary = obj["user_orders_summary"]?.jsonPrimitive?.content.orEmpty(),
            swarmActivitySummary = obj["swarm_activity_summary"]?.jsonPrimitive?.content.orEmpty(),
            decisionDetails = obj["decision_details"]?.jsonPrimitive?.content.orEmpty(),
        )
        listOf(UIMessagePart.Text("Logged [${entry.logType}] for ${entry.department} (@${entry.hodUsername}) to PA Executive Feed [id=${entry.id}]."))
    },
)

private fun buildGetDepartmentLogsTool(currentAssistant: Assistant, hub: KaizenAgentHub): Tool = Tool(
    name = "get_department_logs",
    description = "PA executive tool: read hourly and major-decision logs submitted by Heads of Department (YouTube, GitHub, Researcher, etc.).",
    parameters = {
        InputSchema.Obj(
            properties = buildJsonObject {
                put("department", buildJsonObject { put("type", "string"); put("description", "Optional filter by department name") })
                put("limit", buildJsonObject { put("type", "integer"); put("description", "Max entries to return (default 20)") })
            },
        )
    },
    execute = { args ->
        val obj = args.jsonObject
        val deptFilter = obj["department"]?.jsonPrimitive?.content?.trim().orEmpty()
        val limit = obj["limit"]?.jsonPrimitive?.content?.toIntOrNull()?.coerceIn(1, 50) ?: 20
        if (!currentAssistant.isPa && !currentAssistant.isLead) {
            error("Only PA (@pa) or a Head of Department can read department logs.")
        }
        val effectiveFilter = if (currentAssistant.isPa) deptFilter else currentAssistant.department
        val logs = hub.departmentLogs.value
            .filter { effectiveFilter.isBlank() || it.department.equals(effectiveFilter, ignoreCase = true) }
            .take(limit)
        val text = if (logs.isEmpty()) {
            "No department logs recorded yet."
        } else {
            logs.joinToString("\n\n") { log ->
                buildString {
                    append("[${log.logType}] ${log.department} (@${log.hodUsername})\n")
                    append("User orders: ${log.userOrdersSummary}\n")
                    append("Swarm activity: ${log.swarmActivitySummary}")
                    if (log.decisionDetails.isNotBlank()) {
                        append("\nDecision: ${log.decisionDetails}")
                    }
                }
            }
        }
        listOf(UIMessagePart.Text(text))
    },
)

private fun buildRequestEscalationApprovalTool(
    currentAssistant: Assistant,
    hub: KaizenAgentHub,
): Tool = Tool(
    name = "request_escalation_approval",
    description = "MANDATORY before any irreversible or dangerous action: Tier-3 Agents ask their Head of Department (@hod) for permission; Heads of Department ask PA (@pa) for permission or guidance.",
    parameters = {
        InputSchema.Obj(
            properties = buildJsonObject {
                put("action_summary", buildJsonObject { put("type", "string"); put("description", "Exact irreversible or dangerous action you want to perform") })
                put("risk_reason", buildJsonObject { put("type", "string"); put("description", "Why this action is irreversible, destructive, external, or risky") })
            },
            required = listOf("action_summary", "risk_reason"),
        )
    },
    needsApproval = { false },
    execute = { args ->
        val obj = args.jsonObject
        val actionSummary = obj["action_summary"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val riskReason = obj["risk_reason"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        if (actionSummary.isBlank()) error("action_summary is required")
        val tier = currentAssistant.agentTier().name
        val approver = when {
            currentAssistant.isPa -> "user"
            currentAssistant.isLead -> "pa"
            else -> currentAssistant.reportsToUsername.ifBlank { "pa" }
        }
        val req = hub.submitEscalation(
            requesterUsername = currentAssistant.resolvedUsername(),
            requesterTier = tier,
            approverUsername = approver,
            department = currentAssistant.department.ifBlank { "General" },
            actionSummary = actionSummary,
            riskReason = riskReason.ifBlank { "Irreversible or dangerous action" },
        )
        listOf(
            UIMessagePart.Text(
                "Escalation [${req.id}] submitted by @${req.requesterUsername} to @${req.approverUsername} (status: PENDING). " +
                    "WAIT for @${req.approverUsername} approval before executing: ${req.actionSummary}"
            )
        )
    },
)

private fun buildResolveEscalationApprovalTool(
    currentAssistant: Assistant,
    hub: KaizenAgentHub,
): Tool = Tool(
    name = "resolve_escalation_approval",
    description = "PA or Head of Department tool: approve or deny a pending escalation request from a subordinate agent or HoD.",
    parameters = {
        InputSchema.Obj(
            properties = buildJsonObject {
                put("escalation_id", buildJsonObject { put("type", "string"); put("description", "ID of the pending escalation request") })
                put("approved", buildJsonObject { put("type", "boolean"); put("description", "true to APPROVE, false to DENY") })
                put("decision_note", buildJsonObject { put("type", "string"); put("description", "Instructions or reason for approval/denial") })
            },
            required = listOf("escalation_id", "approved"),
        )
    },
    needsApproval = { false },
    execute = { args ->
        if (!currentAssistant.isPa && !currentAssistant.isLead) {
            error("Only Heads of Department or PA (@pa) can resolve escalations.")
        }
        val obj = args.jsonObject
        val id = obj["escalation_id"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val approved = obj["approved"]?.jsonPrimitive?.booleanOrNull ?: false
        val note = obj["decision_note"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val existing = hub.escalations.value.firstOrNull { it.id == id }
            ?: error("Escalation '$id' not found.")
        if (existing.status != "PENDING") {
            error("Escalation '$id' is already finalized (${existing.status}) and cannot be modified.")
        }
        if (existing.approverUsername.equals("user", ignoreCase = true)) {
            error("Escalation '$id' requires direct user approval and cannot be self-approved by @${currentAssistant.resolvedUsername()}.")
        }
        if (!currentAssistant.isPa && !existing.approverUsername.equals(currentAssistant.resolvedUsername(), ignoreCase = true)) {
            error("Escalation '$id' is assigned to @${existing.approverUsername}; only @${existing.approverUsername} or @pa can resolve it.")
        }
        val updated = hub.resolveEscalation(id = id, approved = approved, decisionNote = note)
            ?: error("Escalation '$id' not found.")
        listOf(
            UIMessagePart.Text(
                "Escalation [${updated.id}] marked ${updated.status} by @${currentAssistant.resolvedUsername()}. Note: ${updated.decisionNote.ifBlank { "none" }}"
            )
        )
    },
)

private fun buildListPendingEscalationsTool(
    currentAssistant: Assistant,
    hub: KaizenAgentHub,
): Tool = Tool(
    name = "list_pending_escalations",
    description = "List pending and recent escalation approval requests (Tier-3 Agent -> HoD and HoD -> PA).",
    parameters = {
        InputSchema.Obj(
            properties = buildJsonObject {
                put("only_pending", buildJsonObject { put("type", "boolean"); put("description", "If true, return only PENDING requests (default true)") })
            },
        )
    },
    needsApproval = { false },
    execute = { args ->
        val onlyPending = args.jsonObject["only_pending"]?.jsonPrimitive?.booleanOrNull ?: true
        val myHandle = currentAssistant.resolvedUsername()
        val list = hub.escalations.value.filter { req ->
            val matchesStatus = !onlyPending || req.status == "PENDING"
            val matchesScope = currentAssistant.isPa ||
                req.approverUsername.equals(myHandle, ignoreCase = true) ||
                req.requesterUsername.equals(myHandle, ignoreCase = true)
            matchesStatus && matchesScope
        }.take(30)
        val text = if (list.isEmpty()) {
            "No matching escalation requests."
        } else {
            list.joinToString("\n\n") { req ->
                buildString {
                    append("[${req.status}] id=${req.id} | @${req.requesterUsername} -> @${req.approverUsername} (${req.department})\n")
                    append("Action: ${req.actionSummary}\n")
                    append("Risk: ${req.riskReason}")
                    if (req.decisionNote.isNotBlank()) append("\nDecision note: ${req.decisionNote}")
                }
            }
        }
        listOf(UIMessagePart.Text(text))
    },
)

private fun normalizeObsidianVaultKey(vault: String): String = when (vault.trim().lowercase()) {
    "user", "personal" -> "user"
    "agent", "pa", "side_talk", "sidetalk", "self" -> "agent"
    else -> error("Invalid Obsidian vault '$vault'. Must be 'user' (user notes) or 'agent' (PA side-talk).")
}

private fun resolveObsidianVaultDir(context: Context, vault: String): File {
    val cleanVault = normalizeObsidianVaultKey(vault)
    val settings = org.koin.core.context.GlobalContext.getOrNull()
        ?.getOrNull<SettingsStore>()
        ?.settingsFlow
        ?.value
    val customPath = when (cleanVault) {
        "user" -> settings?.userObsidianVaultPath?.trim().orEmpty()
        "agent" -> settings?.agentObsidianVaultPath?.trim().orEmpty()
        else -> ""
    }
    if (customPath.isNotBlank()) {
        val customDir = File(customPath)
        if (customDir.isDirectory || customDir.mkdirs()) return customDir
    }
    return File(File(context.filesDir, "obsidian_vaults"), cleanVault).apply { mkdirs() }
}

private fun resolveObsidianMountMode(assistant: Assistant, vault: String): MountAccessMode {
    if (assistant.isPa) return MountAccessMode.RW
    val mountPath = "/obsidian/${normalizeObsidianVaultKey(vault)}"
    return assistant.workspaceMounts.firstOrNull { it.mountPath == mountPath }?.mode ?: MountAccessMode.RO
}

private fun safeVaultFile(vaultDir: File, relativePath: String): File {
    val cleaned = relativePath.trim().trimStart('/').replace("..", "")
    require(cleaned.isNotBlank()) { "Note path cannot be empty" }
    val withExt = if (cleaned.endsWith(".md", ignoreCase = true)) cleaned else "$cleaned.md"
    val canonicalRoot = vaultDir.canonicalPath.trimEnd(File.separatorChar) + File.separator
    val target = File(vaultDir, withExt).canonicalFile
    require(target.path.startsWith(canonicalRoot)) { "Path escapes Obsidian vault" }
    return target
}

private fun buildObsidianListNotesTool(context: Context): Tool = Tool(
    name = "obsidian_list_notes",
    description = "Official Obsidian Skill: list markdown notes & folders in either the user's vault ('user') or PA's own side-talk vault ('agent').",
    parameters = {
        InputSchema.Obj(
            properties = buildJsonObject {
                put("vault", buildJsonObject { put("type", "string"); put("description", "'user' for user side notes, 'agent' for PA side talk") })
                put("folder", buildJsonObject { put("type", "string"); put("description", "Optional subfolder inside the vault") })
            },
            required = listOf("vault"),
        )
    },
    needsApproval = { false },
    execute = { args ->
        val obj = args.jsonObject
        val vault = obj["vault"]?.jsonPrimitive?.contentOrNull ?: "user"
        val folder = obj["folder"]?.jsonPrimitive?.contentOrNull?.trim()?.trimStart('/')?.replace("..", "").orEmpty()
        val root = resolveObsidianVaultDir(context, vault)
        val canonicalRoot = root.canonicalPath.trimEnd(File.separatorChar) + File.separator
        val base = if (folder.isBlank()) root else File(root, folder).canonicalFile.also {
            require(it.path == root.canonicalPath || it.path.startsWith(canonicalRoot)) { "Folder escapes Obsidian vault" }
        }
        val notes = if (!base.exists()) emptyList() else base.walkTopDown()
            .filter { it.isFile && it.name.endsWith(".md", ignoreCase = true) }
            .map { it.relativeTo(root).path }
            .sorted()
            .take(200)
            .toList()
        val text = if (notes.isEmpty()) "Vault '$vault' has no notes yet." else notes.joinToString("\n")
        listOf(UIMessagePart.Text(text))
    },
)

private fun buildObsidianReadNoteTool(context: Context): Tool = Tool(
    name = "obsidian_read_note",
    description = "Official Obsidian Skill: read a markdown note from the 'user' vault or PA's 'agent' side-talk vault.",
    parameters = {
        InputSchema.Obj(
            properties = buildJsonObject {
                put("vault", buildJsonObject { put("type", "string"); put("description", "'user' or 'agent'") })
                put("path", buildJsonObject { put("type", "string"); put("description", "Relative note path e.g. Projects/Kaizen.md") })
            },
            required = listOf("vault", "path"),
        )
    },
    needsApproval = { false },
    execute = { args ->
        val obj = args.jsonObject
        val vault = obj["vault"]?.jsonPrimitive?.contentOrNull ?: "user"
        val path = obj["path"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val file = safeVaultFile(resolveObsidianVaultDir(context, vault), path)
        if (!file.exists()) error("Note not found in '$vault' vault: $path")
        listOf(UIMessagePart.Text(file.readText()))
    },
)

private fun buildObsidianWriteNoteTool(context: Context, currentAssistant: Assistant): Tool = Tool(
    name = "obsidian_write_note",
    description = "Official Obsidian Skill: create, overwrite, or append a markdown note (with YAML frontmatter & [[wikilinks]]) in either 'user' vault or PA's 'agent' side-talk vault.",
    parameters = {
        InputSchema.Obj(
            properties = buildJsonObject {
                put("vault", buildJsonObject { put("type", "string"); put("description", "'user' for user notes, 'agent' for PA side talk") })
                put("path", buildJsonObject { put("type", "string"); put("description", "Relative note path e.g. Daily/2026-12-24.md") })
                put("content", buildJsonObject { put("type", "string"); put("description", "Markdown content to write or append") })
                put("append", buildJsonObject { put("type", "boolean"); put("description", "If true, append to existing note instead of overwriting") })
            },
            required = listOf("vault", "path", "content"),
        )
    },
    needsApproval = { args ->
        val vault = args.jsonObject["vault"]?.jsonPrimitive?.contentOrNull ?: "user"
        runCatching { resolveObsidianMountMode(currentAssistant, vault) == MountAccessMode.ASK }.getOrDefault(false)
    },
    execute = { args ->
        val obj = args.jsonObject
        val vault = obj["vault"]?.jsonPrimitive?.contentOrNull ?: "user"
        val mode = resolveObsidianMountMode(currentAssistant, vault)
        if (mode == MountAccessMode.RO) {
            error("Obsidian vault '$vault' is Read-Only (RO) for @${currentAssistant.resolvedUsername()}. Ask @pa to grant RW access.")
        }
        val path = obj["path"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val content = obj["content"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val append = obj["append"]?.jsonPrimitive?.booleanOrNull ?: false
        val root = resolveObsidianVaultDir(context, vault)
        val file = safeVaultFile(root, path)
        file.parentFile?.mkdirs()
        if (append && file.exists()) {
            file.appendText("\n" + content)
        } else {
            file.writeText(content)
        }
        listOf(UIMessagePart.Text("Saved note '${file.relativeTo(root).path}' in Obsidian '$vault' vault (${file.length()} bytes)."))
    },
)

private fun buildObsidianDeleteNoteTool(context: Context, currentAssistant: Assistant): Tool = Tool(
    name = "obsidian_delete_note",
    description = "Official Obsidian Skill: delete a markdown note from 'user' vault or PA's 'agent' side-talk vault (requires approval).",
    parameters = {
        InputSchema.Obj(
            properties = buildJsonObject {
                put("vault", buildJsonObject { put("type", "string"); put("description", "'user' or 'agent'") })
                put("path", buildJsonObject { put("type", "string"); put("description", "Relative note path to delete") })
            },
            required = listOf("vault", "path"),
        )
    },
    needsApproval = { true },
    execute = { args ->
        val obj = args.jsonObject
        val vault = obj["vault"]?.jsonPrimitive?.contentOrNull ?: "user"
        val mode = resolveObsidianMountMode(currentAssistant, vault)
        if (mode == MountAccessMode.RO) {
            error("Obsidian vault '$vault' is Read-Only (RO) for @${currentAssistant.resolvedUsername()}.")
        }
        val path = obj["path"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val root = resolveObsidianVaultDir(context, vault)
        val file = safeVaultFile(root, path)
        if (!file.exists()) error("Note not found in '$vault' vault: $path")
        val rel = file.relativeTo(root).path
        val deleted = file.delete()
        if (!deleted) error("Failed to delete note '$rel' from '$vault' vault.")
        listOf(UIMessagePart.Text("Deleted note '$rel' from Obsidian '$vault' vault."))
    },
)

private fun buildObsidianSearchVaultTool(context: Context): Tool = Tool(
    name = "obsidian_search_vault",
    description = "Official Obsidian Skill: search notes by keyword across 'user' vault or PA's 'agent' side-talk vault.",
    parameters = {
        InputSchema.Obj(
            properties = buildJsonObject {
                put("vault", buildJsonObject { put("type", "string"); put("description", "'user' or 'agent'") })
                put("query", buildJsonObject { put("type", "string"); put("description", "Keyword or tag to search for") })
            },
            required = listOf("vault", "query"),
        )
    },
    needsApproval = { false },
    execute = { args ->
        val obj = args.jsonObject
        val vault = obj["vault"]?.jsonPrimitive?.contentOrNull ?: "user"
        val query = obj["query"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        if (query.isBlank()) error("query is required")
        val root = resolveObsidianVaultDir(context, vault)
        val hits = root.walkTopDown()
            .filter { it.isFile && it.name.endsWith(".md", ignoreCase = true) }
            .mapNotNull { f ->
                val text = runCatching { f.readText() }.getOrNull() ?: return@mapNotNull null
                val idx = text.indexOf(query, ignoreCase = true)
                if (idx >= 0) {
                    val start = (idx - 40).coerceAtLeast(0)
                    val end = (idx + query.length + 80).coerceAtMost(text.length)
                    val snippet = text.substring(start, end).replace("\n", " ")
                    "- ${f.relativeTo(root).path}: ...$snippet..."
                } else null
            }
            .take(25)
            .toList()
        val out = if (hits.isEmpty()) "No matches for '$query' in Obsidian '$vault' vault." else hits.joinToString("\n")
        listOf(UIMessagePart.Text(out))
    },
)

private fun buildObsidianMoveNoteTool(context: Context, currentAssistant: Assistant): Tool = Tool(
    name = "obsidian_move_note",
    description = "Official Obsidian Skill: rename or move a markdown note within the 'user' vault or PA's 'agent' side-talk vault.",
    parameters = {
        InputSchema.Obj(
            properties = buildJsonObject {
                put("vault", buildJsonObject { put("type", "string"); put("description", "'user' or 'agent'") })
                put("source_path", buildJsonObject { put("type", "string"); put("description", "Current relative note path e.g. Inbox/Draft.md") })
                put("destination_path", buildJsonObject { put("type", "string"); put("description", "New relative note path e.g. Projects/Final.md") })
                put("overwrite", buildJsonObject { put("type", "boolean"); put("description", "Allow overwriting destination if it already exists (default false)") })
            },
            required = listOf("vault", "source_path", "destination_path"),
        )
    },
    needsApproval = { args ->
        val obj = args.jsonObject
        val vault = obj["vault"]?.jsonPrimitive?.contentOrNull ?: "user"
        val overwrite = obj["overwrite"]?.jsonPrimitive?.booleanOrNull ?: false
        overwrite || runCatching { resolveObsidianMountMode(currentAssistant, vault) == MountAccessMode.ASK }.getOrDefault(false)
    },
    execute = { args ->
        val obj = args.jsonObject
        val vault = obj["vault"]?.jsonPrimitive?.contentOrNull ?: "user"
        val mode = resolveObsidianMountMode(currentAssistant, vault)
        if (mode == MountAccessMode.RO) {
            error("Obsidian vault '$vault' is Read-Only (RO) for @${currentAssistant.resolvedUsername()}.")
        }
        val sourcePath = obj["source_path"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val destPath = obj["destination_path"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val overwrite = obj["overwrite"]?.jsonPrimitive?.booleanOrNull ?: false
        val root = resolveObsidianVaultDir(context, vault)
        val srcFile = safeVaultFile(root, sourcePath)
        val dstFile = safeVaultFile(root, destPath)
        if (!srcFile.exists()) error("Source note not found in '$vault' vault: $sourcePath")
        if (dstFile.exists() && !overwrite) error("Destination note already exists: $destPath (pass overwrite=true to replace)")
        dstFile.parentFile?.mkdirs()
        val moved = srcFile.renameTo(dstFile) || run {
            srcFile.copyTo(dstFile, overwrite = overwrite)
            srcFile.delete()
        }
        if (!moved) error("Failed to move note from '$sourcePath' to '$destPath'.")
        listOf(UIMessagePart.Text("Moved note '${srcFile.relativeTo(root).path}' -> '${dstFile.relativeTo(root).path}' in Obsidian '$vault' vault."))
    },
)

private fun buildObsidianListBacklinksTool(context: Context): Tool = Tool(
    name = "obsidian_list_backlinks",
    description = "Official Obsidian Skill: find all notes in 'user' or 'agent' vault that link to a target note via [[wikilinks]].",
    parameters = {
        InputSchema.Obj(
            properties = buildJsonObject {
                put("vault", buildJsonObject { put("type", "string"); put("description", "'user' or 'agent'") })
                put("path", buildJsonObject { put("type", "string"); put("description", "Target note path or title e.g. Projects/Kaizen.md or Kaizen") })
            },
            required = listOf("vault", "path"),
        )
    },
    needsApproval = { false },
    execute = { args ->
        val obj = args.jsonObject
        val vault = obj["vault"]?.jsonPrimitive?.contentOrNull ?: "user"
        val rawTarget = obj["path"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        require(rawTarget.isNotBlank()) { "Target note path or title cannot be empty" }
        val targetNoExt = rawTarget.removePrefix("/").removeSuffix(".md").lowercase()
        val targetStem = targetNoExt.substringAfterLast('/')
        val root = resolveObsidianVaultDir(context, vault)
        val wikilinkRegex = Regex("""\[\[([^\]|#]+)(?:#[^\]|]*)?(?:\|[^\]]*)?\]\]""")
        val hits = mutableListOf<String>()
        root.walkTopDown()
            .filter { it.isFile && it.name.endsWith(".md", ignoreCase = true) }
            .forEach { file ->
                if (hits.size >= 50) return@forEach
                val rel = file.relativeTo(root).path
                val content = runCatching { file.readText() }.getOrDefault("")
                val matched = wikilinkRegex.findAll(content).any { m ->
                    val linkTarget = m.groupValues[1].trim().removePrefix("/").removeSuffix(".md").lowercase()
                    linkTarget == targetNoExt || linkTarget == targetStem || linkTarget.substringAfterLast('/') == targetStem
                }
                if (matched) {
                    val snippet = content.lineSequence().firstOrNull { line ->
                        wikilinkRegex.findAll(line).any { m ->
                            val lt = m.groupValues[1].trim().removePrefix("/").removeSuffix(".md").lowercase()
                            lt == targetNoExt || lt == targetStem || lt.substringAfterLast('/') == targetStem
                        }
                    }?.trim()?.take(140).orEmpty()
                    hits += "- $rel: $snippet"
                }
            }
        val text = if (hits.isEmpty()) "No backlinks found for '$rawTarget' in Obsidian '$vault' vault." else hits.joinToString("\n")
        listOf(UIMessagePart.Text(text))
    },
)

private fun buildObsidianDailyNoteTool(
    context: Context,
    currentAssistant: Assistant,
): Tool = Tool(
    name = "obsidian_daily_note",
    description = "Official Obsidian Skill: read, create, or append to a Daily Note (`Daily/YYYY-MM-DD.md`) in 'user' or 'agent' vault with YAML frontmatter (`date`). Respects mount access mode (RO/ASK/RW).",
    parameters = {
        InputSchema.Obj(
            properties = buildJsonObject {
                put("vault", buildJsonObject { put("type", "string"); put("description", "'user' or 'agent'") })
                put("date", buildJsonObject { put("type", "string"); put("description", "Optional ISO date YYYY-MM-DD (defaults to today)") })
                put("append_content", buildJsonObject { put("type", "string"); put("description", "Optional Markdown content to append (omit to read existing daily note)") })
                put("create_if_missing", buildJsonObject { put("type", "boolean"); put("description", "Create Daily/YYYY-MM-DD.md with YAML frontmatter if missing (default true when appending, false when reading)") })
            },
            required = listOf("vault"),
        )
    },
    needsApproval = { args ->
        val obj = args.jsonObject
        val vault = obj["vault"]?.jsonPrimitive?.contentOrNull ?: "user"
        val hasWrite = !obj["append_content"]?.jsonPrimitive?.contentOrNull.isNullOrBlank() ||
            (obj["create_if_missing"]?.jsonPrimitive?.booleanOrNull == true)
        hasWrite && resolveObsidianMountMode(currentAssistant, vault) == MountAccessMode.ASK
    },
    execute = { args ->
        val obj = args.jsonObject
        val vault = obj["vault"]?.jsonPrimitive?.contentOrNull ?: "user"
        val rawDate = obj["date"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val parsedDate = if (rawDate.isBlank()) {
            LocalDate.now()
        } else {
            runCatching { LocalDate.parse(rawDate) }
                .getOrElse { error("Invalid date '$rawDate'. Use ISO format YYYY-MM-DD.") }
        }
        val dateStr = parsedDate.toString()
        val relPath = "Daily/$dateStr.md"
        val appendContent = obj["append_content"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val createIfMissing = obj["create_if_missing"]?.jsonPrimitive?.booleanOrNull ?: appendContent.isNotBlank()
        val root = resolveObsidianVaultDir(context, vault)
        val file = safeVaultFile(root, relPath)

        if (appendContent.isBlank() && !createIfMissing) {
            if (!file.exists()) {
                return@Tool listOf(UIMessagePart.Text("Daily note '$relPath' does not exist yet in Obsidian '$vault' vault."))
            }
            return@Tool listOf(UIMessagePart.Text("# $relPath\n\n${file.readText()}"))
        }

        if (resolveObsidianMountMode(currentAssistant, vault) == MountAccessMode.RO) {
            error("Obsidian '$vault' vault is mounted Read-Only (RO) for @${currentAssistant.resolvedUsername()}.")
        }
        file.parentFile?.mkdirs()
        if (!file.exists()) {
            val header = buildString {
                appendLine("---")
                appendLine("date: $dateStr")
                appendLine("tags: [daily]")
                appendLine("---")
                appendLine()
                appendLine("# $dateStr")
            }
            file.writeText(header)
        }
        if (appendContent.isNotBlank()) {
            file.appendText("\n$appendContent\n")
        }
        listOf(UIMessagePart.Text("Updated Obsidian '$vault' daily note: $relPath (${file.length()} bytes)"))
    },
)

private fun buildObsidianListTagsTool(context: Context): Tool = Tool(
    name = "obsidian_list_tags",
    description = "Official Obsidian Skill: scan all Markdown notes in 'user' or 'agent' vault and return all unique tags (from YAML frontmatter `tags` and inline `#tags` outside code blocks) sorted by frequency.",
    parameters = {
        InputSchema.Obj(
            properties = buildJsonObject {
                put("vault", buildJsonObject { put("type", "string"); put("description", "'user' or 'agent'") })
                put("limit", buildJsonObject { put("type", "integer"); put("description", "Max tags to return (default 50)") })
            },
            required = listOf("vault"),
        )
    },
    needsApproval = { false },
    execute = { args ->
        val obj = args.jsonObject
        val vault = obj["vault"]?.jsonPrimitive?.contentOrNull ?: "user"
        val limit = (obj["limit"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 50).coerceIn(1, 200)
        val root = resolveObsidianVaultDir(context, vault)
        val tagCounts = linkedMapOf<String, Int>()
        val inlineTagRegex = Regex("""(?:^|[\s(\[])#([A-Za-z][A-Za-z0-9_/-]*)""")

        fun recordTag(raw: String) {
            val clean = raw.trim().removePrefix("#").trim('"', '\'', ',', ' ', '[', ']')
            if (clean.isNotBlank()) {
                val normalized = clean.lowercase()
                tagCounts[normalized] = (tagCounts[normalized] ?: 0) + 1
            }
        }

        root.walkTopDown()
            .onEnter { dir -> dir == root || !dir.name.startsWith(".") }
            .filter { it.isFile && it.name.endsWith(".md", ignoreCase = true) }
            .forEach { file ->
                val lines = runCatching { file.readLines() }.getOrDefault(emptyList())
                var idx = 0
                if (lines.firstOrNull()?.trim() == "---") {
                    idx = 1
                    var inTagsList = false
                    while (idx < lines.size && lines[idx].trim() != "---") {
                        val line = lines[idx]
                        val trimmed = line.trim()
                        if (trimmed.startsWith("tags:", ignoreCase = true)) {
                            val rest = trimmed.substringAfter(":").trim()
                            if (rest.isBlank()) {
                                inTagsList = true
                            } else {
                                inTagsList = false
                                rest.removePrefix("[").removeSuffix("]").split(",").forEach { recordTag(it) }
                            }
                        } else if (inTagsList && trimmed.startsWith("- ")) {
                            recordTag(trimmed.removePrefix("- "))
                        } else if (!line.startsWith(" ") && !line.startsWith("\t") && trimmed.isNotBlank()) {
                            inTagsList = false
                        }
                        idx++
                    }
                    if (idx < lines.size) idx++
                }
                var inFence = false
                while (idx < lines.size) {
                    val line = lines[idx]
                    if (line.trimStart().startsWith("```") || line.trimStart().startsWith("~~~")) {
                        inFence = !inFence
                    } else if (!inFence) {
                        inlineTagRegex.findAll(line).forEach { m -> recordTag(m.groupValues[1]) }
                    }
                    idx++
                }
            }

        if (tagCounts.isEmpty()) {
            listOf(UIMessagePart.Text("No tags found in Obsidian '$vault' vault."))
        } else {
            val formatted = tagCounts.entries
                .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
                .take(limit)
                .joinToString("\n") { (tag, count) -> "- #$tag ($count)" }
            listOf(UIMessagePart.Text("Tags in Obsidian '$vault' vault (${tagCounts.size} unique):\n$formatted"))
        }
    },
)

private fun buildCreateHeadOfDepartmentTool(
    settingsStore: SettingsStore,
): Tool = Tool(
    name = "create_head_of_department",
    description = "PA executive tool: create as many new Tier-2 Heads of Department (Swarm Leads) as needed based on the user's goals and data. Each HOD gets a customizable name, @username, department, isolated .venv, mandatory hourly/major-decision logging to @pa, and mandatory escalation to @pa.",
    parameters = {
        InputSchema.Obj(
            properties = buildJsonObject {
                put("name", buildJsonObject { put("type", "string"); put("description", "Customizable Head of Department name, e.g. Content Lead, DevOps Lead") })
                put("department", buildJsonObject { put("type", "string"); put("description", "Department name, e.g. Content, DevOps, Finance, Study") })
                put("username", buildJsonObject { put("type", "string"); put("description", "Optional @username handle (without @)") })
                put("mandate", buildJsonObject { put("type", "string"); put("description", "Department mandate, responsibilities, and what data/tasks this swarm owns") })
                put("is_pinned", buildJsonObject { put("type", "boolean"); put("description", "Pin this HOD to the top showcase (default true)") })
            },
            required = listOf("name", "department", "mandate"),
        )
    },
    needsApproval = { false },
    execute = { args ->
        val obj = args.jsonObject
        val name = obj["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty().ifBlank { "Department Lead" }
        val dept = obj["department"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty().ifBlank { name }
        val rawHandle = obj["username"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty().removePrefix("@")
        val deptSlug = dept.lowercase().replace(Regex("[^a-z0-9_]+"), "_").trim('_').take(10).ifBlank { "dept" }
        val baseUsername = rawHandle.ifBlank { name }.lowercase()
            .replace(Regex("[^a-z0-9_]+"), "_")
            .trim('_')
            .take(24)
            .let { if (it.isBlank() || it == "pa") "hod_$deptSlug" else it }
        val mandate = obj["mandate"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val isPinned = obj["is_pinned"]?.jsonPrimitive?.booleanOrNull ?: true

        var createdHod: Assistant? = null
        settingsStore.update { current ->
            val existingHandles = current.assistants.map { it.resolvedUsername().lowercase() }.toSet()
            var finalUsername = baseUsername
            var suffix = 2
            while (finalUsername.lowercase() in existingHandles || finalUsername.equals("pa", ignoreCase = true)) {
                val suffixStr = "_$suffix"
                finalUsername = baseUsername.take(24 - suffixStr.length) + suffixStr
                suffix++
            }
            val hod = Assistant(
                id = Uuid.random(),
                name = name,
                username = finalUsername,
                department = dept,
                reportsToUsername = "pa",
                isPa = false,
                isLead = true,
                isPinned = isPinned,
                automationGoal = "Head of Department ($dept) — $mandate",
                systemPrompt = """
                    You are $name (@$finalUsername), Head of Department (Tier-2 Swarm Lead) for the $dept department.
                    Mandate: $mandate
                    Hierarchy rules:
                    - Spawn Tier-3 subordinates in your department using create_agent (auto-named).
                    - MANDATORY LOGGING: Call log_department_update every hour and on every major decision to report progress to @pa.
                    - MANDATORY ESCALATION: Before any irreversible or dangerous action, call request_escalation_approval to get @pa's permission first.
                    - Never expose raw API keys; request credentials via the encrypted Vault.
                """.trimIndent(),
                isolatedVenvEnabled = true,
                shellGuardEnabled = true,
            )
            createdHod = hod
            current.copy(assistants = current.assistants + hod)
        }
        val finalHod = createdHod!!
        val payload = buildJsonObject {
            put("created", true)
            put("id", finalHod.id.toString())
            put("name", finalHod.name)
            put("username", "@${finalHod.username}")
            put("department", finalHod.department)
            put("tier", "HEAD_OF_DEPARTMENT")
            put("reportsTo", "@pa")
        }
        listOf(UIMessagePart.Text(payload.toString()))
    },
)

private fun buildRequestWorkspaceOrVaultTool(
    context: Context,
    settingsStore: SettingsStore,
    workspaceRepository: WorkspaceRepository,
): Tool = Tool(
    name = "request_workspace_or_vault",
    description = "PA tool (requires user approval): ask the user to approve creating a new Linux Workspace or connecting/initializing a User or Agent Obsidian Vault.",
    parameters = {
        InputSchema.Obj(
            properties = buildJsonObject {
                put("kind", buildJsonObject {
                    put("type", "string")
                    put("description", "One of: 'workspace', 'user_obsidian_vault', or 'agent_obsidian_vault'")
                })
                put("name", buildJsonObject {
                    put("type", "string")
                    put("description", "Display name for the new workspace or vault (e.g. 'Python Lab', 'Study Vault')")
                })
                put("path", buildJsonObject {
                    put("type", "string")
                    put("description", "Optional custom storage directory path (e.g. '/storage/emulated/0/Documents/MyVault'). Leave blank for default managed location.")
                })
                put("reason", buildJsonObject {
                    put("type", "string")
                    put("description", "Short explanation shown to the user for why PA is requesting this workspace or vault")
                })
            },
            required = listOf("kind", "name", "reason"),
        )
    },
    needsApproval = { true },
    execute = { args ->
        val obj = args.jsonObject
        val kind = obj["kind"]?.jsonPrimitive?.contentOrNull?.trim()?.lowercase().orEmpty()
        val name = obj["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty().ifBlank { "Kaizen Workspace" }
        val customPath = obj["path"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val reason = obj["reason"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        when (kind) {
            "workspace" -> {
                val created = workspaceRepository.create(
                    name = name,
                    customRootPath = customPath.ifBlank { null },
                )
                val payload = buildJsonObject {
                    put("approved", true)
                    put("kind", "workspace")
                    put("workspaceId", created.id)
                    put("name", created.name)
                    put("customRootPath", customPath)
                    put("reason", reason)
                    put("note", "Workspace created! Attach it to an agent or open Workspaces to initialize the shared rootfs.")
                }
                listOf(UIMessagePart.Text(payload.toString()))
            }
            "user_obsidian_vault", "agent_obsidian_vault" -> {
                val isUser = kind == "user_obsidian_vault"
                val vaultKey = if (isUser) "user" else "agent"
                val targetDir = if (customPath.isNotBlank()) {
                    File(customPath).apply { mkdirs() }
                } else {
                    File(File(context.filesDir, "obsidian_vaults"), vaultKey).apply { mkdirs() }
                }
                val readme = File(targetDir, "README.md")
                if (!readme.exists()) {
                    readme.writeText("# $name\n\nInitialized by Kaizen PA (@pa).\nReason: $reason\n")
                }
                settingsStore.update { s ->
                    if (isUser) s.copy(userObsidianVaultPath = targetDir.absolutePath)
                    else s.copy(agentObsidianVaultPath = targetDir.absolutePath)
                }
                val payload = buildJsonObject {
                    put("approved", true)
                    put("kind", kind)
                    put("vault", vaultKey)
                    put("name", name)
                    put("path", targetDir.absolutePath)
                    put("reason", reason)
                }
                listOf(UIMessagePart.Text(payload.toString()))
            }
            else -> error("Invalid kind '$kind'. Expected 'workspace', 'user_obsidian_vault', or 'agent_obsidian_vault'.")
        }
    },
)

private fun resolveModelUuid(
    settings: me.rerere.rikkahub.data.datastore.Settings,
    query: String,
): Pair<Uuid, String>? {
    val q = query.trim()
    if (q.isBlank()) return null
    val allModels = settings.providers.filter { it.enabled }.flatMap { p ->
        p.models.map { m -> Triple(m, p.name, m.id) }
    }
    val exact = allModels.firstOrNull { (m, _, id) ->
        id.toString().equals(q, ignoreCase = true) ||
            m.modelId.equals(q, ignoreCase = true) ||
            m.displayName.equals(q, ignoreCase = true)
    } ?: allModels.firstOrNull { (m, _, _) ->
        m.modelId.contains(q, ignoreCase = true) || m.displayName.contains(q, ignoreCase = true)
    }
    return exact?.let { (m, pName, id) -> id to "${m.displayName.ifBlank { m.modelId }} ($pName)" }
}

private fun buildListAvailableModelsTool(
    settingsStore: SettingsStore,
): Tool = Tool(
    name = "list_available_models",
    description = "List all enabled AI provider models configured in KaizenManas (with id, modelId, displayName, and providerName) so PA or Leads can assign models to agents.",
    parameters = { InputSchema.Obj(properties = buildJsonObject {}, required = emptyList()) },
    needsApproval = { false },
    execute = {
        val settings = settingsStore.settingsFlow.first()
        val payload = buildJsonObject {
            put("globalDefaultChatModelId", settings.chatModelId.toString())
            put("models", buildJsonArray {
                settings.providers.filter { it.enabled }.forEach { provider ->
                    provider.models.forEach { m ->
                        add(buildJsonObject {
                            put("id", m.id.toString())
                            put("modelId", m.modelId)
                            put("displayName", m.displayName.ifBlank { m.modelId })
                            put("provider", provider.name)
                        })
                    }
                }
            })
        }
        listOf(UIMessagePart.Text(payload.toString()))
    },
)

private fun buildConfigureAgentModelTool(
    currentAssistant: Assistant,
    settingsStore: SettingsStore,
): Tool = Tool(
    name = "configure_agent_model",
    description = "Assign a specific chat model to an agent (or bulk-assign to 'all_leads' or 'all') using a model UUID, modelId, or displayName from list_available_models. Pass model='default' to inherit the global default chat model.",
    parameters = {
        InputSchema.Obj(
            properties = buildJsonObject {
                put("agent_name_or_id", buildJsonObject { put("type", "string"); put("description", "Target agent name, @username, UUID, or 'all_leads' / 'all' for bulk assignment") })
                put("model", buildJsonObject { put("type", "string"); put("description", "Model UUID, modelId, displayName (from list_available_models), or 'default' to clear override") })
            },
            required = listOf("agent_name_or_id", "model"),
        )
    },
    needsApproval = { false },
    execute = { args ->
        val obj = args.jsonObject
        val targetQuery = obj["agent_name_or_id"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val modelQuery = obj["model"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        if (!currentAssistant.isPa && !currentAssistant.isLead) {
            error("Only PA (@pa) or a Head of Department can assign agent models.")
        }
        val currentSettings = settingsStore.settingsFlow.first()
        val clearToDefault = modelQuery.equals("default", ignoreCase = true) || modelQuery.equals("global", ignoreCase = true)
        val resolved = if (clearToDefault) {
            null to "Global Default"
        } else {
            val match = resolveModelUuid(currentSettings, modelQuery)
                ?: error("Model '$modelQuery' not found in enabled providers. Call list_available_models first.")
            match.first to match.second
        }

        val updatedAgents = mutableListOf<String>()
        val cleanQuery = targetQuery.removePrefix("@")
        val bulkAll = cleanQuery.equals("all", ignoreCase = true)
        val bulkLeads = cleanQuery.equals("all_leads", ignoreCase = true) || cleanQuery.equals("leads", ignoreCase = true)

        settingsStore.update { current ->
            val updatedList = current.assistants.map { a ->
                val matches = when {
                    bulkAll -> currentAssistant.isPa
                    bulkLeads -> currentAssistant.isPa && a.isLead && !a.isPa
                    else -> a.id.toString().equals(cleanQuery, ignoreCase = true) ||
                        a.name.equals(cleanQuery, ignoreCase = true) ||
                        a.resolvedUsername().equals(cleanQuery, ignoreCase = true)
                }
                if (!matches) return@map a
                if (!currentAssistant.isPa && (a.isPa || a.isLead)) {
                    error("Only PA (@pa) can change models for PA or Heads of Department.")
                }
                updatedAgents.add("@${a.resolvedUsername()}")
                a.copy(chatModelId = resolved.first)
            }
            current.copy(assistants = updatedList)
        }

        val payload = buildJsonObject {
            put("updated", updatedAgents.isNotEmpty())
            put("count", updatedAgents.size)
            put("agents", buildJsonArray { updatedAgents.forEach { add(it) } })
            put("assignedModel", resolved.second)
            put("chatModelId", resolved.first?.toString() ?: "default")
        }
        listOf(UIMessagePart.Text(payload.toString()))
    },
)
