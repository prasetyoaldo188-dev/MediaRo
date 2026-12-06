package id.my.mediaro.data.download.notification

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import id.my.mediaro.MainActivity
import id.my.mediaro.R
import id.my.mediaro.domain.model.DownloadStatus
import id.my.mediaro.domain.model.DownloadTask
import id.my.mediaro.ui.navigation.MediaRoDestination
import id.my.mediaro.util.ByteSizeFormatter

class DownloadNotificationManager(
    private val context: Context,
) : DownloadNotifier {
    private val manager = NotificationManagerCompat.from(context)

    init {
        createChannel()
    }

    override fun notifyProgress(task: DownloadTask) {
        post(task, buildProgressNotification(task))
    }

    override fun notifyCompleted(task: DownloadTask) {
        post(task, buildProgressNotification(task))
    }

    override fun notifyFailed(task: DownloadTask) {
        post(task, buildProgressNotification(task))
    }

    override fun cancel(taskId: String) {
        runCatching { manager.cancel(notificationId(taskId)) }
    }

    fun foregroundNotification(task: DownloadTask): Notification =
        buildProgressNotification(task)

    fun channelId(): String = CHANNEL_ID

    fun notificationId(taskId: String): Int =
        (taskId.hashCode() and 0x0FFFFFFF) + NOTIFICATION_ID_BASE

    @SuppressLint("MissingPermission")
    private fun post(task: DownloadTask, notification: Notification) {
        if (!canPostNotifications()) return
        runCatching {
            manager.notify(notificationId(task.id), notification)
        }
    }

    private fun canPostNotifications(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED

    private fun buildProgressNotification(task: DownloadTask): Notification {
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_download)
            .setContentTitle(task.displayName)
            .setContentText(statusText(task))
            .setStyle(NotificationCompat.BigTextStyle().bigText(statusText(task)))
            .setOnlyAlertOnce(true)
            .setOngoing(task.status.isActive || task.status == DownloadStatus.PAUSED)
            .setAutoCancel(task.status.isTerminal)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setContentIntent(openDownloadsIntent(task.id))
            .setGroup(GROUP_KEY)

        when {
            task.status == DownloadStatus.DOWNLOADING && task.totalBytes != null -> {
                val max = 100
                val progress = ((task.progressFraction ?: 0f) * max).toInt()
                builder.setProgress(max, progress, false)
            }

            task.status == DownloadStatus.DOWNLOADING -> builder.setProgress(0, 0, true)
            else -> builder.setProgress(0, 0, false)
        }

        if (task.status.canPause) {
            builder.addAction(
                R.drawable.ic_download,
                context.getString(R.string.download_action_pause),
                actionIntent(task.id, ACTION_PAUSE, 1),
            )
        }
        if (task.status.canResume && task.isSourceUrlAvailable) {
            builder.addAction(
                R.drawable.ic_download,
                context.getString(R.string.download_action_resume),
                actionIntent(task.id, ACTION_RESUME, 2),
            )
        }
        if (task.status.canRetry && task.isSourceUrlAvailable) {
            builder.addAction(
                R.drawable.ic_download,
                context.getString(R.string.download_action_retry),
                actionIntent(task.id, ACTION_RETRY, 3),
            )
        }
        if (task.status.canCancel) {
            builder.addAction(
                R.drawable.ic_download,
                context.getString(R.string.download_action_cancel),
                actionIntent(task.id, ACTION_CANCEL, 4),
            )
        }
        return builder.build()
    }

    private fun statusText(task: DownloadTask): String = when (task.status) {
        DownloadStatus.QUEUED -> context.getString(R.string.download_status_queued)
        DownloadStatus.VALIDATING -> context.getString(R.string.download_status_validating)
        DownloadStatus.WAITING_FOR_NETWORK -> context.getString(R.string.download_status_waiting_network)
        DownloadStatus.RETRY_WAIT -> context.getString(R.string.download_status_retry_wait)
        DownloadStatus.DOWNLOADING -> {
            val totalBytes = task.totalBytes
            if (totalBytes != null) {
                context.getString(
                    R.string.download_notification_progress,
                    ByteSizeFormatter.format(task.downloadedBytes),
                    ByteSizeFormatter.format(totalBytes),
                )
            } else {
                context.getString(R.string.download_status_running_unknown)
            }
        }

        DownloadStatus.PAUSED -> context.getString(R.string.download_status_paused)
        DownloadStatus.COMPLETED -> context.getString(R.string.download_status_completed)
        DownloadStatus.FAILED -> context.getString(R.string.download_status_failed)
        DownloadStatus.CANCELLED -> context.getString(R.string.download_status_cancelled)
        DownloadStatus.NEEDS_USER_ACTION -> context.getString(
            R.string.download_status_needs_user_action,
        )

        DownloadStatus.INSUFFICIENT_STORAGE -> context.getString(
            R.string.download_status_insufficient_storage,
        )
    }

    private fun openDownloadsIntent(taskId: String): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            putExtra(MainActivity.EXTRA_DESTINATION, MediaRoDestination.DOWNLOADS.name)
            putExtra(MainActivity.EXTRA_DOWNLOAD_TASK_ID, taskId)
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            notificationId(taskId),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun actionIntent(taskId: String, action: String, actionId: Int): PendingIntent {
        val intent = Intent(context, DownloadActionReceiver::class.java).apply {
            this.action = action
            putExtra(EXTRA_TASK_ID, taskId)
        }
        return PendingIntent.getBroadcast(
            context,
            notificationId(taskId) * 4 + actionId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun createChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.download_channel_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = context.getString(R.string.download_channel_description)
            setShowBadge(false)
        }
        val systemManager = context.getSystemService(NotificationManager::class.java)
        systemManager?.createNotificationChannel(channel)
    }

    companion object {
        const val CHANNEL_ID = "mediaro_downloads"
        const val GROUP_KEY = "mediaro_downloads_group"
        const val EXTRA_TASK_ID = "mediaro.extra.download_task_id"
        const val ACTION_PAUSE = "id.my.mediaro.download.PAUSE"
        const val ACTION_RESUME = "id.my.mediaro.download.RESUME"
        const val ACTION_RETRY = "id.my.mediaro.download.RETRY"
        const val ACTION_CANCEL = "id.my.mediaro.download.CANCEL"
        private const val NOTIFICATION_ID_BASE = 2_000
    }
}
