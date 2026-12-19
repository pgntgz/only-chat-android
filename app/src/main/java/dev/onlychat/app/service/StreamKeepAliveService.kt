package dev.onlychat.app.service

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
import androidx.core.content.ContextCompat
import dev.onlychat.app.MainActivity
import dev.onlychat.app.R

/**
 * Lightweight foreground service active only while an LLM stream is running.
 * Prevents Android's Cached Apps Freezer from stalling/killing OkHttp SSE sockets
 * when the user switches to another app during generation.
 */
class StreamKeepAliveService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP_STREAM -> {
                onStopRequested?.invoke()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_STOP_SERVICE -> {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            else -> {
                val modelLabel = intent?.getStringExtra(EXTRA_LABEL).orEmpty().ifBlank { "正在接收回复…" }
                val notification = buildNotification(modelLabel)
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
                } catch (_: Throwable) {
                    // Gracefully ignore FGS start restrictions on newer Android versions
                    stopSelf()
                }
                return START_NOT_STICKY
            }
        }
    }

    override fun onDestroy() {
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    private fun buildNotification(label: String): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, StreamKeepAliveService::class.java).apply {
            action = ACTION_STOP_STREAM
        }
        val stopPending = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_app_glyph)
            .setContentTitle("OnlyChat 正在生成")
            .setContentText(label)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setContentIntent(openPending)
            .addAction(0, "停止", stopPending)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "onlychat_stream_keepalive"
        private const val NOTIFICATION_ID = 4101
        private const val ACTION_START = "dev.onlychat.app.action.START_STREAM"
        private const val ACTION_STOP_SERVICE = "dev.onlychat.app.action.STOP_SERVICE"
        private const val ACTION_STOP_STREAM = "dev.onlychat.app.action.STOP_STREAM"
        private const val EXTRA_LABEL = "extra_label"

        @Volatile
        var onStopRequested: (() -> Unit)? = null

        private fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
                if (nm.getNotificationChannel(CHANNEL_ID) != null) return
                val ch = NotificationChannel(
                    CHANNEL_ID,
                    "后台流式生成保活",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "切换应用时保持正在进行的流式回复不被系统冻结"
                    setShowBadge(false)
                }
                nm.createNotificationChannel(ch)
            }
        }

        fun start(context: Context, label: String) {
            val intent = Intent(context, StreamKeepAliveService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_LABEL, label)
            }
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (_: Throwable) {
                // Ignore if OS blocks foreground service start
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, StreamKeepAliveService::class.java)
            try {
                context.stopService(intent)
            } catch (_: Throwable) {
                // Ignore
            }
        }
    }
}
