package id.my.mediaro.data.download.scheduler

import android.annotation.SuppressLint
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.annotation.RequiresApi
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import id.my.mediaro.MediaRoApplication
import id.my.mediaro.MainActivity
import id.my.mediaro.R
import id.my.mediaro.data.download.notification.DownloadNotificationManager
import id.my.mediaro.ui.navigation.MediaRoDestination
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class DownloadForegroundService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<String, Job>()
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        val taskId = intent?.getStringExtra(EXTRA_TASK_ID)
            ?.takeIf { it.isNotBlank() }
        if (action == ACTION_STOP_TASK && taskId != null) {
            activeJobs.remove(taskId)?.cancel()
            if (activeJobs.isEmpty()) {
                stopForegroundCompat()
                releaseWakeLock()
                stopSelf()
            }
            return START_NOT_STICKY
        }
        if (action != ACTION_RUN_TASK || taskId == null) {
            stopSelf()
            return START_NOT_STICKY
        }

        if (!runCatching { startForegroundCompat(placeholderNotification()) }.isSuccess) {
            stopSelf()
            return START_NOT_STICKY
        }
        acquireWakeLock()
        val application = application as? MediaRoApplication ?: run {
            stopForegroundCompat()
            stopSelf()
            return START_NOT_STICKY
        }
        val coordinator = application.container.downloadCoordinator
        val notificationManager = application.container.downloadNotificationManager

        val job = coordinator.startJob(taskId, serviceScope)
        activeJobs[taskId] = job
        serviceScope.launch {
            try {
                runCatching {
                    application.container.downloadTaskRepository.getById(taskId)?.let {
                        notificationManager.notifyProgress(it)
                    }
                }
                job.join()
            } finally {
                activeJobs.remove(taskId, job)
                if (activeJobs.isEmpty()) {
                    stopForegroundCompat()
                    releaseWakeLock()
                    stopSelf()
                }
            }
        }
        return START_NOT_STICKY
    }

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    override fun onTimeout(startId: Int, fgsType: Int) {
        val coordinator = (application as? MediaRoApplication)?.container?.downloadCoordinator
        val activeTaskIds = activeJobs.keys.toList()
        activeJobs.values.forEach { it.cancel() }
        activeJobs.clear()
        if (coordinator != null) {
            serviceScope.launch(NonCancellable) {
                activeTaskIds.forEach { taskId ->
                    coordinator.requeue(taskId, reason = "onTimeout")
                }
            }
        }
        stopForegroundCompat()
        releaseWakeLock()
        stopSelf()
    }

    override fun onDestroy() {
        serviceScope.cancel()
        releaseWakeLock()
        super.onDestroy()
    }

    @SuppressLint("WakelockTimeout")
    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val powerManager = getSystemService(POWER_SERVICE) as? PowerManager ?: return
        wakeLock = powerManager.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "MediaRo:downloads",
        ).apply {
            setReferenceCounted(false)
            runCatching { acquire() }
        }
    }

    private fun releaseWakeLock() {
        wakeLock?.let { lock ->
            if (lock.isHeld) runCatching { lock.release() }
        }
        wakeLock = null
    }

    private fun startForegroundCompat(notification: Notification) {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, type)
    }

    private fun stopForegroundCompat() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
    }

    private fun placeholderNotification(): Notification =
        NotificationCompat.Builder(this, DownloadNotificationManager.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_download)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(getString(R.string.download_status_running_unknown))
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(
                PendingIntent.getActivity(
                    this,
                    PLACEHOLDER_REQUEST_CODE,
                    Intent(this, MainActivity::class.java).apply {
                        putExtra(MainActivity.EXTRA_DESTINATION, MediaRoDestination.DOWNLOADS.name)
                        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                ),
            )
            .build()

    companion object {
        const val ACTION_RUN_TASK = "id.my.mediaro.download.RUN_TASK"
        const val ACTION_STOP_TASK = "id.my.mediaro.download.STOP_TASK"
        const val EXTRA_TASK_ID = "mediaro.extra.download_task_id"
        private const val NOTIFICATION_ID = 1_073_741_824
        private const val PLACEHOLDER_REQUEST_CODE = 1_073_741_825

        fun stopTask(context: Context, taskId: String) {
            runCatching {
                context.startService(
                    Intent(context, DownloadForegroundService::class.java).apply {
                        action = ACTION_STOP_TASK
                        putExtra(EXTRA_TASK_ID, taskId)
                    },
                )
            }
        }
    }
}
