package me.rerere.workspace

import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.security.MessageDigest

class WorkspaceManager(
    private val baseDir: File,
    private val config: WorkspaceConfig = WorkspaceConfig(),
    private val shellRunner: WorkspaceShellRunner = HostShellRunner(),
    private val bindMounts: List<WorkspaceBindMount> = emptyList(),
) {
    private val fileSystem = WorkspaceFileSystem(config)

    init {
        baseDir.mkdirs()
    }

    /**
     * 工作区的目录约定。
     *
     * [extraMounts] 是单个工作区自己的挂载 (如用户配置的外部存储目录), 叠加在全局挂载表之后;
     * 下面凡是带这个参数的方法, 调用方需传入同一份列表, 否则 PRoot 内外看到的路径会对不上。
     */
    fun layout(extraMounts: List<WorkspaceBindMount> = emptyList()): WorkspaceLayout {
        val (writable, approval) = mountsOf(extraMounts).partition { it.writable }
        return WorkspaceLayout(
            workspaceDir = ROOTFS_WORKSPACE_DIR,
            writableRoots = listOf(ROOTFS_WORKSPACE_DIR, "/tmp") + writable.map { it.target.trimEnd('/') },
            approvalRoots = approval.map { it.target.trimEnd('/') },
        )
    }

    fun backend(
        root: String,
        shellCompatibilityMode: Boolean = false,
        extraMounts: List<WorkspaceBindMount> = emptyList(),
    ): WorkspaceBackend = LocalWorkspaceBackend(this, root, shellCompatibilityMode, extraMounts)

    private fun mountsOf(extraMounts: List<WorkspaceBindMount>): List<WorkspaceBindMount> =
        if (extraMounts.isEmpty()) bindMounts else bindMounts + extraMounts

    /**
     * PRoot 会跳过不存在的源目录, 这时 Rootfs 里对应路径落回 Rootfs 自身:
     * 写入能「成功」, 文件却不在挂载源里, 文件工具也读不到。工作区挂载失效时直接报错。
     */
    private fun requireMountsAvailable(extraMounts: List<WorkspaceBindMount>) {
        val unavailable = extraMounts.filterNot { it.source.isDirectory }
        if (unavailable.isNotEmpty()) {
            throw WorkspaceMountUnavailableException(unavailable.map { it.target })
        }
    }

    fun ensureWorkspace(root: String): File {
        val dir = workspaceDir(root)
        filesDir(root).mkdirs()
        linuxDir(root).mkdirs()
        tempDir(root).mkdirs()
        return dir
    }

    private fun isCustomAbsoluteRoot(root: String): Boolean = root.startsWith("/")

    private fun customMetaDir(root: String): File {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(root.toByteArray(StandardCharsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
            .take(16)
        return File(baseDir, "_custom_$digest")
    }

    fun workspaceDir(root: String): File {
        requireValidRoot(root)
        return if (isCustomAbsoluteRoot(root)) File(root) else File(baseDir, root)
    }

    fun filesDir(root: String): File {
        requireValidRoot(root)
        return if (isCustomAbsoluteRoot(root)) File(root) else File(File(baseDir, root), FILES_DIR)
    }

    fun sharedLinuxDir(): File = File(baseDir, SHARED_LINUX_DIR)

    fun hasSharedRootfs(): Boolean = isUsableRootfs(sharedLinuxDir())

    fun legacyLinuxDir(root: String): File {
        requireValidRoot(root)
        return if (isCustomAbsoluteRoot(root)) File(customMetaDir(root), LINUX_DIR) else File(File(baseDir, root), LINUX_DIR)
    }

    /**
     * All local workspaces share a single global Linux rootfs ([sharedLinuxDir]) so packages are
     * downloaded and stored once while each workspace keeps its own isolated `/workspace` filesDir.
     * Falls back to an existing per-workspace [legacyLinuxDir] if present before migration.
     */
    fun linuxDir(root: String): File {
        requireValidRoot(root)
        val shared = sharedLinuxDir()
        if (isUsableRootfs(shared)) return shared
        val legacy = legacyLinuxDir(root)
        if (isUsableRootfs(legacy)) return legacy
        return shared
    }

    /**
     * Promotes the first usable per-workspace legacy rootfs into [sharedLinuxDir] so existing
     * installations immediately become shared across all workspaces without re-downloading.
     */
    fun migrateLegacyRootfsIfNeeded(roots: Collection<String>): Boolean {
        val shared = sharedLinuxDir()
        if (isUsableRootfs(shared)) return false
        for (root in roots) {
            val legacy = runCatching { legacyLinuxDir(root) }.getOrNull() ?: continue
            if (isUsableRootfs(legacy)) {
                if (shared.exists()) shared.deleteRecursively()
                if (legacy.renameTo(shared)) {
                    return true
                }
            }
        }
        return false
    }

    fun tempDir(root: String): File {
        requireValidRoot(root)
        return if (isCustomAbsoluteRoot(root)) File(customMetaDir(root), TEMP_DIR) else File(File(baseDir, root), TEMP_DIR)
    }

    fun hasRootfs(root: String): Boolean = isUsableRootfs(linuxDir(root))

    fun rootfsShell(root: String): String = rootfsShell(linuxDir(root))

    fun deleteWorkspace(root: String): Boolean {
        requireValidRoot(root)
        // For custom registered folders, only delete the app-private PRoot metadata — NEVER delete the user's folder on disk!
        return if (isCustomAbsoluteRoot(root)) {
            customMetaDir(root).deleteRecursively()
        } else {
            File(baseDir, root).deleteRecursively()
        }
    }

    fun listFiles(
        root: String,
        path: String = "",
        area: WorkspaceStorageArea = WorkspaceStorageArea.FILES,
    ): List<WorkspaceFileEntry> =
        fileSystem.list(areaDir(root, area), path)

    fun readText(
        root: String,
        path: String,
        charset: Charset = StandardCharsets.UTF_8,
    ): String = fileSystem.readText(filesDir(root), path, charset)

    fun writeText(
        root: String,
        path: String,
        text: String,
        overwrite: Boolean = true,
        charset: Charset = StandardCharsets.UTF_8,
    ): WorkspaceFileEntry = fileSystem.writeText(filesDir(root), path, text, overwrite, charset)

    fun importFile(
        root: String,
        destinationPath: String,
        area: WorkspaceStorageArea = WorkspaceStorageArea.FILES,
        fileName: String,
        inputStream: InputStream,
    ): WorkspaceFileEntry {
        val areaRoot = areaDir(root, area)
        val targetPath = if (destinationPath.isBlank()) fileName else "$destinationPath/$fileName"
        return fileSystem.importBytes(areaRoot, targetPath, inputStream)
    }

    fun createDirectory(
        root: String,
        path: String,
        area: WorkspaceStorageArea = WorkspaceStorageArea.FILES,
    ): WorkspaceFileEntry = fileSystem.createDirectory(areaDir(root, area), path)

    fun fileSize(
        root: String,
        path: String,
        area: WorkspaceStorageArea = WorkspaceStorageArea.FILES,
    ): Long {
        val file = fileSystem.resolve(areaDir(root, area), path)
        require(file.exists()) { "File does not exist: $path" }
        require(file.isFile) { "Path is not a file: $path" }
        return file.length()
    }

    fun resolveFile(
        root: String,
        path: String,
        area: WorkspaceStorageArea = WorkspaceStorageArea.FILES,
    ): File {
        val file = fileSystem.resolve(areaDir(root, area), path)
        require(file.exists()) { "File does not exist: $path" }
        require(file.isFile) { "Path is not a file: $path" }
        return file
    }

    fun exportFile(
        root: String,
        path: String,
        area: WorkspaceStorageArea = WorkspaceStorageArea.FILES,
        outputStream: OutputStream,
    ) {
        val file = fileSystem.resolve(areaDir(root, area), path)
        require(file.exists()) { "File does not exist: $path" }
        require(file.isFile) { "Path is not a file: $path" }
        outputStream.use { out -> file.inputStream().use { it.copyTo(out) } }
    }

    /**
     * 把 Rootfs 内的绝对路径映射到宿主机上的真实文件。
     *
     * bind mount 的 source 本身就是 Android 侧的普通目录, 因此 /skills 这类挂载路径
     * 可以直接用文件 IO 访问, 无需经过 PRoot; 只是 Rootfs 目录里对应位置是个空挂载点,
     * 按 [WorkspaceStorageArea.LINUX] 解析必然落空。
     */
    fun resolveRootfsPath(
        root: String,
        path: String,
        extraMounts: List<WorkspaceBindMount> = emptyList(),
    ): RootfsLocation {
        val trimmed = path.trim().trimEnd('/').ifBlank { "/" }
        require(trimmed.startsWith("/")) { "Rootfs path must be absolute: $path" }

        // 按 target 长度降序, 保证 /a/b 优先于 /a 匹配
        mountsOf(extraMounts).sortedByDescending { it.target.trimEnd('/').length }.forEach { mount ->
            val target = mount.target.trimEnd('/')
            if (trimmed == target) return RootfsLocation(mount.source, "")
            if (trimmed.startsWith("$target/")) {
                return RootfsLocation(mount.source, trimmed.removePrefix("$target/"))
            }
        }

        if (trimmed == ROOTFS_WORKSPACE_DIR || trimmed.startsWith("$ROOTFS_WORKSPACE_DIR/")) {
            return RootfsLocation(
                rootDir = filesDir(root),
                relativePath = trimmed.removePrefix(ROOTFS_WORKSPACE_DIR).trimStart('/'),
            )
        }

        // 内核伪文件系统: 显式拒绝, 而不是回落到一个必然读不到的物理路径
        KERNEL_FS_MOUNTS.firstOrNull { trimmed == it || trimmed.startsWith("$it/") }?.let {
            error("$it is a kernel filesystem and cannot be read as a file, use workspace_shell instead")
        }

        return RootfsLocation(linuxDir(root), trimmed.trimStart('/'))
    }

    fun rootfsFileSize(root: String, path: String, extraMounts: List<WorkspaceBindMount> = emptyList()): Long =
        resolveRootfsFile(root, path, extraMounts).also { it.requireReadableFile(path) }.length()

    fun exportRootfsFile(
        root: String,
        path: String,
        outputStream: OutputStream,
        extraMounts: List<WorkspaceBindMount> = emptyList(),
    ) {
        val file = resolveRootfsFile(root, path, extraMounts)
        file.requireReadableFile(path)
        outputStream.use { out -> file.inputStream().use { it.copyTo(out) } }
    }

    /** Rootfs 内绝对路径对应的宿主机文件, 不检查是否存在 */
    fun resolveRootfsFile(root: String, path: String, extraMounts: List<WorkspaceBindMount> = emptyList()): File {
        val location = resolveRootfsPath(root, path, extraMounts)
        return fileSystem.resolve(location.rootDir, location.relativePath)
    }

    private fun File.requireReadableFile(path: String) {
        require(exists()) { "File does not exist: $path" }
        require(isFile) { "Path is not a file: $path" }
    }

    fun deleteFile(
        root: String,
        path: String,
        recursive: Boolean = false,
        area: WorkspaceStorageArea = WorkspaceStorageArea.FILES,
    ): Boolean =
        fileSystem.delete(areaDir(root, area), path, recursive)

    fun moveFile(root: String, source: String, target: String, overwrite: Boolean = false): WorkspaceFileEntry =
        fileSystem.move(filesDir(root), source, target, overwrite)

    fun glob(root: String, pattern: String, path: String = ""): List<WorkspaceFileEntry> =
        fileSystem.glob(filesDir(root), pattern, path)

    fun grep(
        root: String,
        query: String,
        path: String = "",
        regex: Boolean = false,
        ignoreCase: Boolean = true,
        includeGlob: String? = null,
    ): List<WorkspaceSearchMatch> =
        fileSystem.grep(filesDir(root), query, path, regex, ignoreCase, includeGlob)

    fun executeCommand(
        root: String,
        command: String,
        cwd: String = "",
        timeoutMillis: Long = DEFAULT_COMMAND_TIMEOUT_MS,
        stdin: ByteArray? = null,
        shellCompatibilityMode: Boolean = false,
        extraMounts: List<WorkspaceBindMount> = emptyList(),
    ): WorkspaceCommandResult = shellRunner.execute(
        shellContext(root, command, cwd, timeoutMillis, stdin, shellCompatibilityMode, extraMounts)
    )

    fun startBackgroundCommand(
        root: String,
        command: String,
        cwd: String,
        id: String,
        shellCompatibilityMode: Boolean = false,
        extraMounts: List<WorkspaceBindMount> = emptyList(),
    ): WorkspaceBackgroundCommand = shellRunner.startBackground(
        shellContext(root, command, cwd, 0, null, shellCompatibilityMode, extraMounts),
        id,
    )

    private fun shellContext(
        root: String,
        command: String,
        cwd: String,
        timeoutMillis: Long,
        stdin: ByteArray?,
        shellCompatibilityMode: Boolean,
        extraMounts: List<WorkspaceBindMount>,
    ): WorkspaceShellContext {
        require(command.isNotBlank()) { "Command is required" }
        requireMountsAvailable(extraMounts)
        val workingDir = fileSystem.resolve(filesDir(root), cwd)
        require(workingDir.exists()) { "Working directory does not exist: $cwd" }
        require(workingDir.isDirectory) { "Working path is not a directory: $cwd" }

        return WorkspaceShellContext(
            root = root,
            command = command,
            cwd = cwd,
            filesDir = filesDir(root),
            linuxDir = linuxDir(root),
            tempDir = tempDir(root),
            workingDir = workingDir,
            timeoutMillis = timeoutMillis,
            stdin = stdin,
            bindMounts = mountsOf(extraMounts),
            shellCompatibilityMode = shellCompatibilityMode,
        )
    }

    /** 交互式终端启动前的准备: 补齐目录, 并按当前网络刷新 Rootfs 的 DNS 等配置 */
    fun prepareTerminal(root: String, nameservers: List<String>) {
        ensureWorkspace(root)
        bindMounts.forEach { it.source.mkdirs() }
        RootfsPatcher().patch(linuxDir(root), RootfsPatchOptions(nameservers = nameservers))
    }

    fun terminalLaunch(
        root: String,
        shellCompatibilityMode: Boolean,
        extraMounts: List<WorkspaceBindMount> = emptyList(),
    ): WorkspaceTerminalLaunch? {
        requireMountsAvailable(extraMounts)
        return shellRunner.terminalLaunch(
            WorkspaceTerminalContext(
                filesDir = filesDir(root),
                linuxDir = linuxDir(root),
                tempDir = tempDir(root),
                bindMounts = mountsOf(extraMounts),
                shellCompatibilityMode = shellCompatibilityMode,
            )
        )
    }

    private fun requireValidRoot(root: String) {
        if (isCustomAbsoluteRoot(root)) {
            val cleaned = root.trim().trimEnd('/')
            require(cleaned.isNotEmpty() && cleaned != "/") {
                "Custom terminal root cannot be filesystem root (/)"
            }
            require(!cleaned.contains("..")) {
                "Custom terminal root cannot contain '..': $root"
            }
            val canonical = runCatching { File(cleaned).canonicalPath }.getOrDefault(cleaned)
            val forbidden = listOf("/system", "/proc", "/sys", "/dev", "/vendor", "/apex")
            require(forbidden.none { f -> cleaned == f || cleaned.startsWith("$f/") || canonical == f || canonical.startsWith("$f/") }) {
                "Protected system directory cannot be registered as terminal root: $root"
            }
            val appFilesCanonical = runCatching { baseDir.parentFile?.canonicalPath }.getOrNull()
            val privateSensitive = listOfNotNull(
                appFilesCanonical?.let { "$it/secret_vault" },
                appFilesCanonical?.let { "$it/kaizen_hub" },
            )
            require(privateSensitive.none { p -> canonical == p || canonical.startsWith("$p/") } &&
                !canonical.contains("/secret_vault") && !canonical.contains("/kaizen_hub")) {
                "App-private vault or hub directory cannot be registered as terminal root: $root"
            }
            return
        }
        require(root.matches(ROOT_NAME_REGEX)) {
            "Invalid workspace root name: $root"
        }
    }

    private fun areaDir(root: String, area: WorkspaceStorageArea): File = when (area) {
        WorkspaceStorageArea.FILES -> filesDir(root)
        WorkspaceStorageArea.LINUX -> linuxDir(root)
    }

    fun cleanupAllTempDirs() {
        // Shared Rootfs /tmp and /var/tmp
        val shared = sharedLinuxDir()
        if (shared.isDirectory) {
            File(shared, "tmp").let { if (it.exists()) it.deleteRecursively() }
            File(shared, "var/tmp").let { if (it.exists()) it.deleteRecursively() }
        }
        val roots = baseDir.listFiles()?.filter { it.isDirectory } ?: return
        for (dir in roots) {
            val root = dir.name
            if (root == SHARED_LINUX_DIR || !root.matches(ROOT_NAME_REGEX)) continue
            // PRoot temp files
            tempDir(root).let { if (it.exists()) it.deleteRecursively() }
            // Legacy per-workspace Rootfs /tmp and /var/tmp if still present
            val legacy = File(dir, LINUX_DIR)
            if (legacy.isDirectory) {
                File(legacy, "tmp").let { if (it.exists()) it.deleteRecursively() }
                File(legacy, "var/tmp").let { if (it.exists()) it.deleteRecursively() }
            }
        }
    }

    companion object {
        private const val FILES_DIR = "files"
        private const val LINUX_DIR = "linux"
        private const val SHARED_LINUX_DIR = "_shared_linux"
        private const val TEMP_DIR = "tmp"
        const val DEFAULT_COMMAND_TIMEOUT_MS = 30_000L

        /** Rootfs 内工作区文件区的挂载点 */
        const val ROOTFS_WORKSPACE_DIR = "/workspace"

        /** Rootfs 内执行命令时的 HOME */
        const val ROOTFS_HOME_DIR = "/root"

        /** 由宿主机透传的内核伪文件系统, 只能通过 shell 访问 */
        val KERNEL_FS_MOUNTS = listOf("/dev", "/proc", "/sys")

        private val ROOT_NAME_REGEX = Regex("[A-Za-z0-9._-]+")

        /** Rootfs 是否可用, 以 /bin/sh 存在为准 */
        fun isUsableRootfs(linuxDir: File): Boolean =
            linuxDir.isDirectory && linuxDir.hasRootfsEntry("bin/sh")

        /** Rootfs 内使用的 shell: 优先 bash, 没有时 (如 Alpine minirootfs) 回退到 /bin/sh */
        fun rootfsShell(linuxDir: File): String =
            if (linuxDir.hasRootfsEntry("bin/bash")) "/bin/bash" else "/bin/sh"

        // Alpine 等发行版的 /bin/sh 是指向 /bin/busybox 的绝对路径软链, 在宿主机上解析不到目标,
        // 只有 proot 内才能正确解析, 所以软链本身存在即视为存在
        private fun File.hasRootfsEntry(path: String): Boolean {
            val entry = File(this, path)
            return entry.isFile || Files.isSymbolicLink(entry.toPath())
        }
    }
}

/** 工作区挂载的源目录不存在或无权访问; 消息是英文, 会原样交给 AI, 界面按 [targets] 自行本地化 */
class WorkspaceMountUnavailableException(
    val targets: List<String>,
) : IllegalArgumentException(
    "Mounted directories are unavailable (missing, or storage permission not granted): " +
        targets.joinToString() + ". Fix or remove them in the workspace settings."
)

/** 新建的目标已存在; 消息是英文, 界面自行本地化 */
class WorkspacePathExistsException(path: String) : IllegalArgumentException("Path already exists: $path")

/** Rootfs 内绝对路径在宿主机上的落点 */
data class RootfsLocation(
    val rootDir: File,
    val relativePath: String,
)
