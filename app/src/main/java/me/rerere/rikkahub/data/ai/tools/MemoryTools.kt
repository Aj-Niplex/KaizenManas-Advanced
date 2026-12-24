package me.rerere.rikkahub.data.ai.tools

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import me.rerere.ai.core.InputSchema
import me.rerere.ai.core.Tool
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.data.model.MemoryFile
import me.rerere.rikkahub.data.repository.MemoryRepository
import me.rerere.rikkahub.data.repository.MemoryWriteResult
import java.time.Instant

object MemoryToolNames {
    const val READ = "memory_read"
    const val WRITE = "memory_write"
    const val STR_REPLACE = "memory_str_replace"
    const val APPEND = "memory_append"
    const val DELETE = "memory_delete"
    const val LIST = "memory_list"

    /** 会改动记忆库的工具 */
    val WRITES = setOf(WRITE, STR_REPLACE, APPEND, DELETE)
}

const val SHARED_MEMORY_PREFIX = "/shared/"

/** Returns true if [raw] targets the reserved read-only shared namespace. */
fun isSharedMemoryPath(raw: String): Boolean {
    val normalized = raw.trim().let { if (it.startsWith("/")) it else "/$it" }
    return normalized == "/shared" || normalized.startsWith(SHARED_MEMORY_PREFIX)
}

/** Projects a DB path from `__global__` into the virtual `/shared/...` namespace. */
fun toSharedMemoryPath(path: String): String =
    "/shared${if (path.startsWith("/")) path else "/$path"}"

/** Resolves a chat tool path to `(targetMemoryId, dbPath, isShared)`. */
fun resolveMemoryTarget(
    rawPath: String,
    primaryMemoryId: String,
    sharedMemoryId: String?,
): Triple<String, String, Boolean> {
    if (sharedMemoryId != null && isSharedMemoryPath(rawPath)) {
        val inner = rawPath.trim().let { if (it.startsWith("/")) it else "/$it" }
            .removePrefix("/shared")
            .ifEmpty { "/" }
        return Triple(sharedMemoryId, inner, true)
    }
    return Triple(primaryMemoryId, rawPath, false)
}

private const val MAX_READ_PATHS = 20

private const val IF_VERSION_DESCRIPTION =
    "The version returned by the most recent read or write of this file"

/**
 * 记忆库的读写工具，[assistantId] 决定操作哪个记忆库（助手自己的或全局的）。
 * 当 [sharedMemoryId] 非空且不同于 [assistantId] 时，模型还可以只读访问 `/shared/...` 下的全局共享用户记忆。
 */
