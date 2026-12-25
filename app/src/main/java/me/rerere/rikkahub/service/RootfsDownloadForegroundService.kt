package me.rerere.rikkahub.service

import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import me.rerere.rikkahub.CHAT_LIVE_UPDATE_NOTIFICATION_CHANNEL_ID
import me.rerere.rikkahub.R

private const val TAG = "RootfsDownloadFgs"

/**
 * Foreground service keeping the process alive with a live progress notification while
 * downloading and extracting the shared Linux rootfs in the background.
 */
class RootfsDownloadForegroundService : Service() {
    companion object {
        private const val ACTION_UPDATE = "me.rerere.rikkahub.action.ROOTFS_DOWNLOAD_UPDATE"
        private const val ACTION_STOP = "me.rerere.rikkahub.action.ROOTFS_DOWNLOAD_STOP"
        private const val EXTRA_TITLE = "title"
        private const val EXTRA_TEXT = "text"
        private const val EXTRA_PROGRESS = "progress"
        private const val EXTRA_INDETERMINATE = "indeterminate"

        const val NOTIFICATION_ID = 2006

        fun update(
            context: Context,
            title: String,
            text: String,
            progressPercent: Int = -1,
            indeterminate: Boolean = true,
        ) {
            val intent = Intent(context, RootfsDownloadForegroundService::class.java).apply {
                action = ACTION_UPDATE
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_TEXT, text)
                putExtra(EXTRA_PROGRESS, progressPercent)
                putExtra(EXTRA_INDETERMINATE, indeterminate)
            }
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }.onFailure {
                Log.e(TAG, "Unable to start/update rootfs download foreground service", it)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, RootfsDownloadForegroundService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching {
                context.startService(intent)
            }.onFailure {
                Log.e(TAG, "Unable to stop rootfs download foreground service", it)
            }
        }
    }

    private var isForeground = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_UPDATE -> {
                val title = intent.getStringExtra(EXTRA_TITLE) ?: "Downloading Linux Rootfs"
                val text = intent.getStringExtra(EXTRA_TEXT) ?: "Running in background..."
                val progress = intent.getIntExtra(EXTRA_PROGRESS, -1)
                val indeterminate = intent.getBooleanExtra(EXTRA_INDETERMINATE, true)
                showForegroundNotification(title, text, progress, indeterminate)
            }

            ACTION_STOP -> {
                stopForegroundAndSelf(startId)
            }

            else -> stopSelf(startId)
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        if (isForeground) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            isForeground = false
        }
        super.onDestroy()
    }

    private fun stopForegroundAndSelf(startId: Int) {
        if (isForeground) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            isForeground = false
        }
        stopSelf(startId)
    }

    private fun showForegroundNotification(
        title: String,
        text: String,
        progressPercent: Int,
        indeterminate: Boolean,
    ) {
        try {
            val launchIntent = (packageManager.getLaunchIntentForPackage(packageName) ?: Intent()).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pendingIntent = PendingIntent.getActivity(
                this,
                NOTIFICATION_ID,
                launchIntent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val builder = NotificationCompat.Builder(this, CHAT_LIVE_UPDATE_NOTIFICATION_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_rikkahub)
                .setContentTitle(title)
                .setContentText(text)
                .setContentIntent(pendingIntent)
                .setCategory(NotificationCompat.CATEGORY_PROGRESS)
                .setOngoing(true)
                .setOnlyAlertOnce(true)

            if (indeterminate || progressPercent < 0) {
                builder.setProgress(0, 0, true)
            } else {
                builder.setProgress(100, progressPercent.coerceIn(0, 100), false)
            }

            val notification = builder.build()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceCompat.startForeground(
                    this,
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            isForeground = true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to post rootfs download notification", e)
            stopSelf()
        }
    }
}
