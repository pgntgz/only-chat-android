package dev.onlychat.app

import android.app.Application
import dev.onlychat.app.api.LlmStreamingClient
import ru.noties.jlatexmath.JLatexMathAndroid
import dev.onlychat.app.data.db.DatabaseMaintenanceCoordinator
import dev.onlychat.app.data.db.OnlyChatDatabase
import dev.onlychat.app.data.model.ThinkingCapabilityRegistry
import dev.onlychat.app.data.model.ThinkingCacheStore
import dev.onlychat.app.data.prefs.UiPrefs
import dev.onlychat.app.data.repository.ChatRepository
import dev.onlychat.app.data.search.SearchIndexManager
import dev.onlychat.app.data.sync.SyncKeyManager
import dev.onlychat.app.service.TransferCoordinator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File

class OnlyChatApplication : Application() {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val uiPrefs: UiPrefs by lazy { UiPrefs(this) }
    val database: OnlyChatDatabase by lazy { OnlyChatDatabase.getInstance(this) }
    val maintenanceCoordinator: DatabaseMaintenanceCoordinator by lazy {
        DatabaseMaintenanceCoordinator(this, database, uiPrefs)
    }
    val searchIndexManager: SearchIndexManager by lazy { SearchIndexManager(database, uiPrefs) }
    val repository: ChatRepository by lazy { ChatRepository(database, searchIndexManager) }
    val llmClient: LlmStreamingClient by lazy { LlmStreamingClient() }
    val transferCoordinator: TransferCoordinator by lazy { TransferCoordinator(this, appScope) }
    val syncKeyManager: SyncKeyManager by lazy { SyncKeyManager(this) }

    override fun onCreate() {
        super.onCreate()
        runCatching { JLatexMathAndroid.init(this) }
        ThinkingCapabilityRegistry.attachStore(
            object : ThinkingCacheStore {
                override fun load(): String = uiPrefs.getLearnedThinkingCacheJson()
                override fun save(json: String) = uiPrefs.setLearnedThinkingCacheJson(json)
            }
        )
        // Never run VACUUM in Application.onCreate(); MainActivity triggers maintenanceCoordinator off main thread after first frame.
        appScope.launch {
            cleanupOrphanStagingFiles()
            repository.seedDefaultsIfNeeded()
            repository.recoverStaleStreamingVariants()
            searchIndexManager.ensureIndexUpToDate()
        }
    }

    private fun cleanupOrphanStagingFiles() {
        runCatching {
            val stagingRoot = File(cacheDir, "ocb_staging")
            if (stagingRoot.exists()) {
                stagingRoot.deleteRecursively()
            }
            val attachDir = File(filesDir, "attachments")
            if (attachDir.isDirectory) {
                attachDir.listFiles { f -> f.name.startsWith(".tmp_") }?.forEach { it.delete() }
            }
            val avatarDir = File(filesDir, "avatars")
            if (avatarDir.isDirectory) {
                avatarDir.listFiles { f -> f.name.startsWith(".tmp_") }?.forEach { it.delete() }
            }
        }
    }
}