fun buildMemoryTools(
    repository: MemoryRepository,
    assistantId: String,
    sharedMemoryId: String? = null,
): List<Tool> {
    val effectiveSharedId = sharedMemoryId?.takeIf { it != assistantId }

    fun readOnlySharedRejection(path: String): List<UIMessagePart> =
        MemoryWriteResult.Rejected(
            "Refused: \"$path\" is in read-only shared user memory and cannot be modified by this agent. " +
                "Write agent-specific notes without the /shared/ prefix, or ask the user to edit shared memory directly."
        ).toToolOutput(path)

    return listOf(
        Tool(
            name = MemoryToolNames.READ,
            description = if (effectiveSharedId != null) {
                "Read one or more memory files. Returns each file's content, version, and scope. " +
                    "Prefix shared user memory paths with $SHARED_MEMORY_PREFIX (read-only)."
            } else {
                "Read one or more memory files. Returns each file's content and version."
            },
            parameters = {
                InputSchema.Obj(
                    properties = buildJsonObject {
                        put("path", buildJsonObject {
                            put("type", "array")
                            put("items", buildJsonObject { put("type", "string") })
                            put("maxItems", MAX_READ_PATHS)
                            put(
                                "description",
                                if (effectiveSharedId != null) {
                                    "Paths of the files to read, e.g. [\"/topics/project.md\", \"/shared/topics/food.md\"]"
                                } else {
                                    "Paths of the files to read, e.g. [\"/topics/food.md\"]"
                                }
                            )
                        })
                    },
                    required = listOf("path")
                )
            },
            execute = { args ->
                // 有些模型只读一个文件时会直接传字符串
                val paths = when (val path = args.jsonObject["path"]) {
                    is JsonArray -> path.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
                    is JsonPrimitive -> listOfNotNull(path.contentOrNull)
                    else -> emptyList()
                }.take(MAX_READ_PATHS)
                if (paths.isEmpty()) error("path is required")

                val found = mutableListOf<JsonObject>()
                val notFound = mutableListOf<String>()

                paths.forEach { rawPath ->
                    val (targetId, dbPath, isShared) =
                        resolveMemoryTarget(rawPath, assistantId, effectiveSharedId)
                    val file = repository.getFile(targetId, dbPath)
                    if (file == null) {
                        notFound += rawPath
                    } else {
                        found += buildJsonObject {
                            put("path", if (isShared) toSharedMemoryPath(file.path) else file.path)
                            put("version", file.version)
                            if (isShared) put("read_only", true)
                            put("content", file.content)
                        }
                    }
                }

                toolOutput {
                    put("files", buildJsonArray { found.forEach(::add) })
                    if (notFound.isNotEmpty()) {
                        put("not_found", buildJsonArray { notFound.forEach { add(it) } })
                    }
                }
            }
        ),
        Tool(
            name = MemoryToolNames.WRITE,
            description = buildString {
                appendLine("Create a memory file or overwrite it entirely. content is the complete file; lines not included are removed.")
                append("if_version: pass \"new\" for a new file, or the version returned by the most recent read or write of an existing file.")
                if (effectiveSharedId != null) {
                    append(" Paths under $SHARED_MEMORY_PREFIX are read-only.")
                }
            },
            parameters = {
                InputSchema.Obj(
                    properties = buildJsonObject {
                        put("path", stringSchema("Path of the file, e.g. /topics/food.md"))
                        put("content", stringSchema("The complete file content"))
                        put("if_version", stringSchema("\"new\" for a new file, otherwise the file's current version"))
                    },
                    required = listOf("path", "content", "if_version")
                )
            },
            execute = { args ->
                val path = args.string("path")
                if (effectiveSharedId != null && isSharedMemoryPath(path)) {
                    return@Tool readOnlySharedRejection(path)
                }
                val content = args.string("content")
                guarded(content) {
                    repository.writeFile(assistantId, path, content, args.string("if_version"))
                }.toToolOutput(path)
            }
        ),
        Tool(
            name = MemoryToolNames.STR_REPLACE,
            description = """
                Replace the single occurrence of old_str in a memory file with new_str. An empty new_str deletes it.
                Rejected when old_str matches zero or several places.
            """.trimIndent(),
            parameters = {
                InputSchema.Obj(
                    properties = buildJsonObject {
                        put("path", stringSchema("Path of the file"))
                        put("old_str", stringSchema("Text to replace; must match exactly one place"))
                        put("new_str", stringSchema("Replacement text; empty to delete"))
                        put("if_version", stringSchema(IF_VERSION_DESCRIPTION))
                    },
                    required = listOf("path", "old_str", "new_str", "if_version")
                )
            },
            execute = { args ->
                val path = args.string("path")
                if (effectiveSharedId != null && isSharedMemoryPath(path)) {
                    return@Tool readOnlySharedRejection(path)
                }
                val newStr = args.string("new_str")
                guarded(newStr) {
                    repository.replaceInFile(assistantId, path, args.string("old_str"), newStr, args.string("if_version"))
                }.toToolOutput(path)
            }
        ),
        Tool(
            name = MemoryToolNames.APPEND,
            description = "Append one line to the end of a memory file.",
            parameters = {
                InputSchema.Obj(
                    properties = buildJsonObject {
                        put("path", stringSchema("Path of the file"))
                        put("content", stringSchema("The line to append"))
                        put("if_version", stringSchema(IF_VERSION_DESCRIPTION))
                    },
                    required = listOf("path", "content", "if_version")
                )
            },
            execute = { args ->
                val path = args.string("path")
                if (effectiveSharedId != null && isSharedMemoryPath(path)) {
                    return@Tool readOnlySharedRejection(path)
                }
                val content = args.string("content")
                if (content.isBlank()) error("content must not be blank")
                guarded(content) {
                    repository.appendToFile(assistantId, path, content, args.string("if_version"))
                }.toToolOutput(path)
            }
        ),
        Tool(
            name = MemoryToolNames.DELETE,
            description = "Delete an entire memory file. Only use when the user explicitly asks to forget a whole topic.",
            parameters = {
                InputSchema.Obj(
                    properties = buildJsonObject {
                        put("path", stringSchema("Path of the file"))
                        put("if_version", stringSchema(IF_VERSION_DESCRIPTION))
                    },
                    required = listOf("path", "if_version")
                )
            },
            execute = { args ->
                val path = args.string("path")
                if (effectiveSharedId != null && isSharedMemoryPath(path)) {
                    return@Tool readOnlySharedRejection(path)
                }
                repository.deleteFile(assistantId, path, args.string("if_version")).toToolOutput(path)
            }
        ),
        Tool(
            name = MemoryToolNames.LIST,
            description = if (effectiveSharedId != null) {
                "List memory files (path, size, update time), optionally filtered by path prefix. " +
                    "Read-only shared user memory files appear under $SHARED_MEMORY_PREFIX."
            } else {
                "List memory files (path, size, update time), optionally filtered by path prefix."
            },
            parameters = {
                InputSchema.Obj(
                    properties = buildJsonObject {
                        put("path_prefix", stringSchema("Only list files whose path starts with this, e.g. /people/"))
                    }
                )
            },
            execute = { args ->
                val prefix = (args.jsonObject["path_prefix"] as? JsonPrimitive)?.contentOrNull.orEmpty()
                val agentFiles = repository.getFiles(assistantId)
                    .filter { it.path.startsWith(prefix) }
                    .map { it to false }
                val sharedFiles = if (effectiveSharedId != null) {
                    repository.getFiles(effectiveSharedId)
                        .map { it.copy(path = toSharedMemoryPath(it.path)) }
                        .filter { it.path.startsWith(prefix) }
                        .map { it to true }
                } else {
                    emptyList()
                }
                toolOutput {
                    put("files", buildJsonArray {
                        (agentFiles + sharedFiles).forEach { (file, isShared) ->
                            add(buildJsonObject {
                                put("path", file.path)
                                put("size", file.content.toByteArray().size)
                                put("updated_at", Instant.ofEpochMilli(file.updatedAt).toString())
                                if (isShared) put("read_only", true)
                            })
                        }
                    })
                }
            }
        ),
    )
}

