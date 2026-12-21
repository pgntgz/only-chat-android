package dev.onlychat.app.service

import android.app.ForegroundServiceStartNotAllowedException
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
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import dev.onlychat.app.MainActivity
import dev.onlychat.app.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class TransferProgressUpdate(
    val message: String,
    val current: Int = 0,
    val total: Int = 0
)

sealed interface TransferTaskState {
    data object Idle : TransferTaskState
    data class Running(
        val taskId: String,
        val title: String,
        val message: String,
        val current: Int = 0,
        val total: Int = 0
    ) : TransferTaskState
    data class Completed(
        val taskId: String,
        val title: String,
        val summary: String
    ) : TransferTaskState
    data class Failed(
        val taskId: String,
        val title: String,
        val error: String
    ) : TransferTaskState
    data class Cancelled(
        val taskId: String,
        val title: String
    ) : TransferTaskState
}

/**
 * Application-scoped coordinator for user-initiated foreground data transfers
 * (OCB v2 backup export, restore, and manual remote sync).
 *
 * Strictly NEVER invoked from background auto-sync workers.
 */
class TransferCoordinator(
    private val context: Context,
    private val scope: CoroutineScope
) {
    private val _state = MutableStateFlow<TransferTaskState>(TransferTaskState.Idle)
    val state: StateFlow<TransferTaskState> = _state.asStateFlow()

    @Volatile
    private var activeJob: Job? = null

    fun isRunning(): Boolean = activeJob?.isActive == true

    fun startForegroundTask(
        taskId: String,
        title: String,
        initialMessage: String = "准备中…",
        block: suspend (onProgress: (TransferProgressUpdate) -> Unit) -> String
    ): Boolean {
        if (isRunning()) return false

        _state.value = TransferTaskState.Running(
            taskId = taskId,
            title = title,
            message = initialMessage
        )
        DataTransferService.bindCoordinator(this)
        DataTransferService.start(context, title, initialMessage)

        activeJob = scope.launch(Dispatchers.IO) {
            try {
                val summary = block { upd ->
                    val current = _state.value
                    if (current is TransferTaskState.Running && current.taskId == taskId) {
                        _state.value = current.copy(
                            message = upd.message,
                            current = upd.current,
                            total = upd.total
                        )
                        DataTransferService.updateNotification(
                            context = context,
                            title = title,
                            message = upd.message,
                            current = upd.current,
                            total = upd.total
                        )
                    }
                }
                _state.value = TransferTaskState.Completed(taskId, title, summary)
            } catch (_: CancellationException) {
                _state.value = TransferTaskState.Cancelled(taskId, title)
            } catch (e: Throwable) {
                _state.value = TransferTaskState.Failed(
                    taskId = taskId,
                    title = title,
                    error = e.message ?: e.javaClass.simpleName
                )
            } finally {
                activeJob = null
                DataTransferService.stop(context)
            }
        }
        return true
    }

    fun cancelActiveTask() {
        activeJob?.cancel()
    }

    fun clearFinishedState() {
        if (_state.value !is TransferTaskState.Running) {
            _state.value = TransferTaskState.Idle
        }
    }
}

/**
 * Foreground service (`foregroundServiceType="dataSync"`) keeping user-initiated
 * export, restore, and manual sync jobs alive when switching apps or locking the screen.
 */
