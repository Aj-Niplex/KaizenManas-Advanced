package me.rerere.rikkahub.data.repository

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import me.rerere.rikkahub.data.model.MemoryFile
import me.rerere.rikkahub.data.model.memoryTitleOf
import me.rerere.rikkahub.data.skills.SkillFrontmatterParser
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.Locale
import java.util.zip.ZipInputStream

data class MemoryImportResult(
    val imported: Int,
    val skipped: Int,
    val errors: List<String> = emptyList(),
)

object MemoryZipImporter {
    const val MAX_ENTRIES = 200
    const val MAX_TOTAL_BYTES = 10L * 1024 * 1024 // 10 MB
    private const val MAX_PATH_LENGTH = 128
    private const val COPY_BUFFER_SIZE = 8192

    private val allowedTopDirs = setOf("topics", "areas", "people")
    private val rootKeepFiles = setOf("profile.md", "preferences.md")
    private val textExtensions = setOf("md", "txt", "json")
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun queryDisplayName(contentResolver: ContentResolver, uri: Uri): String? =
        runCatching {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) cursor.getString(idx) else null
                    } else {
                        null
                    }
                }
        }.getOrNull()

    suspend fun importFromUri(
        contentResolver: ContentResolver,
        uri: Uri,
        memoryRepository: MemoryRepository,
        targetMemoryId: String,
        displayNameHint: String? = null,
    ): MemoryImportResult = withContext(Dispatchers.IO) {
        val displayName = displayNameHint ?: queryDisplayName(contentResolver, uri) ?: "memory.md"
        val mimeType = runCatching { contentResolver.getType(uri) }.getOrNull().orEmpty()

        val rawFiles = try {
            contentResolver.openInputStream(uri)?.use { stream ->
                readSourceFiles(stream, displayName, mimeType)
            } ?: return@withContext MemoryImportResult(
                imported = 0,
                skipped = 1,
                errors = listOf("Unable to open selected file."),
            )
        } catch (e: ImportLimitException) {
            return@withContext MemoryImportResult(
                imported = 0,
                skipped = 1,
                errors = listOf(e.message ?: "Import limit exceeded."),
            )
        } catch (e: Exception) {
            return@withContext MemoryImportResult(
                imported = 0,
                skipped = 1,
                errors = listOf(e.message ?: "Failed to read file."),
            )
        }

        if (rawFiles.entries.isEmpty()) {
            return@withContext MemoryImportResult(
                imported = 0,
                skipped = rawFiles.skipped,
                errors = rawFiles.errors.ifEmpty { listOf("No supported memory files found.") },
            )
        }

        var imported = 0
        var skipped = rawFiles.skipped
        val errors = rawFiles.errors.toMutableList()

        // Strip a single common wrapper root directory inside ZIPs
        val stripped = stripSingleWrapperRoot(rawFiles.entries)

        for ((relativePath, content) in stripped) {
            val normalizedPath = toMemoryPath(relativePath)
            if (normalizedPath == null) {
                skipped++
                continue
            }

            val parts = splitIntoParts(normalizedPath, content)
            for ((partPath, partContent) in parts) {
                val existing = memoryRepository.getFile(targetMemoryId, partPath)
                val ifVersion = existing?.version ?: MemoryRepository.NEW_FILE_VERSION
                when (
                    val result = memoryRepository.writeFile(
                        assistantId = targetMemoryId,
                        path = partPath,
                        content = partContent,
                        ifVersion = ifVersion,
                    )
                ) {
                    is MemoryWriteResult.Success -> imported++
                    is MemoryWriteResult.Conflict -> {
                        val latestVersion = result.current?.version ?: MemoryRepository.NEW_FILE_VERSION
                        val retry = memoryRepository.writeFile(
                            assistantId = targetMemoryId,
                            path = partPath,
                            content = partContent,
                            ifVersion = latestVersion,
                        )
                        if (retry is MemoryWriteResult.Success) {
                            imported++
                        } else {
                            skipped++
                            errors.add("Conflict writing $partPath")
                        }
                    }

                    is MemoryWriteResult.Rejected -> {
                        skipped++
                        errors.add("Rejected $partPath: ${result.reason}")
                    }
                }
            }
        }

        MemoryImportResult(imported = imported, skipped = skipped, errors = errors)
    }

    private data class ReadBundle(
        val entries: List<Pair<String, String>>,
        val skipped: Int,
        val errors: List<String>,
    )

    private class ImportLimitException(message: String) : Exception(message)

    private fun readSourceFiles(
        inputStream: InputStream,
        displayName: String,
        mimeType: String,
    ): ReadBundle {
        val buffered = inputStream.buffered()
        buffered.mark(4)
        val header = ByteArray(4)
        val headerRead = buffered.read(header)
        buffered.reset()

        val looksLikeZip = (headerRead >= 4 &&
            header[0] == 0x50.toByte() &&
            header[1] == 0x4B.toByte() &&
            ((header[2] == 0x03.toByte() && header[3] == 0x04.toByte()) ||
                (header[2] == 0x05.toByte() && header[3] == 0x06.toByte()) ||
                (header[2] == 0x07.toByte() && header[3] == 0x08.toByte()))) ||
            displayName.lowercase(Locale.ROOT).endsWith(".zip") ||
            mimeType.contains("zip", ignoreCase = true)

        return if (looksLikeZip) {
            readZipEntries(buffered)
        } else {
            val bytes = readBoundedBytes(buffered, MAX_TOTAL_BYTES, "File exceeds 10 MB limit.")
            if (isProbablyBinary(bytes)) {
                return ReadBundle(emptyList(), skipped = 1, errors = listOf("Binary file skipped: $displayName"))
            }
            val text = bytes.toString(Charsets.UTF_8)
            val ext = displayName.substringAfterLast('.', "").lowercase(Locale.ROOT)
            when (ext) {
                "json" -> parseJsonToEntries(displayName, text)
                "md", "txt", "" -> ReadBundle(
                    entries = listOf(displayName to ensureFrontmatter(displayName, text)),
                    skipped = 0,
                    errors = emptyList(),
                )

                else -> ReadBundle(emptyList(), skipped = 1, errors = listOf("Unsupported file type: $displayName"))
            }
        }
    }

    private fun readZipEntries(inputStream: InputStream): ReadBundle {
        val entries = mutableListOf<Pair<String, String>>()
        val errors = mutableListOf<String>()
        var skipped = 0
        var totalEntries = 0
        var totalBytes = 0L

        ZipInputStream(inputStream).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                totalEntries++
                if (totalEntries > MAX_ENTRIES) {
                    throw ImportLimitException("ZIP exceeds maximum of $MAX_ENTRIES entries.")
                }

                if (entry.isDirectory) {
                    zis.closeEntry()
                    continue
                }

                val safePath = sanitizeZipEntryPath(entry.name)
                if (safePath == null) {
                    skipped++
                    zis.closeEntry()
                    continue
                }

                val ext = safePath.substringAfterLast('.', "").lowercase(Locale.ROOT)
                if (ext !in textExtensions) {
                    skipped++
                    zis.closeEntry()
                    continue
                }

                val remaining = MAX_TOTAL_BYTES - totalBytes
                if (remaining <= 0) {
                    throw ImportLimitException("ZIP exceeds maximum decompressed size of 10 MB.")
                }

                val bytes = readBoundedBytes(
                    zis,
                    remaining,
                    "ZIP exceeds maximum decompressed size of 10 MB.",
                )
                totalBytes += bytes.size
                zis.closeEntry()

                if (isProbablyBinary(bytes)) {
                    skipped++
                    continue
                }

                val text = bytes.toString(Charsets.UTF_8)
                if (text.isBlank()) {
                    skipped++
                    continue
                }

                if (ext == "json") {
                    val jsonBundle = parseJsonToEntries(safePath, text)
                    entries.addAll(jsonBundle.entries)
                    skipped += jsonBundle.skipped
                    errors.addAll(jsonBundle.errors)
                } else {
                    entries.add(safePath to ensureFrontmatter(safePath, text))
                }
            }
        }

        return ReadBundle(entries = entries, skipped = skipped, errors = errors)
    }

    private fun sanitizeZipEntryPath(rawName: String): String? {
        val unified = rawName.replace('\\', '/').trim()
        if (unified.isEmpty()) return null
        if (unified.startsWith("/") || unified.contains(':')) return null

        val segments = unified.split('/').filter { it.isNotEmpty() }
        if (segments.isEmpty()) return null
        if (segments.any { it == ".." || it == "." || it.startsWith(".") }) return null
        if (segments.any { it.equals("__MACOSX", ignoreCase = true) }) return null

        val fileName = segments.last()
        if (fileName.equals(".DS_Store", ignoreCase = true) ||
            fileName.equals("Thumbs.db", ignoreCase = true)
        ) {
            return null
        }

        return segments.joinToString("/")
    }

    private fun stripSingleWrapperRoot(entries: List<Pair<String, String>>): List<Pair<String, String>> {
        if (entries.isEmpty()) return entries
        val allHaveSlash = entries.all { '/' in it.first }
        if (!allHaveSlash) return entries

        val firstSegments = entries.map { it.first.substringBefore('/') }.toSet()
        if (firstSegments.size != 1) return entries

        val wrapper = firstSegments.first()
        if (wrapper.lowercase(Locale.ROOT) in allowedTopDirs) return entries

        return entries.map { (path, content) ->
            path.substringAfter('/') to content
        }
    }

    private fun parseJsonToEntries(sourcePath: String, jsonText: String): ReadBundle {
        val root = runCatching { json.parseToJsonElement(jsonText) }.getOrElse {
            return ReadBundle(
                emptyList(),
                skipped = 1,
                errors = listOf("Invalid JSON in $sourcePath"),
            )
        }

        val out = mutableListOf<Pair<String, String>>()
        val baseName = sourcePath.substringAfterLast('/').substringBeforeLast('.')

        when (root) {
            is JsonObject -> {
                var handledClaude = false

                // Claude export: conversations_memory
                val convMem = root["conversations_memory"]?.asReadableString()
                if (!convMem.isNullOrBlank()) {
                    handledClaude = true
                    out.add(
                        "topics/claude-conversations-memory.md" to composeMemoryMarkdown(
                            name = "claude-conversations-memory",
                            title = "Claude Conversations Memory",
                            description = "Imported from $sourcePath (conversations_memory)",
                            body = convMem,
                        )
                    )
                }

                // Claude export: project_memories (map of projectId/name -> text)
                val projMem = root["project_memories"]
                if (projMem is JsonObject && projMem.isNotEmpty()) {
                    handledClaude = true
                    projMem.entries.forEachIndexed { idx, (key, value) ->
                        val text = value.asReadableString()
                        if (!text.isNullOrBlank()) {
                            val slug = slugify(key).ifEmpty { "project-${idx + 1}" }
                            out.add(
                                "areas/claude-project-$slug.md" to composeMemoryMarkdown(
                                    name = "claude-project-$slug",
                                    title = "Claude Project: ${memoryTitleOf(slug)}",
                                    description = "Imported project memory ($key)",
                                    body = text,
                                )
                            )
                        }
                    }
                }

                if (!handledClaude) {
                    val listCandidate = root["memories"] ?: root["items"] ?: root["data"]
                    if (listCandidate is JsonArray) {
                        out.addAll(convertJsonArray(baseName, listCandidate))
                    } else {
                        val body = formatJsonObjectBody(root)
                        if (body.isNotBlank()) {
                            val slug = slugify(baseName).ifEmpty { "imported-memories" }
                            out.add(
                                "topics/$slug.md" to composeMemoryMarkdown(
                                    name = slug,
                                    title = memoryTitleOf(slug),
                                    description = "Imported from $sourcePath",
                                    body = body,
                                )
                            )
                        }
                    }
                }
            }

            is JsonArray -> {
                out.addAll(convertJsonArray(baseName, root))
            }

            is JsonPrimitive -> {
                val text = root.contentOrNull?.trim().orEmpty()
                if (text.isNotEmpty()) {
                    val slug = slugify(baseName).ifEmpty { "imported-memory" }
                    out.add(
                        "topics/$slug.md" to composeMemoryMarkdown(
                            name = slug,
                            title = memoryTitleOf(slug),
                            description = "Imported from $sourcePath",
                            body = text,
                        )
                    )
                }
            }
        }

        return if (out.isEmpty()) {
            ReadBundle(emptyList(), skipped = 1, errors = listOf("No memory entries found in $sourcePath"))
        } else {
            ReadBundle(out, skipped = 0, errors = emptyList())
        }
    }

    private fun convertJsonArray(baseName: String, array: JsonArray): List<Pair<String, String>> {
        val out = mutableListOf<Pair<String, String>>()
        val plainStrings = mutableListOf<String>()

        array.forEachIndexed { index, element ->
            when (element) {
                is JsonPrimitive -> {
                    element.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }?.let(plainStrings::add)
                }

                is JsonObject -> {
                    val content = listOf("content", "memory", "text", "body", "value", "conversations_memory")
                        .firstNotNullOfOrNull { element[it]?.asReadableString()?.takeIf(String::isNotBlank) }
                        ?: formatJsonObjectBody(element)
                    if (content.isBlank()) return@forEachIndexed

                    val rawTitle = listOf("title", "name", "topic", "key", "id")
                        .firstNotNullOfOrNull { element[it]?.asReadableString()?.takeIf(String::isNotBlank) }
                    val description = element["description"]?.asReadableString().orEmpty()
                    val aliases = (element["aliases"] as? JsonArray)
                        ?.mapNotNull { it.asReadableString()?.trim()?.takeIf(String::isNotEmpty) }
                        .orEmpty()
                    val explicitPath = element["path"]?.asReadableString()

                    val slug = slugify(rawTitle ?: "$baseName-${index + 1}").ifEmpty { "memory-${index + 1}" }
                    val targetPath = explicitPath?.takeIf { it.isNotBlank() } ?: "topics/$slug.md"
                    val title = rawTitle?.trim() ?: memoryTitleOf(slug)

                    out.add(
                        targetPath to composeMemoryMarkdown(
                            name = slug,
                            title = title,
                            description = description,
                            aliases = aliases,
                            body = content,
                        )
                    )
                }

                else -> {
                    val text = element.asReadableString()
                    if (!text.isNullOrBlank()) plainStrings.add(text)
                }
            }
        }

        if (plainStrings.isNotEmpty()) {
            val slug = slugify(baseName).ifEmpty { "imported-memories" }
            val body = plainStrings.joinToString("\n") { "- $it" }
            out.add(
                0,
                "topics/$slug.md" to composeMemoryMarkdown(
                    name = slug,
                    title = memoryTitleOf(slug),
                    description = "Imported memory items",
                    body = body,
                ),
            )
        }

        return out
    }

    private fun formatJsonObjectBody(obj: JsonObject): String = buildString {
        obj.forEach { (key, value) ->
            val rendered = value.asReadableString() ?: return@forEach
            if (rendered.isBlank()) return@forEach
            append("## ")
            append(memoryTitleOf(key))
            append("\n\n")
            append(rendered.trim())
            append("\n\n")
        }
    }.trim()

    private fun JsonElement.asReadableString(): String? = when (this) {
        is JsonPrimitive -> contentOrNull
        is JsonArray -> mapNotNull { it.asReadableString()?.takeIf(String::isNotBlank) }
            .joinToString("\n") { "- $it" }
            .ifBlank { null }

        is JsonObject -> formatJsonObjectBody(this).ifBlank { null }
    }

    private fun ensureFrontmatter(sourcePath: String, content: String): String {
        val parsed = SkillFrontmatterParser.parse(content)
        if (parsed.toMap().isNotEmpty()) return content

        val baseName = sourcePath.substringAfterLast('/')
            .substringBeforeLast('.')
        val slug = slugify(baseName).ifEmpty { "memory" }
        return composeMemoryMarkdown(
            name = slug,
            title = memoryTitleOf(slug),
            body = content,
        )
    }

    private fun composeMemoryMarkdown(
        name: String,
        title: String? = null,
        description: String? = null,
        aliases: List<String> = emptyList(),
        body: String,
    ): String {
        val values = linkedMapOf<String, Any?>("name" to name)
        title?.replace(Regex("\\s+"), " ")?.trim()?.takeIf { it.isNotEmpty() }?.let { values["title"] = it }
        description?.replace(Regex("\\s+"), " ")?.trim()?.takeIf { it.isNotEmpty() }?.let { values["description"] = it }
        aliases.takeIf { it.isNotEmpty() }?.let { values["aliases"] = it }
        return SkillFrontmatterParser.compose(values, body)
    }

    internal fun toMemoryPath(relativePath: String): String? {
        val clean = relativePath.replace('\\', '/').trim().trimStart('/')
        if (clean.isEmpty()) return null

        val lower = clean.lowercase(Locale.ROOT)
        if (lower in rootKeepFiles) {
            return MemoryFile.normalizePath("/$lower")
        }

        val rawSegments = clean.split('/').filter { it.isNotBlank() }
        if (rawSegments.isEmpty()) return null

        val fileWithoutExt = rawSegments.last().substringBeforeLast('.')
        val fileSlug = slugify(fileWithoutExt).ifEmpty { "memory" }

        val firstLower = rawSegments.first().lowercase(Locale.ROOT)
        val candidate = if (rawSegments.size >= 2 && firstLower in allowedTopDirs) {
            val middle = rawSegments.drop(1).dropLast(1).mapNotNull { seg ->
                slugify(seg).takeIf { it.isNotEmpty() }
            }
            val dir = (listOf(firstLower) + middle).joinToString("/")
            "/$dir/$fileSlug.md"
        } else {
            val combinedSlug = slugify(rawSegments.dropLast(1).plus(fileWithoutExt).joinToString("-"))
                .ifEmpty { fileSlug }
            "/topics/$combinedSlug.md"
        }

        val trimmed = if (candidate.length > MAX_PATH_LENGTH) {
            val prefix = candidate.substringBeforeLast('/')
            val maxNameLen = (MAX_PATH_LENGTH - prefix.length - 4).coerceAtLeast(8)
            val truncatedName = candidate.substringAfterLast('/')
                .removeSuffix(".md")
                .take(maxNameLen)
                .trimEnd('-')
            "$prefix/$truncatedName.md"
        } else {
            candidate
        }

        return MemoryFile.normalizePath(trimmed)
    }

    internal fun splitIntoParts(path: String, content: String): List<Pair<String, String>> {
        if (content.toByteArray(Charsets.UTF_8).size <= MemoryFile.MAX_BYTES) {
            return listOf(path to content)
        }

        val baseFrontmatter = SkillFrontmatterParser.parse(content).toMap().toMutableMap()
        val body = SkillFrontmatterParser.extractBody(content).trim()
        val baseTitle = (baseFrontmatter["title"] as? String)?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: memoryTitleOf(path.substringAfterLast('/').removeSuffix(".md"))
        val baseName = path.substringAfterLast('/').removeSuffix(".md")
        val dir = path.substringBeforeLast('/').ifEmpty { "" }

        val overheadReserve = 512
        val maxBodyBytes = (MemoryFile.MAX_BYTES - overheadReserve).coerceAtLeast(4096)

        val chunks = chunkTextByUtf8Bytes(body, maxBodyBytes)
        return chunks.mapIndexed { idx, chunk ->
            val partNum = idx + 1
            val partName = "$baseName-part-$partNum"
            val partPathRaw = "$dir/$partName.md"
            val partPath = MemoryFile.normalizePath(partPathRaw) ?: path

            val fm = LinkedHashMap<String, Any?>()
            fm["name"] = partName
            fm["title"] = "$baseTitle (Part $partNum)"
            baseFrontmatter.forEach { (k, v) ->
                if (k != "name" && k != "title") fm[k] = v
            }
            partPath to SkillFrontmatterParser.compose(fm, chunk)
        }
    }

    private fun chunkTextByUtf8Bytes(text: String, maxBytes: Int): List<String> {
        val result = mutableListOf<String>()
        val paragraphs = text.split(Regex("\n\n+"))
        val current = StringBuilder()
        var currentBytes = 0

        fun flush() {
            val s = current.toString().trim()
            if (s.isNotEmpty()) result.add(s)
            current.clear()
            currentBytes = 0
        }

        for (para in paragraphs) {
            val paraBytes = para.toByteArray(Charsets.UTF_8).size
            if (paraBytes > maxBytes) {
                flush()
                // Split oversized paragraph by lines, then by code-point-safe UTF-8 byte boundary
                val lines = para.split('\n')
                for (line in lines) {
                    val lineBytes = line.toByteArray(Charsets.UTF_8).size
                    if (lineBytes > maxBytes) {
                        flush()
                        var start = 0
                        while (start < line.length) {
                            var end = start
                            var accBytes = 0
                            while (end < line.length) {
                                val cp = line.codePointAt(end)
                                val charLen = Character.charCount(cp)
                                val cpBytes = line.substring(end, end + charLen).toByteArray(Charsets.UTF_8).size
                                if (accBytes + cpBytes > maxBytes && end > start) break
                                accBytes += cpBytes
                                end += charLen
                            }
                            result.add(line.substring(start, end))
                            start = end
                        }
                    } else {
                        val sepBytes = if (currentBytes > 0) 1 else 0
                        if (currentBytes + sepBytes + lineBytes > maxBytes) flush()
                        if (current.isNotEmpty()) {
                            current.append('\n')
                            currentBytes += 1
                        }
                        current.append(line)
                        currentBytes += lineBytes
                    }
                }
            } else {
                val sepBytes = if (currentBytes > 0) 2 else 0
                if (currentBytes + sepBytes + paraBytes > maxBytes) flush()
                if (current.isNotEmpty()) {
                    current.append("\n\n")
                    currentBytes += 2
                }
                current.append(para)
                currentBytes += paraBytes
            }
        }
        flush()
        return result.ifEmpty { listOf(text.take(maxBytes)) }
    }

    private fun readBoundedBytes(
        inputStream: InputStream,
        maxBytes: Long,
        limitMessage: String,
    ): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(COPY_BUFFER_SIZE)
        var total = 0L
        while (true) {
            val read = inputStream.read(buffer)
            if (read == -1) break
            total += read
            if (total > maxBytes) throw ImportLimitException(limitMessage)
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    private fun isProbablyBinary(bytes: ByteArray): Boolean {
        val checkLen = minOf(bytes.size, 4096)
        for (i in 0 until checkLen) {
            if (bytes[i] == 0.toByte()) return true
        }
        return false
    }

    private fun slugify(raw: String): String =
        raw.lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
}
