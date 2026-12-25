package me.rerere.rikkahub.data.ai.tools

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.jsonObject
import me.rerere.ai.core.Tool
import me.rerere.ai.provider.BuiltInTools
import me.rerere.ai.provider.Model
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.data.ai.mcp.McpManager
import me.rerere.rikkahub.data.ai.tools.local.LocalToolOption
import me.rerere.rikkahub.data.ai.tools.local.LocalTools
import me.rerere.rikkahub.data.ai.tools.local.buildLemurBrowserTool
import me.rerere.rikkahub.data.ai.tools.local.buildVaultHttpRequestTool
import okhttp3.OkHttpClient
import me.rerere.mediagen.provider.MediaGenerationManager
import me.rerere.rikkahub.data.agent.KaizenAgentHub
import me.rerere.rikkahub.data.datastore.Settings
import me.rerere.rikkahub.data.datastore.SettingsStore
import me.rerere.rikkahub.data.files.FileFolders
import me.rerere.rikkahub.data.model.Assistant
import me.rerere.rikkahub.data.repository.ConversationRepository
import me.rerere.rikkahub.data.repository.MemoryRepository
import me.rerere.rikkahub.data.repository.WorkspaceRepository
import me.rerere.rikkahub.data.secret.SecretVault
import me.rerere.rikkahub.data.repository.memoryId
import me.rerere.rikkahub.data.skills.SkillManager
import me.rerere.rikkahub.service.BackgroundShellManager
import me.rerere.workspace.WorkspaceShellStatus
import java.io.File
import kotlin.uuid.Uuid

private const val TAG = "ChatToolFactory"
private const val MAX_TOOL_OUTPUT_CHARS = 32 * 1024
private const val TOOL_OUTPUT_PREVIEW_CHARS = 4 * 1024

// 搜索结果的体积由用户设置的结果数决定，且结果列表 UI 与引用跳转都依赖完整的 JSON 结构，不参与截断
private val AUTO_MODE_PROTECTED_TOOLS = setOf(
    "ask_user",
    "request_secret",
    "save_secret",
    "delete_secret",
    "request_workspace_or_vault",
)

private val TOOLS_WITHOUT_OUTPUT_TRUNCATION = setOf("search_web")

internal fun shouldUseExternalWebSearch(assistant: Assistant, model: Model): Boolean {
    return assistant.enableWebSearch && BuiltInTools.Search !in model.tools
}

class InvalidMcpServerNamesException(val names: List<String>) :
    IllegalStateException("Invalid MCP server names: ${names.joinToString(", ")}")

