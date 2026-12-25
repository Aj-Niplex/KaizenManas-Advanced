package me.rerere.rikkahub.service

import android.content.Context
import android.os.SystemClock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import me.rerere.rikkahub.AppScope
import me.rerere.rikkahub.data.repository.WorkspaceRepository
import me.rerere.rikkahub.ui.pages.extensions.workspace.WorkspaceTerminalSessionManager
import me.rerere.workspace.RootfsInstallProgress
import me.rerere.workspace.RootfsInstallStage

/**
 * App-scoped manager for downloading and extracting the shared Linux rootfs in the background.
 * Survives leaving WorkspaceDetailPage or minimizing the app.
 */
class RootfsDownloadManager(
    context: Context,
    private val appScope: AppScope,
    private val workspaceRepository: WorkspaceRepository,
    private val terminalSessionManager: WorkspaceTerminalSessionManager,
    private val backgroundShellManager: BackgroundShellManager,
) {
    private val appContext = context.applicationContext

    private val _progress = MutableStateFlow<RootfsInstallProgress?>(null)
    val progress: StateFlow<RootfsInstallProgress?> = _progress.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private var activeJob: Job? = null
    private var lastNotificationMs: Long = 0L

    fun startInstall(
        workspaceId: String,
        url: String,
        onCompleted: (() -> Unit)? = null,
    ) {
        if (activeJob?.isActive == true) return
        _error.value = null
        _progress.value = RootfsInstallProgress(stage = RootfsInstallStage.DOWNLOADING)
        lastNotificationMs = 0L

        RootfsDownloadForegroundService.update(
            context = appContext,
            title = "KaizenManas Linux Rootfs",
            text = "Starting download in background...",
            indeterminate = true,
        )

        activeJob = appScope.launch {
            try {
                terminalSessionManager.closeAllWorkspaces()
                backgroundShellManager.killAllWorkspaces()
                workspaceRepository.installRootfs(workspaceId, url) { p ->
                    _progress.value = p
                    maybeUpdateNotification(p)
                }
                onCompleted?.invoke()
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                _error.value = t.message.orEmpty().ifBlank { "Rootfs installation failed" }
            } finally {
                _progress.value = null
                RootfsDownloadForegroundService.stop(appContext)
            }
        }
    }

    fun cancel() {
        activeJob?.cancel()
        activeJob = null
        _progress.value = null
        RootfsDownloadForegroundService.stop(appContext)
    }

    fun dismissError() {
        _error.value = null
    }

    private fun maybeUpdateNotification(p: RootfsInstallProgress) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastNotificationMs < 500L && p.stage != RootfsInstallStage.INSTALLED) return
        lastNotificationMs = now

        when (p.stage) {
            RootfsInstallStage.DOWNLOADING -> {
                val total = p.totalBytes
                if (total != null && total > 0L) {
                    val pct = ((p.bytesRead * 100L) / total).toInt().coerceIn(0, 100)
                    val mbRead = p.bytesRead / (1024f * 1024f)
                    val mbTotal = total / (1024f * 1024f)
                    RootfsDownloadForegroundService.update(
                        context = appContext,
                        title = "Downloading Linux Rootfs ($pct%)",
                        text = "%.1f / %.1f MB · Shared across all workspaces".format(mbRead, mbTotal),
                        progressPercent = pct,
                        indeterminate = false,
                    )
                } else {
                    val mbRead = p.bytesRead / (1024f * 1024f)
                    RootfsDownloadForegroundService.update(
                        context = appContext,
                        title = "Downloading Linux Rootfs",
                        text = "%.1f MB downloaded...".format(mbRead),
                        indeterminate = true,
                    )
                }
            }

            RootfsInstallStage.EXTRACTING -> {
                RootfsDownloadForegroundService.update(
                    context = appContext,
                    title = "Extracting Linux Rootfs",
                    text = "${p.entriesExtracted} files extracted...",
                    indeterminate = true,
                )
            }

            RootfsInstallStage.INSTALLED -> {
                RootfsDownloadForegroundService.stop(appContext)
            }
        }
    }
}
