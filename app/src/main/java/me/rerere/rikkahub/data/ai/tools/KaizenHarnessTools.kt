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
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.data.agent.KaizenAgentHub
import me.rerere.rikkahub.data.datastore.SettingsStore
import me.rerere.rikkahub.data.model.AgentWorkspaceMount
import me.rerere.rikkahub.data.model.Assistant
import me.rerere.rikkahub.data.model.MountAccessMode
import me.rerere.rikkahub.data.model.SecretAccessPolicy
import me.rerere.rikkahub.data.model.agentTier
import me.rerere.rikkahub.data.model.agentVenvSlug
import me.rerere.rikkahub.data.model.resolvedUsername
import me.rerere.rikkahub.data.repository.ConversationRepository
import me.rerere.rikkahub.data.secret.normalizeSecretAlias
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
): List<Tool> = buildList {
    add(buildListAgentsAndGroupsTool(settingsStore, agentHub))
    add(buildCreateAgentTool(settingsStore))
    add(buildCreateGroupTool(agentHub))
    add(buildSendAgentDmTool(currentAssistant, conversationId, settingsStore, agentHub))
    add(buildConfigureAgentPermissionsTool(currentAssistant, settingsStore))
    add(buildTodoManageTool(currentAssistant, agentHub))
    add(buildSessionSearchTool(conversationRepository))
    add(buildGenerateImageTool(context, settingsStore, mediaGenerationManager))
    add(buildScheduleAgentTaskTool(agentHub))
    add(buildListScheduledTasksTool(agentHub))
    add(buildLogDepartmentUpdateTool(agentHub))
    add(buildGetDepartmentLogsTool(agentHub))
    add(buildRequestEscalationApprovalTool(currentAssistant, agentHub))
    add(buildResolveEscalationApprovalTool(currentAssistant, agentHub))
    add(buildListPendingEscalationsTool(currentAssistant, agentHub))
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
                        put("isLead", a.isLead)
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
        val requestedDept = obj["department"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty().ifBlank { "General" }
        val deptPrefix = requestedDept.replace(Regex("[^A-Za-z0-9]+"), "").ifBlank { "Swarm" }
        val nextIndex = currentSettings.assistants.count { !it.isPa && !it.isLead && it.department.equals(requestedDept, ignoreCase = true) } + 1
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
): Tool = Tool(
    name = "send_agent_dm",
    description = "Delegate a task or message to another specialist agent without cluttering the main chat. The exchange is logged to the inline 'Chatted with N agents >' popup.",
    parameters = {
        InputSchema.Obj(
            properties = buildJsonObject {
                put("target_agent_name", buildJsonObject { put("type", "string"); put("description", "Name or ID of the target agent") })
                put("message", buildJsonObject { put("type", "string"); put("description", "Task or question for the target agent") })
                put("summary", buildJsonObject { put("type", "string"); put("description", "One-line summary shown in the Agent Activity popup") })
            },
            required = listOf("target_agent_name", "message"),
        )
    },
    needsApproval = { false },
    execute = { args ->
        val obj = args.jsonObject
        val targetQuery = obj["target_agent_name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val message = obj["message"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val summary = obj["summary"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty().ifBlank { message.take(120) }

        val existingCount = agentHub.activitiesForConversation(conversationId.toString()).size
        if (existingCount >= MAX_DELEGATION_HOPS * 6) {
            error("Delegation loop safety limit reached for this thread.")
        }

        val settings = settingsStore.settingsFlow.first()
        val target = settings.assistants.firstOrNull {
            it.id.toString().equals(targetQuery, ignoreCase = true) ||
                it.name.equals(targetQuery, ignoreCase = true)
        }
        val toId = target?.id?.toString() ?: targetQuery
        val toName = target?.name?.ifBlank { targetQuery } ?: targetQuery

        val event = agentHub.recordAgentActivity(
            conversationId = conversationId.toString(),
            fromAgentId = currentAssistant.id.toString(),
            fromAgentName = currentAssistant.name.ifBlank { "Lead" },
            toAgentId = toId,
            toAgentName = toName,
            summary = summary,
            transcript = "${currentAssistant.name.ifBlank { "Agent" }} → $toName:\n$message",
        )
        val payload = buildJsonObject {
            put("logged", true)
            put("eventId", event.id)
            put("toAgent", toName)
            put("venvPath", target?.let { "/workspace/.venvs/${it.agentVenvSlug()}" } ?: "/workspace/.venvs/default")
            put("note", "Delegation recorded in Agent Activity popup for this thread.")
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
    needsApproval = { !currentAssistant.isLead },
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
                val matches = a.id.toString().equals(query, ignoreCase = true) || a.name.equals(query, ignoreCase = true)
                if (!matches) return@map a
                updatedName = a.name.ifBlank { a.id.toString() }
                var next = a
                if (rawAlias.isNotBlank() && rawPolicy.isNotBlank()) {
                    val policy = runCatching { SecretAccessPolicy.valueOf(rawPolicy) }.getOrDefault(SecretAccessPolicy.ASK_EACH_TIME)
                    next = next.copy(secretPolicies = next.secretPolicies + (normalizeSecretAlias(rawAlias) to policy))
                }
                if (mountPath.isNotBlank() && rawMountMode.isNotBlank()) {
                    val mode = runCatching { MountAccessMode.valueOf(rawMountMode) }.getOrDefault(MountAccessMode.RO)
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

private fun buildScheduleAgentTaskTool(hub: KaizenAgentHub): Tool = Tool(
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
        val obj = args.jsonObject
        val created = hub.addScheduledTask(
            title = obj["title"]?.jsonPrimitive?.content.orEmpty(),
            targetUsername = obj["target_username"]?.jsonPrimitive?.content.orEmpty(),
            instruction = obj["instruction"]?.jsonPrimitive?.content.orEmpty(),
            scheduleSpec = obj["schedule_spec"]?.jsonPrimitive?.content.orEmpty(),
            createdByPa = true,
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

private fun buildLogDepartmentUpdateTool(hub: KaizenAgentHub): Tool = Tool(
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
        val entry = hub.recordDepartmentLog(
            department = obj["department"]?.jsonPrimitive?.content.orEmpty(),
            hodUsername = obj["hod_username"]?.jsonPrimitive?.content.orEmpty(),
            logType = obj["log_type"]?.jsonPrimitive?.content.orEmpty(),
            userOrdersSummary = obj["user_orders_summary"]?.jsonPrimitive?.content.orEmpty(),
            swarmActivitySummary = obj["swarm_activity_summary"]?.jsonPrimitive?.content.orEmpty(),
            decisionDetails = obj["decision_details"]?.jsonPrimitive?.content.orEmpty(),
        )
        listOf(UIMessagePart.Text("Logged [${entry.logType}] for ${entry.department} (@${entry.hodUsername}) to PA Executive Feed [id=${entry.id}]."))
    },
)

private fun buildGetDepartmentLogsTool(hub: KaizenAgentHub): Tool = Tool(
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
        val logs = hub.departmentLogs.value
            .filter { deptFilter.isBlank() || it.department.equals(deptFilter, ignoreCase = true) }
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