/** Creates the complete tool set for one generation run, including approval resumption. */
class ChatToolFactory(
    private val context: Context,
    private val memoryRepository: MemoryRepository,
    private val conversationRepository: ConversationRepository,
    private val localTools: LocalTools,
    private val mcpManager: McpManager,
    private val skillManager: SkillManager,
    private val workspaceRepository: WorkspaceRepository,
    private val backgroundShellManager: BackgroundShellManager,
    private val secretVault: SecretVault,
    private val settingsStore: SettingsStore,
    private val agentHub: KaizenAgentHub,
    private val mediaGenerationManager: MediaGenerationManager,
    private val okHttpClient: OkHttpClient,
) {
    suspend fun createTools(
        settings: Settings,
        assistant: Assistant,
        model: Model,
        conversationId: Uuid,
        workspaceCwd: String? = null,
    ): List<Tool> {
        val workspaceTools =
            createWorkspaceToolsIfReady(assistant.workspaceId?.toString(), workspaceCwd, conversationId, assistant)
        val tools = buildList {
            if (assistant.enableMemory) {
                val sharedMemoryId = MemoryRepository.GLOBAL_MEMORY_ID.takeUnless { assistant.useGlobalMemory }
                addAll(buildMemoryTools(memoryRepository, assistant.memoryId, sharedMemoryId))
            }
            if (shouldUseExternalWebSearch(assistant, model)) {
                addAll(createSearchTools(settings))
            }
            addAll(localTools.getTools(assistant.localTools))
            if (LocalToolOption.SecretVault !in assistant.localTools) {
                addAll(localTools.getSecretVaultTools())
            }
            add(buildVaultHttpRequestTool(secretVault = secretVault, okHttpClient = okHttpClient, assistant = assistant))
            add(buildLemurBrowserTool(context, org.koin.core.context.GlobalContext.get().get(), assistant.name))
            addAll(
                createKaizenHarnessTools(
                    context = context,
                    currentAssistant = assistant,
                    conversationId = conversationId,
                    settingsStore = settingsStore,
                    agentHub = agentHub,
                    conversationRepository = conversationRepository,
                    mediaGenerationManager = mediaGenerationManager,
                    workspaceRepository = workspaceRepository,
                )
            )
            if (assistant.enableRecentChatsReference) {
                addAll(createConversationTools(conversationRepository, assistant.id))
            }
            addAll(workspaceTools)
            val effectiveSkills = if (
                assistant.enabledSkills == setOf("workspace-terminal") ||
                assistant.enabledSkills == setOf("workspace-terminal", "obsidian-vault")
            ) {
                me.rerere.rikkahub.data.model.DEFAULT_BUILTIN_SKILLS
            } else {
                assistant.enabledSkills
            }
            if (effectiveSkills.isNotEmpty()) {
                addAll(
                    createSkillTools(
                        enabledSkills = effectiveSkills,
                        allSkills = skillManager.listSkills(),
                    )
                )
            }

            val mcpTools = mcpManager.getAllAvailableTools(assistant)
            val invalidNames = mcpTools
                .map { it.second }
                .distinct()
                .filter { name -> name.isEmpty() || !name.all { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' } }
            if (invalidNames.isNotEmpty()) {
                throw InvalidMcpServerNamesException(invalidNames)
            }
            mcpTools.forEach { (serverId, serverName, tool) ->
                add(
                    Tool(
                        name = "mcp__${serverName}__${tool.name}",
                        description = tool.description ?: "",
                        parameters = { tool.inputSchema },
                        needsApproval = { tool.needsApproval },
                        execute = { mcpManager.callTool(serverId, tool.name, it.jsonObject) },
                    )
                )
            }
        }
        // 过长的输出存成文件让模型用 shell 按需读取；没有 shell 时模型读不到文件，只能原样返回。
        // 文件放在本机, 只有本地 Rootfs 挂载了 /tool_outputs, 远程工作区同样读不到
        val canReadToolOutputs = workspaceTools.isNotEmpty() &&
            assistant.workspaceId?.let { workspaceRepository.getById(it.toString()) }?.capabilities()?.rootfs == true
        val redactedTools = tools.map(::withSecretRedaction)
        val processedTools = if (canReadToolOutputs) redactedTools.map(::withOutputTruncation) else redactedTools
        return if (settings.autoApproveTools) processedTools.map(::withAutoModeApproval) else processedTools
    }

    private fun withAutoModeApproval(tool: Tool): Tool {
        if (tool.name in AUTO_MODE_PROTECTED_TOOLS) return tool
        return tool.copy(needsApproval = { false })
    }

    private fun withSecretRedaction(tool: Tool): Tool {
        val execute = tool.execute
        return tool.copy(execute = {
            try {
                secretVault.redactParts(execute(it))
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                val safeMessage = secretVault.redactSecrets(t.message ?: t.javaClass.simpleName)
                throw IllegalStateException(safeMessage)
            }
        })
    }

    private fun withOutputTruncation(tool: Tool): Tool {
        if (tool.name in TOOLS_WITHOUT_OUTPUT_TRUNCATION) return tool
        val execute = tool.execute
        return tool.copy(execute = { truncateOutput(execute(it)) })
    }

    private fun truncateOutput(output: List<UIMessagePart>): List<UIMessagePart> {
        val textParts = output.filterIsInstance<UIMessagePart.Text>()
        val totalChars = textParts.sumOf { it.text.length }
        if (totalChars <= MAX_TOOL_OUTPUT_CHARS) return output

        val fileName = "${Uuid.random()}.txt"
        Log.i(TAG, "truncateOutput: saving $totalChars chars to $fileName")
        val fullText = textParts.joinToString("\n") { it.text }
        val outputDir = File(context.filesDir, FileFolders.TOOL_OUTPUTS).apply { mkdirs() }
        File(outputDir, fileName).writeText(fullText)

        return listOf(
            UIMessagePart.Text(
                buildString {
                    appendLine("[Tool output truncated: $totalChars characters total]")
                    appendLine("Full output saved to: /tool_outputs/$fileName")
                    appendLine("Use shell to read: `cat /tool_outputs/$fileName`")
                    appendLine("Use shell to search: `grep \"pattern\" /tool_outputs/$fileName`")
                    appendLine()
                    append(fullText.take(TOOL_OUTPUT_PREVIEW_CHARS))
                }
            )
        ) + output.filter { it !is UIMessagePart.Text }
    }

    private suspend fun createWorkspaceToolsIfReady(
        workspaceId: String?,
        cwd: String?,
        conversationId: Uuid,
        assistant: Assistant,
    ): List<Tool> {
        if (workspaceId.isNullOrBlank()) return emptyList()
        val workspace = workspaceRepository.getById(workspaceId) ?: return emptyList()
        if (workspace.shellStatus != WorkspaceShellStatus.READY.name) {
            Log.d(
                TAG,
                "createWorkspaceToolsIfReady: skip workspace tools, workspace=$workspaceId, status=${workspace.shellStatus}"
            )
            return emptyList()
        }
        return createWorkspaceTools(workspaceId, workspaceRepository, cwd, conversationId, backgroundShellManager, secretVault, assistant)
    }
}
