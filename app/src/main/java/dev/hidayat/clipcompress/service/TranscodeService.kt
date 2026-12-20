package dev.hidayat.clipcompress.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import dev.hidayat.clipcompress.MainActivity
import dev.hidayat.clipcompress.R
import dev.hidayat.clipcompress.batch.BatchPlan
import dev.hidayat.clipcompress.batch.BatchRunner
import dev.hidayat.clipcompress.batch.BatchStateHolder
import dev.hidayat.clipcompress.batch.ItemStatus
import dev.hidayat.clipcompress.batch.RunPhase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

object BatchCoordinator {

    @Volatile
    private var pendingPlan: BatchPlan? = null

    fun start(context: Context, plan: BatchPlan) {
        pendingPlan = plan
        BatchStateHolder.prepare(plan)
        val intent = Intent(context, TranscodeService::class.java)
            .setAction(TranscodeService.ACTION_START)
        ContextCompat.startForegroundService(context, intent)
    }

    fun consumePlan(): BatchPlan? {
        val plan = pendingPlan
        pendingPlan = null
        return plan
    }

    fun cancel(context: Context) {
        try {
            val intent = Intent(context, TranscodeService::class.java)
                .setAction(TranscodeService.ACTION_CANCEL)
            context.startService(intent)
        } catch (_: Throwable) {
            // The service is not running.
        }
    }
}

class TranscodeService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val notificationManager by lazy { NotificationManagerCompat.from(this) }
    private var runnerJob: Job? = null
    private var stateJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> handleStart()
            ACTION_CANCEL -> handleCancel()
        }
        return START_NOT_STICKY
    }

    private fun handleStart() {
        if (runnerJob?.isActive == true) return
        val plan = BatchCoordinator.consumePlan()
        if (plan == null) {
            stopSelf()
            return
        }

        val initialState = BatchStateHolder.state.value
        promoteToForeground(buildProgressNotification(initialState))

        stateJob = scope.launch {
            BatchStateHolder.state.collect { state ->
                if (state.phase == RunPhase.RUNNING || state.phase == RunPhase.CANCELLING) {
                    postNotification(buildProgressNotification(state))
                }
            }
        }

        runnerJob = scope.launch {
            try {
                BatchRunner.run(this@TranscodeService, plan)
            } finally {
                withContext(NonCancellable) {
                    finishService()
                }
            }
        }
    }

    private fun handleCancel() {
        val job = runnerJob
        if (job != null && job.isActive) {
            BatchStateHolder.markCancelling()
            job.cancel()
        } else {
            stopSelf()
        }
    }

    private fun finishService() {
        stateJob?.cancel()
        val state = BatchStateHolder.state.value
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        if (state.phase == RunPhase.CANCELLED || state.phase == RunPhase.CANCELLING) {
            try {
                notificationManager.cancel(NOTIFICATION_ID)
            } catch (_: Throwable) {
                // Notification permission may not be granted.
            }
        } else {
            postNotification(buildFinalNotification(state))
        }
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        handleCancel()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun promoteToForeground(notification: Notification) {
        when {
            Build.VERSION.SDK_INT >= 35 -> {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING
                )
            }
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                )
            }
            else -> startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notification_channel_description)
                setShowBadge(false)
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }

    private fun buildProgressNotification(state: dev.hidayat.clipcompress.batch.BatchRunState): Notification {
        val total = state.items.size
        val completed = state.items.count { item ->
            item.status == ItemStatus.DONE ||
                item.status == ItemStatus.SKIPPED ||
                item.status == ItemStatus.FAILED ||
                item.status == ItemStatus.CANCELLED
        }
        val progressUnits = state.items.sumOf { item ->
            when (item.status) {
                ItemStatus.DONE, ItemStatus.SKIPPED -> 1.0
                ItemStatus.RUNNING -> (item.progress?.toDouble() ?: 0.0).coerceIn(0.0, 1.0)
                else -> 0.0
            }
        }
        val maxProgress = 1000
        val currentProgress = if (total == 0) {
            0
        } else {
            ((progressUnits / total) * maxProgress).toInt().coerceIn(0, maxProgress)
        }
        val running = state.items.firstOrNull { it.status == ItemStatus.RUNNING }
        val title = when (state.phase) {
            RunPhase.CANCELLING -> "Cancelling compression"
            else -> "Compressing media"
        }
        val text = when {
            running != null -> "$completed of $total done - ${running.input.displayName}"
            total > 0 -> "$completed of $total files done"
            else -> "Preparing batch"
        }

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(contentIntent())
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setProgress(maxProgress, currentProgress, total == 0)

        if (state.phase == RunPhase.RUNNING) {
            builder.addAction(R.drawable.ic_cancel, "Cancel", cancelIntent())
        }
        return builder.build()
    }

    private fun buildFinalNotification(state: dev.hidayat.clipcompress.batch.BatchRunState): Notification {
        val done = state.items.count { it.status == ItemStatus.DONE }
        val skipped = state.items.count { it.status == ItemStatus.SKIPPED }
        val failed = state.items.count { it.status == ItemStatus.FAILED }
        val cancelled = state.items.count { it.status == ItemStatus.CANCELLED }
        val title = if (failed > 0) "Compression finished with errors" else "Compression complete"
        val summary = buildString {
            append("$done done")
            if (skipped > 0) append(", $skipped skipped")
            if (failed > 0) append(", $failed failed")
            if (cancelled > 0) append(", $cancelled cancelled")
        }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(summary)
            .setStyle(NotificationCompat.BigTextStyle().bigText(summary))
            .setContentIntent(contentIntent())
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .build()
    }

    private fun postNotification(notification: Notification) {
        try {
            notificationManager.notify(NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // Notification permission is not granted. The foreground service still runs.
        } catch (_: Throwable) {
            // Ignore notification update errors.
        }
    }

    private fun contentIntent(): PendingIntent {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            this,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun cancelIntent(): PendingIntent {
        val intent = Intent(this, TranscodeService::class.java).setAction(ACTION_CANCEL)
        return PendingIntent.getService(
            this,
            1,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    companion object {
        const val ACTION_START = "dev.hidayat.clipcompress.action.START"
        const val ACTION_CANCEL = "dev.hidayat.clipcompress.action.CANCEL"
        private const val CHANNEL_ID = "compression_progress"
        private const val NOTIFICATION_ID = 1001
    }
}