class DataTransferService : Service() {

    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_CANCEL -> {
                coordinator?.cancelActiveTask()
                releaseWakeLock()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_STOP -> {
                releaseWakeLock()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            else -> {
                val title = intent?.getStringExtra(EXTRA_TITLE).orEmpty().ifBlank { "OnlyChat 数据传输" }
                val message = intent?.getStringExtra(EXTRA_MESSAGE).orEmpty().ifBlank { "正在处理…" }
                val notification = buildNotification(this, title, message, 0, 0)
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        startForeground(
                            NOTIFICATION_ID,
                            notification,
                            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                        )
                    } else {
                        startForeground(NOTIFICATION_ID, notification)
                    }
                    acquireWakeLock()
                } catch (_: ForegroundServiceStartNotAllowedException) {
                    // Android 12+ background FGS restriction: keep job running in-process without crashing
                    stopSelf()
                } catch (_: Throwable) {
                    stopSelf()
                }
                return START_NOT_STICKY
            }
        }
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        // Android 15 dataSync quota timeout: cancel cleanly and release FGS immediately
        coordinator?.cancelActiveTask()
        releaseWakeLock()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        releaseWakeLock()
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        runCatching {
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
            wakeLock = pm.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "OnlyChat:DataTransferWakeLock"
            ).apply {
                setReferenceCounted(false)
                acquire(MAX_WAKE_LOCK_MS)
            }
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            wakeLock?.let { if (it.isHeld) it.release() }
        }
        wakeLock = null
    }

    companion object {
        private const val CHANNEL_ID = "onlychat_data_transfer"
        private const val NOTIFICATION_ID = 4102
        private const val MAX_WAKE_LOCK_MS = 30L * 60L * 1000L // 30 minutes
        private const val ACTION_START = "dev.onlychat.app.action.TRANSFER_START"
        private const val ACTION_CANCEL = "dev.onlychat.app.action.TRANSFER_CANCEL"
        private const val ACTION_STOP = "dev.onlychat.app.action.TRANSFER_STOP"
        private const val EXTRA_TITLE = "extra_title"
        private const val EXTRA_MESSAGE = "extra_message"

        @Volatile
        private var coordinator: TransferCoordinator? = null

        @Volatile
        private var lastNotifyMs: Long = 0L

        fun bindCoordinator(c: TransferCoordinator) {
            coordinator = c
        }

        private fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
                if (nm.getNotificationChannel(CHANNEL_ID) != null) return
                val ch = NotificationChannel(
                    CHANNEL_ID,
                    "备份导出与同步传输",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "在进行备份导出、恢复或手动同步时保持任务不被系统中断"
                    setShowBadge(false)
                }
                nm.createNotificationChannel(ch)
            }
        }

        private fun buildNotification(
            context: Context,
            title: String,
            message: String,
            current: Int,
            total: Int
        ): Notification {
            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val openPending = PendingIntent.getActivity(
                context,
                10,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val cancelIntent = Intent(context, DataTransferService::class.java).apply {
                action = ACTION_CANCEL
            }
            val cancelPending = PendingIntent.getService(
                context,
                11,
                cancelIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val builder = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_app_glyph)
                .setContentTitle(title)
                .setContentText(message)
                .setOngoing(true)
                .setSilent(true)
                .setOnlyAlertOnce(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setCategory(NotificationCompat.CATEGORY_PROGRESS)
                .setContentIntent(openPending)
                .addAction(0, "取消", cancelPending)

            if (total > 0) {
                builder.setProgress(total, current.coerceIn(0, total), false)
            } else {
                builder.setProgress(0, 0, true)
            }
            return builder.build()
        }

        fun start(context: Context, title: String, message: String) {
            ensureChannel(context)
            lastNotifyMs = System.currentTimeMillis()
            val intent = Intent(context, DataTransferService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_MESSAGE, message)
            }
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (_: Throwable) {
                // Gracefully degrade to in-process coroutine when FGS start is disallowed
            }
        }

        fun updateNotification(
            context: Context,
            title: String,
            message: String,
            current: Int,
            total: Int
        ) {
            val now = System.currentTimeMillis()
            if (now - lastNotifyMs < 300L && current < total) return
            lastNotifyMs = now
            runCatching {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
                nm.notify(NOTIFICATION_ID, buildNotification(context, title, message, current, total))
            }
        }

        fun stop(context: Context) {
            runCatching {
                val intent = Intent(context, DataTransferService::class.java)
                context.stopService(intent)
            }
        }
    }
}
