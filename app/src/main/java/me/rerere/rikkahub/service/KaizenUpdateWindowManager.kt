package me.rerere.rikkahub.service

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import me.rerere.rikkahub.BuildConfig
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.time.ZoneId
import java.time.ZonedDateTime

private const val TAG = "KaizenUpdateWindow"
private const val RELEASES_LATEST_URL =
    "https://api.github.com/repos/Aj-Niplex/KaizenManas-Advanced/releases/latest"

data class KaizenUpdateStatus(
    val hasUpdate: Boolean = false,
    val latestVersion: String? = null,
    val apkDownloadUrl: String? = null,
    val releaseNotes: String? = null,
    val inMaintenanceWindow: Boolean = false,
    val resumeLabelIst: String = "12:05 PM IST",
    val isDownloading: Boolean = false,
    val downloadProgress: Int = 0,
    val lastCheckedMs: Long = 0L,
)

/**
 * Checks GitHub Releases for KaizenManas updates twice daily (12:00 PM IST & 12:00 AM IST).
 * - If no newer release exists, stays completely silent (nothing shown).
 * - If a newer release exists during 11:55 AM–12:05 PM IST or 11:55 PM–12:05 AM IST,
 *   signals the UI to show the maintenance popup and notifies AI agents to checkpoint & stop cleanly.
 */
object KaizenUpdateWindowManager {
    private val istZone = ZoneId.of("Asia/Kolkata")
    private val json = Json { ignoreUnknownKeys = true }

    private val _status = MutableStateFlow(KaizenUpdateStatus())
    val status: StateFlow<KaizenUpdateStatus> = _status.asStateFlow()

    /** Returns true during 11:55 AM–12:05 PM IST or 11:55 PM–12:05 AM IST. */
    fun isInMaintenanceWindow(now: ZonedDateTime = ZonedDateTime.now(istZone)): Boolean {
        val h = now.hour
        val m = now.minute
        val isNoonWindow = (h == 11 && m >= 55) || (h == 12 && m <= 5)
        val isMidnightWindow = (h == 23 && m >= 55) || (h == 0 && m <= 5)
        return isNoonWindow || isMidnightWindow
    }

    fun resumeLabel(now: ZonedDateTime = ZonedDateTime.now(istZone)): String {
        return if (now.hour in 6..17) "12:05 PM IST" else "12:05 AM IST"
    }

    /**
     * Returns a system notice for AI agents ONLY when an update is actually available
     * and we are inside the 11:55–12:05 AM/PM IST window.
     */
    fun aiCheckpointNotice(): String? {
        val s = _status.value
        if (!s.hasUpdate || !isInMaintenanceWindow()) return null
        val resumeAt = resumeLabel()
        return "[SYSTEM UPDATE NOTICE] KaizenManas ${s.latestVersion ?: "update"} is ready to install during the scheduled IST window (resume after $resumeAt). " +
            "Stop starting new long tasks right now. Everything is safely saved—write a concise checkpoint summary (e.g. in your Obsidian 'agent' vault or final message) so you can continue cleanly right after the update."
    }

    suspend fun checkForUpdate(okHttpClient: OkHttpClient): KaizenUpdateStatus = withContext(Dispatchers.IO) {
        val now = ZonedDateTime.now(istZone)
        val inWindow = isInMaintenanceWindow(now)
        val resumeAt = resumeLabel(now)
        try {
            val req = Request.Builder()
                .url(RELEASES_LATEST_URL)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "KaizenManas-Advanced/${BuildConfig.VERSION_NAME}")
                .build()
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    val unchanged = _status.value.copy(
                        inMaintenanceWindow = inWindow,
                        resumeLabelIst = resumeAt,
                        lastCheckedMs = System.currentTimeMillis(),
                    )
                    _status.value = unchanged
                    return@withContext unchanged
                }
                val body = resp.body.string()
                val obj = json.parseToJsonElement(body).jsonObject
                val tag = obj["tag_name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                val notes = obj["body"]?.jsonPrimitive?.contentOrNull?.trim()
                val assets = obj["assets"]?.jsonArray.orEmpty()
                val apkUrl = assets
                    .mapNotNull { it.jsonObject }
                    .firstOrNull {
                        it["name"]?.jsonPrimitive?.contentOrNull?.endsWith(".apk", ignoreCase = true) == true
                    }
                    ?.get("browser_download_url")?.jsonPrimitive?.contentOrNull

                val hasNewer = tag.isNotBlank() && isVersionNewer(tag, BuildConfig.VERSION_NAME)
                val updated = KaizenUpdateStatus(
                    hasUpdate = hasNewer,
                    latestVersion = tag.takeIf { it.isNotBlank() },
                    apkDownloadUrl = apkUrl,
                    releaseNotes = notes,
                    inMaintenanceWindow = inWindow && hasNewer,
                    resumeLabelIst = resumeAt,
                    lastCheckedMs = System.currentTimeMillis(),
                )
                _status.value = updated
                updated
            }
        } catch (e: Exception) {
            Log.w(TAG, "Update check skipped: ${e.message}")
            _status.value
        }
    }

    suspend fun downloadAndTriggerInstall(context: Context, okHttpClient: OkHttpClient): Boolean =
        withContext(Dispatchers.IO) {
            val url = _status.value.apkDownloadUrl ?: return@withContext false
            _status.value = _status.value.copy(isDownloading = true, downloadProgress = 0)
            try {
                val outDir = File(context.cacheDir, "updates").apply { mkdirs() }
                val apkFile = File(outDir, "kaizenmanas-update.apk")
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", "KaizenManas-Advanced/${BuildConfig.VERSION_NAME}")
                    .build()
                okHttpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@withContext false
                    val body = resp.body
                    val total = body.contentLength()
                    body.byteStream().use { input ->
                        apkFile.outputStream().use { output ->
                            val buf = ByteArray(32 * 1024)
                            var copied = 0L
                            while (true) {
                                val read = input.read(buf)
                                if (read < 0) break
                                output.write(buf, 0, read)
                                copied += read
                                if (total > 0L) {
                                    val pct = ((copied * 100L) / total).toInt().coerceIn(0, 100)
                                    _status.value = _status.value.copy(downloadProgress = pct)
                                }
                            }
                        }
                    }
                }
                val contentUri: Uri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    apkFile,
                )
                val installIntent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(contentUri, "application/vnd.android.package-archive")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(installIntent)
                true
            } catch (e: Exception) {
                Log.e(TAG, "Failed to download/install update", e)
                false
            } finally {
                _status.value = _status.value.copy(isDownloading = false)
            }
        }

    internal fun isVersionNewer(remoteTag: String, currentVersion: String): Boolean {
        val cleanRemote = remoteTag.removePrefix("v").trim()
        val cleanCurrent = currentVersion.removePrefix("v").trim()
        if (cleanRemote == cleanCurrent) return false
        val rNums = Regex("\\d+").findAll(cleanRemote).map { it.value.toIntOrNull() ?: 0 }.toList()
        val cNums = Regex("\\d+").findAll(cleanCurrent).map { it.value.toIntOrNull() ?: 0 }.toList()
        val maxLen = maxOf(rNums.size, cNums.size)
        for (i in 0 until maxLen) {
            val r = rNums.getOrElse(i) { 0 }
            val c = cNums.getOrElse(i) { 0 }
            if (r != c) return r > c
        }
        return false
    }
}