/** 这次工具调用成功改动的记忆文件路径；不是写工具、还没执行或写入被拒绝时返回 null */
fun UIMessagePart.Tool.memoryWritePath(): String? {
    if (toolName !in MemoryToolNames.WRITES || !isExecuted) return null
    val result = runCatching {
        Json.parseToJsonElement(output.filterIsInstance<UIMessagePart.Text>().joinToString("") { it.text })
    }.getOrNull() as? JsonObject ?: return null
    if ("error" in result) return null
    return (result["path"] as? JsonPrimitive)?.contentOrNull
}

private fun stringSchema(description: String) = buildJsonObject {
    put("type", "string")
    put("description", description)
}

private fun JsonElement.string(key: String): String =
    (jsonObject[key] as? JsonPrimitive)?.contentOrNull ?: error("$key is required")

private fun toolOutput(builder: JsonObjectBuilder.() -> Unit): List<UIMessagePart> =
    listOf(UIMessagePart.Text(buildJsonObject(builder).toString()))

private inline fun guarded(content: String, write: () -> MemoryWriteResult): MemoryWriteResult {
    val forbidden = findForbiddenMemoryContent(content) ?: return write()
    return MemoryWriteResult.Rejected(
        "Refused: the content looks like it contains $forbidden, which is never stored in memory. " +
            "Leave it out, and tell the user in one sentence that it cannot be saved."
    )
}

// 冲突时带上最新内容和版本，模型可以在同一轮里合并后重试
private fun MemoryWriteResult.toToolOutput(path: String): List<UIMessagePart> = toolOutput {
    when (val result = this@toToolOutput) {
        is MemoryWriteResult.Success -> {
            val file = result.file
            put("path", file?.path ?: path)
            if (file != null) put("version", file.version) else put("deleted", true)
        }

        is MemoryWriteResult.Conflict -> putConflict(path, result.current)
        is MemoryWriteResult.Rejected -> put("error", result.reason)
    }
}

private fun JsonObjectBuilder.putConflict(path: String, current: MemoryFile?) {
    if (current == null) {
        put("error", "conflict: $path does not exist anymore; use if_version=\"new\" to create it")
    } else {
        put("error", "conflict: $path was modified since you last read it")
        put("current_version", current.version)
        put("current_content", current.content)
    }
}
