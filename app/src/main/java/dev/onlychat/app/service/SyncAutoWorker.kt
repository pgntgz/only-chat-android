package dev.onlychat.app.service

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.onlychat.app.OnlyChatApplication
import dev.onlychat.app.data.sync.SyncAdapterFactory
import dev.onlychat.app.data.sync.SyncAuthState
import dev.onlychat.app.data.sync.SyncBackendType
import dev.onlychat.app.data.sync.SyncEngine
import java.io.File
import java.util.Arrays
import java.util.concurrent.TimeUnit

/**
 * Background incremental auto-sync worker backed by AndroidX WorkManager.
 *
 * STRICT Android 15 FGS isolation: this worker is a plain [CoroutineWorker] and
 * NEVER calls `startForegroundService()` or `setForeground()`.
 */
class SyncAutoWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? OnlyChatApplication ?: return Result.success()
        val keyManager = app.syncKeyManager
        val config = keyManager.config.value

        if (!config.autoSyncEnabled || config.backendType == SyncBackendType.NONE) {
            return Result.success()
        }

        val now = System.currentTimeMillis()
        val cooldownMs = config.autoSyncCooldownMinutes.coerceIn(15, 120) * 60_000L
        if (now - keyManager.getLastAutoSyncAtMs() < cooldownMs) {
            return Result.success()
        }

        // Never spam notifications or crash if Keystore was wiped / locked after ROM flash
        val auth = keyManager.authState.value
        if (config.e2eeEnabled && auth != SyncAuthState.UNLOCKED) {
            return Result.success()
        }

        val secrets = keyManager.loadSecretsOrNull() ?: return Result.success()
        val dek = if (config.e2eeEnabled) {
            keyManager.readCachedDekOrDegrade() ?: return Result.success()
        } else null

        if (app.transferCoordinator.isRunning()) {
            return Result.retry()
        }

        return try {
            val adapter = SyncAdapterFactory.create(applicationContext, config, secrets)
            val stateFile = File(applicationContext.filesDir, "sync/local_sync_state.json")
            val report = SyncEngine.syncDatabase(
                adapter = adapter,
                database = app.database,
                filesDir = applicationContext.filesDir,
                config = config,
                dek = dek,
                localStateFile = stateFile
            )
            keyManager.setLastAutoSyncAtMs(System.currentTimeMillis())
            keyManager.recordLastSummary("自动同步：${report.summaryText()}")
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        } finally {
            dek?.let { Arrays.fill(it, 0.toByte()) }
        }
    }
}

object SyncAutoScheduler {
    private const val UNIQUE_WORK_NAME = "onlychat_auto_sync"

    fun scheduleDebouncedSync(context: Context) {
        val app = context.applicationContext as? OnlyChatApplication ?: return
        val cfg = app.syncKeyManager.config.value
        if (!cfg.autoSyncEnabled || cfg.backendType == SyncBackendType.NONE) return
        if (cfg.e2eeEnabled && app.syncKeyManager.authState.value != SyncAuthState.UNLOCKED) return

        val constraints = Constraints.Builder()
            .setRequiredNetworkType(
                if (cfg.autoSyncWifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED
            )
            .setRequiresBatteryNotLow(true)
            .build()

        val req = OneTimeWorkRequestBuilder<SyncAutoWorker>()
            .setInitialDelay(2, TimeUnit.MINUTES)
            .setConstraints(constraints)
            .build()

        WorkManager.getInstance(context.applicationContext)
            .enqueueUniqueWork(UNIQUE_WORK_NAME, ExistingWorkPolicy.REPLACE, req)
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context.applicationContext).cancelUniqueWork(UNIQUE_WORK_NAME)
    }
}
