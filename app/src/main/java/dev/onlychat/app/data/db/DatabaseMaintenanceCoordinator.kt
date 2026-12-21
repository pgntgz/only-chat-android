package dev.onlychat.app.data.db

import android.content.Context
import android.os.StatFs
import androidx.room.execSQL
import androidx.room.useWriterConnection
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL as sqliteExecSQL
import dev.onlychat.app.data.prefs.UiPrefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

sealed interface MaintenanceState {
    data object Idle : MaintenanceState
    data class Running(val message: String) : MaintenanceState
    data class NeedsFreeSpace(val requiredBytes: Long, val availableBytes: Long) : MaintenanceState
    data class Failed(val message: String) : MaintenanceState
}

/**
 * Coordinates heavy database maintenance tasks (such as one-time post-migration VACUUM)
 * off the main thread under a shared [maintenanceMutex] so cold start never ANRs and
 * backup/sync writers never race with maintenance.
 */
class DatabaseMaintenanceCoordinator(
    private val context: Context,
    private val database: OnlyChatDatabase,
    private val uiPrefs: UiPrefs,
    private val dbName: String = "onlychat.db"
) {
    private val _state = MutableStateFlow<MaintenanceState>(MaintenanceState.Idle)
    val state: StateFlow<MaintenanceState> = _state.asStateFlow()

    suspend fun runPendingMaintenanceIfNeeded(force: Boolean = false): Result<Boolean> =
        withContext(Dispatchers.IO) {
            if (!force && uiPrefs.wireTraceVacuumVersion.value >= TARGET_VACUUM_VERSION) {
                return@withContext Result.success(false)
            }

            val dbFile = context.getDatabasePath(dbName)
            val dbDir = dbFile.parentFile
            if (dbFile.exists() && dbDir != null && dbDir.exists()) {
                val statFs = runCatching { StatFs(dbDir.absolutePath) }.getOrNull()
                if (statFs != null) {
                    val required = requiredFreeBytesForVacuum(dbFile.length())
                    val available = statFs.availableBytes
                    if (available < required) {
                        _state.value = MaintenanceState.NeedsFreeSpace(
                            requiredBytes = required,
                            availableBytes = available
                        )
                        return@withContext Result.failure(
                            IllegalStateException("可用磁盘空间不足以安全执行数据库清理")
                        )
                    }
                }
            }

            if (!maintenanceMutex.tryLock()) {
                return@withContext Result.success(false)
            }
            try {
                _state.value = MaintenanceState.Running("正在安全擦除旧版请求日志残留并整理数据库…")
                database.useWriterConnection { transactor ->
                    transactor.execSQL("PRAGMA wal_checkpoint(TRUNCATE)")
                    transactor.execSQL("VACUUM")
                }
                uiPrefs.setWireTraceVacuumVersion(TARGET_VACUUM_VERSION)
                _state.value = MaintenanceState.Idle
                Result.success(true)
            } catch (e: Exception) {
                _state.value = MaintenanceState.Failed(e.message ?: "数据库整理失败")
                Result.failure(e)
            } finally {
                maintenanceMutex.unlock()
            }
        }

    fun clearTransientState() {
        if (_state.value !is MaintenanceState.Running) {
            _state.value = MaintenanceState.Idle
        }
    }

    companion object {
        const val TARGET_VACUUM_VERSION = 1
        private const val EXTRA_HEADROOM_BYTES = 32L * 1024L * 1024L

        /** Shared mutex for VACUUM, backup restore, and remote sync database writes. */
        val maintenanceMutex: Mutex = Mutex()

        fun requiredFreeBytesForVacuum(dbSizeBytes: Long): Long {
            return (dbSizeBytes * 2.5).toLong() + EXTRA_HEADROOM_BYTES
        }

        /** Pure helper for JVM/integration verification of physical free-page erasure. */
        fun runVacuumAndCheckpoint(connection: SQLiteConnection) {
            connection.sqliteExecSQL("PRAGMA wal_checkpoint(TRUNCATE)")
            connection.sqliteExecSQL("VACUUM")
        }
    }
}
