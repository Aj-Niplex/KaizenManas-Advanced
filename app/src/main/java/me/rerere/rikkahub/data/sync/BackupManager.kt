package me.rerere.rikkahub.data.sync

import android.content.Context
import android.os.Build
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import me.rerere.rikkahub.BuildConfig
import me.rerere.rikkahub.data.datastore.Settings
import me.rerere.rikkahub.data.datastore.SettingsStore
import me.rerere.rikkahub.data.datastore.migration.SettingsJsonMigrator
import me.rerere.rikkahub.data.db.AppDatabase
import me.rerere.rikkahub.data.db.AppDatabaseFactory
import me.rerere.rikkahub.data.db.SQLiteConfiguration
import me.rerere.rikkahub.data.files.FileFolders
import me.rerere.rikkahub.data.files.MediaCreationFiles
import me.rerere.rikkahub.data.secret.PortableSecretEntry
import me.rerere.rikkahub.data.secret.SecretVault
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

@Serializable
data class KaizenBackupManifest(
    val format: String = "kaizenmanas-backup-v2",
    val schemaVersion: Int = 2,
    val appVersion: String = BuildConfig.VERSION_NAME,
    val appVersionCode: String = BuildConfig.VERSION_CODE.toString(),
    val createdAtIso: String = Instant.now().toString(),
    val deviceModel: String = "${Build.MANUFACTURER} ${Build.MODEL}",
    val includesDatabase: Boolean = true,
    val includesFiles: Boolean = true,
    val secretsCount: Int = 0,
    val sharedPrefsFilesCount: Int = 0,
    val workspaceFilesCount: Int = 0,
    val obsidianFilesCount: Int = 0,
    val agentHubIncluded: Boolean = false,
    val attachmentFilesCount: Int = 0,
    val sha256: Map<String, String> = emptyMap(),
)

@Serializable
private data class PortableSecretsEnvelope(
    val version: Int = 2,
    val exportedAtMillis: Long = System.currentTimeMillis(),
    val secrets: List<PortableSecretEntry> = emptyList(),
)

@Serializable
private data class SharedPrefEntry(
    val type: String, // "string" | "boolean" | "int" | "long" | "float" | "string_set"
    val value: String,
)

@Serializable
private data class SharedPrefsEnvelope(
    val version: Int = 2,
    val stores: Map<String, Map<String, SharedPrefEntry>> = emptyMap(),
)

/**
 * KaizenManas Advanced Backup Format v2 (instant-transfer across devices).
 *
 * Includes:
 * - `kaizen_manifest.json` (schema v2, inventory counts, SHA-256 checksums)
 * - `settings.json` (providers, models, assistants, MCP, TTS/STT, UI, Auto Mode, HiddenCloud)
 * - `env_secrets.json` (portable SecretVault API keys & env vars, re-encrypted on target device)
 * - `shared_prefs.json` (app & floating-window SharedPreferences)
 * - `rikka_hub.db` (chats, messages, memories, workspaces DB, media creations)
 * - `kaizen_hub/` (Multi-Agent Org Hierarchy, groups, DMs, scheduled delegations, todos)
 * - `obsidian_vaults/` (`user/` + `agent/` dual vaults)
 * - `workspaces/` (all workspace project files, `.env`, `.bashrc`, scripts — skipping `_shared_linux/` & `rootfs/`)
 * - `upload/`, `skills/`, `fonts/`, `media_creation/`, `generated_images/`, `images/`, `chat_drafts/`
 *
 * Fully backward-compatible with legacy v1 backups.
 */
class BackupManager(
    private val context: Context,
    private val database: AppDatabase,
    private val settingsStore: SettingsStore,
    private val json: Json,
) {
    private val restoreMutex = Mutex()

    suspend fun createBackup(includeDatabase: Boolean, includeFiles: Boolean): File = withContext(Dispatchers.IO) {
        val timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"))
        val archive = File.createTempFile("kaizenmanas_backup_${timestamp}_", ".zip", context.cacheDir)
        val staging = Files.createTempDirectory(context.cacheDir.toPath(), "backup-").toFile()
        try {
            val settings = settingsStore.awaitLoaded()
            val checksums = linkedMapOf<String, String>()
            var secretsCount = 0
            var sharedPrefsFilesCount = 0
            var workspaceFilesCount = 0
            var obsidianFilesCount = 0
            var agentHubIncluded = false
            var attachmentFilesCount = 0

            ZipOutputStream(FileOutputStream(archive)).use { zip ->
                // 1. Settings
                val settingsBytes = json.encodeSettings(settings, settingsStore.launchCountFlow.first())
                    .toByteArray(Charsets.UTF_8)
                checksums["settings.json"] = sha256Hex(settingsBytes)
                addBytes(zip, settingsBytes, "settings.json")

                // 2. Portable SecretVault & Env Secrets (re-encrypted on target device during restore)
                val portableSecrets = runCatching { SecretVault(context).exportPortableSecrets() }
                    .onFailure { Log.w(TAG, "Failed to export portable secrets", it) }
                    .getOrDefault(emptyList())
                secretsCount = portableSecrets.size
                val secretsBytes = json.encodeToString(
                    PortableSecretsEnvelope(secrets = portableSecrets)
                ).toByteArray(Charsets.UTF_8)
                checksums[ENV_SECRETS_ENTRY] = sha256Hex(secretsBytes)
                addBytes(zip, secretsBytes, ENV_SECRETS_ENTRY)

                // 3. SharedPreferences snapshot
                val sharedPrefsEnvelope = exportSharedPrefs(context)
                sharedPrefsFilesCount = sharedPrefsEnvelope.stores.size
                val prefsBytes = json.encodeToString(sharedPrefsEnvelope).toByteArray(Charsets.UTF_8)
                checksums[SHARED_PREFS_ENTRY] = sha256Hex(prefsBytes)
                addBytes(zip, prefsBytes, SHARED_PREFS_ENTRY)

                // 4. Room SQLite database snapshot
                if (includeDatabase) {
                    val snapshot = File(staging, SQLiteConfiguration.DATABASE_NAME)
                    createDatabaseSnapshot(snapshot)
                    checksums[DatabaseBackup.ARCHIVE_DATABASE] = sha256Hex(snapshot)
                    addFile(zip, snapshot, DatabaseBackup.ARCHIVE_DATABASE)
                }

                // 5. Kaizen Agent Hub state (always backed up even if includeFiles is false, since it's tiny JSON)
                val hubDir = File(context.filesDir, FOLDER_KAIZEN_HUB)
                if (hubDir.isDirectory) {
                    for (file in hubDir.walkTopDown().filter { it.isFile && !Files.isSymbolicLink(it.toPath()) }) {
                        currentCoroutineContext().ensureActive()
                        val relative = file.relativeTo(hubDir).invariantSeparatorsPath
                        PendingRestore.resolveInside(hubDir, relative)
                        addFile(zip, file, "$FOLDER_KAIZEN_HUB/$relative")
                        agentHubIncluded = true
                    }
                }

                // 6. Files, Obsidian Dual-Vaults, Workspaces (.env & project files), Skills, Media, Drafts
                if (includeFiles) {
                    for (folder in ATTACHMENT_FOLDERS) {
                        val directory = File(context.filesDir, folder)
                        if (!directory.isDirectory) continue
                        val files = if (folder in NESTED_ATTACHMENT_FOLDERS) {
                            directory.walkTopDown()
                                .onEnter { dir -> shouldIncludeDirectory(folder, directory, dir) }
                                .asSequence()
                        } else {
                            directory.listFiles().orEmpty().asSequence()
                        }
                        for (file in files.filter { it.isFile && !Files.isSymbolicLink(it.toPath()) }) {
                            currentCoroutineContext().ensureActive()
                            if (folder == FileFolders.MEDIA_CREATION &&
                                file.name.endsWith(MediaCreationFiles.PARTIAL_SUFFIX)
                            ) {
                                continue
                            }
                            if (folder == FOLDER_WORKSPACES && file.length() > MAX_WORKSPACE_FILE_BYTES) {
                                // Skip massive build artifacts/blobs while keeping all source code, configs, and .env files.
                                continue
                            }
                            val relative = file.relativeTo(directory).invariantSeparatorsPath
                            PendingRestore.resolveInside(directory, relative)
                            addFile(zip, file, "$folder/$relative")
                            when (folder) {
                                FOLDER_WORKSPACES -> workspaceFilesCount++
                                FOLDER_OBSIDIAN_VAULTS -> obsidianFilesCount++
                                else -> attachmentFilesCount++
                            }
                        }
                    }
                }

                // 7. KaizenManas v2 Manifest
                val manifest = KaizenBackupManifest(
                    includesDatabase = includeDatabase,
                    includesFiles = includeFiles,
                    secretsCount = secretsCount,
                    sharedPrefsFilesCount = sharedPrefsFilesCount,
                    workspaceFilesCount = workspaceFilesCount,
                    obsidianFilesCount = obsidianFilesCount,
                    agentHubIncluded = agentHubIncluded,
                    attachmentFilesCount = attachmentFilesCount,
                    sha256 = checksums,
                )
                addBytes(zip, json.encodeToString(manifest).toByteArray(Charsets.UTF_8), MANIFEST_ENTRY)
            }
            archive
        } catch (e: Throwable) {
            archive.delete()
            throw e
        } finally {
            staging.deleteRecursively()
        }
    }

    suspend fun stageRestore(archive: File, includeDatabase: Boolean, includeFiles: Boolean) =
        withContext(Dispatchers.IO) {
            restoreMutex.withLock {
                val restore = pendingRestore(context)
                val staging = restore.createStagingDirectory()
                try {
                    val payload = File(staging, "payload")
                    val stagedDatabase = File(payload, "database/${SQLiteConfiguration.DATABASE_NAME}")
                    val stagedWal = File(stagedDatabase.path + "-wal")
                    val seen = mutableSetOf<String>()
                    var restoredEntries = 0
                    var manifest: KaizenBackupManifest? = null

                    ZipFile(archive).use { zip ->
                        for (entry in zip.entries()) {
                            currentCoroutineContext().ensureActive()
                            if (entry.isDirectory) continue
                            val target = when (entry.name) {
                                MANIFEST_ENTRY -> {
                                    val text = zip.getInputStream(entry).bufferedReader().use { it.readText() }
                                    manifest = runCatching { json.decodeFromString<KaizenBackupManifest>(text) }.getOrNull()
                                    null
                                }
                                "settings.json" -> File(staging, "settings.json")
                                ENV_SECRETS_ENTRY -> File(staging, ENV_SECRETS_ENTRY)
                                SHARED_PREFS_ENTRY -> File(staging, SHARED_PREFS_ENTRY)
                                DatabaseBackup.ARCHIVE_DATABASE -> if (includeDatabase) stagedDatabase else null
                                DatabaseBackup.WAL -> if (includeDatabase) stagedWal else null
                                DatabaseBackup.SHM -> null // Rebuilt by SQLite; never restore shared-memory state.
                                else -> when {
                                    isAlwaysRestoredFolder(entry.name) ->
                                        PendingRestore.resolveInside(File(payload, "files"), entry.name)
                                    includeFiles && isAttachment(entry.name) ->
                                        PendingRestore.resolveInside(File(payload, "files"), entry.name)
                                    else -> null
                                }
                            } ?: continue
                            require(seen.add(entry.name)) { "Duplicate backup entry: ${entry.name}" }
                            check(target.parentFile!!.isDirectory || target.parentFile!!.mkdirs()) {
                                "Cannot create backup staging directory"
                            }
                            zip.getInputStream(entry).use { input ->
                                FileOutputStream(target).use { output ->
                                    input.copyTo(output)
                                    output.fd.sync()
                                }
                            }
                            restoredEntries++
                        }
                    }
                    require(restoredEntries > 0) { "No selected data found in the backup" }
                    require(!stagedWal.exists() || stagedDatabase.exists()) { "Backup WAL has no matching database" }

                    // Verify SHA-256 checksums for core v2 entries if manifest is present
                    manifest?.sha256?.let { hashes ->
                        hashes["settings.json"]?.let { expected ->
                            val f = File(staging, "settings.json")
                            if (f.exists()) require(sha256Hex(f) == expected) { "Corrupted settings.json in backup" }
                        }
                        hashes[ENV_SECRETS_ENTRY]?.let { expected ->
                            val f = File(staging, ENV_SECRETS_ENTRY)
                            if (f.exists()) require(sha256Hex(f) == expected) { "Corrupted env_secrets.json in backup" }
                        }
                        if (includeDatabase) {
                            hashes[DatabaseBackup.ARCHIVE_DATABASE]?.let { expected ->
                                if (stagedDatabase.exists()) {
                                    require(sha256Hex(stagedDatabase) == expected) { "Corrupted database in backup" }
                                }
                            }
                        }
                    }

                    if (stagedDatabase.exists()) {
                        DatabaseBackup.normalize(context, stagedDatabase)
                        // Reject unsupported schemas before publishing; run supported old migrations on the copy.
                        val room = AppDatabaseFactory.create(context, stagedDatabase.absolutePath)
                        try {
                            DatabaseBackup.checkpoint(room.openHelper.writableDatabase)
                        } finally {
                            room.close()
                        }
                        DatabaseBackup.removeSidecars(stagedDatabase)
                    }

                    val settingsFile = File(staging, "settings.json")
                    if (settingsFile.exists()) {
                        val migrated = SettingsJsonMigrator.migrate(settingsFile.readText())
                        val settings = json.decodeFromString<Settings>(migrated)
                        require(!settings.init) { "Backup contains uninitialized settings" }
                        PendingRestore.writeDurably(
                            settingsFile,
                            json.encodeSettings(settings, json.launchCountOf(migrated))
                        )
                    }
                    currentCoroutineContext().ensureActive()
                    restore.publish(staging)
                } finally {
                    staging.deleteRecursively()
                }
            }
        }

    private fun shouldIncludeDirectory(folder: String, root: File, dir: File): Boolean {
        if (dir == root) return true
        if (Files.isSymbolicLink(dir.toPath())) return false
        if (folder == FOLDER_WORKSPACES) {
            val name = dir.name
            // Skip shared Linux OS rootfs binaries (~500MB) and per-workspace rootfs/cache dirs.
            // All user project files, .env, .bashrc, scripts, and configs are preserved!
            if (name == "_shared_linux" || name == "rootfs" || name == ".cache" || name == "node_modules") {
                return false
            }
        }
        return true
    }

    private fun createDatabaseSnapshot(destination: File) {
        try {
            DatabaseBackup.createSnapshot(database.openHelper.writableDatabase, destination)
        } catch (e: Exception) {
            Log.w(TAG, "Room snapshot failed, falling back to the database file", e)
            check(!destination.exists() || destination.delete()) { "Cannot remove partial snapshot" }
            try {
                DatabaseBackup.createFileSnapshot(
                    context,
                    context.getDatabasePath(SQLiteConfiguration.DATABASE_NAME),
                    destination
                )
            } catch (fallback: Exception) {
                e.addSuppressed(fallback)
                throw e
            }
        }
    }

    private fun isAlwaysRestoredFolder(name: String): Boolean {
        val folder = name.substringBefore('/')
        return folder == FOLDER_KAIZEN_HUB && '/' in name && name.substringAfter('/').isNotBlank()
    }

    private fun isAttachment(name: String): Boolean {
        val folder = name.substringBefore('/')
        if (folder !in ATTACHMENT_FOLDERS || '/' !in name) return false
        val relative = name.substringAfter('/')
        require(relative.isNotBlank()) { "Invalid backup attachment: $name" }
        require(folder in NESTED_ATTACHMENT_FOLDERS || '/' !in relative) { "Invalid backup attachment: $name" }
        return true
    }

    private fun addFile(zip: ZipOutputStream, file: File, name: String) {
        zip.putNextEntry(ZipEntry(name))
        file.inputStream().use { it.copyTo(zip) }
        zip.closeEntry()
    }

    private fun addBytes(zip: ZipOutputStream, bytes: ByteArray, name: String) {
        zip.putNextEntry(ZipEntry(name))
        zip.write(bytes)
        zip.closeEntry()
    }

    companion object {
        private const val TAG = "BackupManager"
        private const val MANIFEST_ENTRY = "kaizen_manifest.json"
        private const val ENV_SECRETS_ENTRY = "env_secrets.json"
        private const val SHARED_PREFS_ENTRY = "shared_prefs.json"
        private const val FOLDER_KAIZEN_HUB = "kaizen_hub"
        private const val FOLDER_OBSIDIAN_VAULTS = "obsidian_vaults"
        private const val FOLDER_WORKSPACES = "workspaces"
        private const val FOLDER_GENERATED_IMAGES = "generated_images"
        private const val FOLDER_IMAGES = "images"
        private const val MAX_WORKSPACE_FILE_BYTES = 25L * 1024L * 1024L // 25 MB per file cap

        private val SHARED_PREF_NAMES = listOf(
            "rikkahub.preferences",
            "chat_floating_window_prefs",
        )

        private val ATTACHMENT_FOLDERS = listOf(
            FileFolders.UPLOAD,
            FileFolders.SKILLS,
            FileFolders.FONTS,
            FileFolders.MEDIA_CREATION,
            FileFolders.CHAT_DRAFTS,
            FOLDER_GENERATED_IMAGES,
            FOLDER_IMAGES,
            FOLDER_OBSIDIAN_VAULTS,
            FOLDER_WORKSPACES,
        )

        /** Backed up with their subdirectories; the other folders only contain top-level files. */
        private val NESTED_ATTACHMENT_FOLDERS = setOf(
            FileFolders.SKILLS,
            FileFolders.MEDIA_CREATION,
            FOLDER_GENERATED_IMAGES,
            FOLDER_IMAGES,
            FOLDER_OBSIDIAN_VAULTS,
            FOLDER_WORKSPACES,
        )

        private const val LAUNCH_COUNT_KEY = "launchCount"

        private fun sha256Hex(bytes: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

        private fun sha256Hex(file: File): String {
            val md = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buf = ByteArray(8192)
                while (true) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    md.update(buf, 0, read)
                }
            }
            return md.digest().joinToString("") { "%02x".format(it) }
        }

        private fun exportSharedPrefs(context: Context): SharedPrefsEnvelope {
            val stores = linkedMapOf<String, Map<String, SharedPrefEntry>>()
            for (name in SHARED_PREF_NAMES) {
                val prefs = context.getSharedPreferences(name, Context.MODE_PRIVATE)
                val all = prefs.all
                if (all.isEmpty()) continue
                val mapped = linkedMapOf<String, SharedPrefEntry>()
                for ((k, v) in all) {
                    val entry = when (v) {
                        is String -> SharedPrefEntry("string", v)
                        is Boolean -> SharedPrefEntry("boolean", v.toString())
                        is Int -> SharedPrefEntry("int", v.toString())
                        is Long -> SharedPrefEntry("long", v.toString())
                        is Float -> SharedPrefEntry("float", v.toString())
                        is Set<*> -> SharedPrefEntry(
                            "string_set",
                            v.filterIsInstance<String>().joinToString("\u001F")
                        )
                        else -> null
                    }
                    if (entry != null) mapped[k] = entry
                }
                if (mapped.isNotEmpty()) stores[name] = mapped
            }
            return SharedPrefsEnvelope(stores = stores)
        }

        private fun restoreSharedPrefs(context: Context, json: Json, file: File) {
            if (!file.isFile) return
            val envelope = runCatching {
                json.decodeFromString<SharedPrefsEnvelope>(file.readText())
            }.getOrNull() ?: return
            for ((storeName, entries) in envelope.stores) {
                if (storeName !in SHARED_PREF_NAMES) continue
                val editor = context.getSharedPreferences(storeName, Context.MODE_PRIVATE).edit()
                for ((k, entry) in entries) {
                    when (entry.type) {
                        "string" -> editor.putString(k, entry.value)
                        "boolean" -> editor.putBoolean(k, entry.value.toBoolean())
                        "int" -> entry.value.toIntOrNull()?.let { editor.putInt(k, it) }
                        "long" -> entry.value.toLongOrNull()?.let { editor.putLong(k, it) }
                        "float" -> entry.value.toFloatOrNull()?.let { editor.putFloat(k, it) }
                        "string_set" -> {
                            val set = if (entry.value.isEmpty()) emptySet() else entry.value.split("\u001F").toSet()
                            editor.putStringSet(k, set)
                        }
                    }
                }
                editor.commit()
            }
        }

        private fun Json.encodeSettings(settings: Settings, launchCount: Int): String {
            val fields = encodeToJsonElement(settings).jsonObject + (LAUNCH_COUNT_KEY to JsonPrimitive(launchCount))
            return encodeToString(JsonObject(fields))
        }

        private fun Json.launchCountOf(settingsJson: String): Int =
            parseToJsonElement(settingsJson).jsonObject[LAUNCH_COUNT_KEY]?.jsonPrimitive?.intOrNull ?: 0

        private fun pendingRestore(context: Context) = PendingRestore(
            root = File(context.noBackupFilesDir, "backup-restore"),
            databaseFile = context.getDatabasePath(SQLiteConfiguration.DATABASE_NAME),
            filesDir = context.filesDir,
        )

        /** Must finish before Koin, Room, SettingsStore or any background consumers are initialized. */
        suspend fun applyPendingRestore(context: Context, json: Json): Boolean = withContext(Dispatchers.IO) {
            pendingRestore(context).apply(
                restoreSettings = { settingsJson ->
                    SettingsStore.restoreBeforeInitialization(
                        context = context,
                        settings = json.decodeFromString<Settings>(settingsJson),
                        launchCount = json.launchCountOf(settingsJson),
                    )
                },
                restoreExtras = { pendingDir ->
                    // 1. Re-encrypt portable SecretVault & Env secrets onto this device's Keystore
                    val envSecretsFile = File(pendingDir, ENV_SECRETS_ENTRY)
                    if (envSecretsFile.isFile) {
                        runCatching {
                            val envelope = json.decodeFromString<PortableSecretsEnvelope>(envSecretsFile.readText())
                            if (envelope.secrets.isNotEmpty()) {
                                val count = SecretVault(context).importPortableSecrets(envelope.secrets)
                                Log.i(TAG, "Restored & re-encrypted $count SecretVault/Env entries")
                            }
                        }.onFailure {
                            Log.e(TAG, "Failed to restore portable secrets", it)
                        }
                    }
                    // 2. Restore SharedPreferences
                    restoreSharedPrefs(context, json, File(pendingDir, SHARED_PREFS_ENTRY))
                },
            )
        }
    }
}
