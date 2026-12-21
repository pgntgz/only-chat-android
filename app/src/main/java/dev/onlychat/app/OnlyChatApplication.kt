package dev.onlychat.app

import android.app.Application
import dev.onlychat.app.api.LlmStreamingClient
import dev.onlychat.app.data.db.OnlyChatDatabase
import dev.onlychat.app.data.prefs.UiPrefs
import dev.onlychat.app.data.repository.ChatRepository
import dev.onlychat.app.data.search.SearchIndexManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class OnlyChatApplication : Application() {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val uiPrefs: UiPrefs by lazy { UiPrefs(this) }
    val database: OnlyChatDatabase by lazy { OnlyChatDatabase.getInstance(this) }
    val searchIndexManager: SearchIndexManager by lazy { SearchIndexManager(database, uiPrefs) }
    val repository: ChatRepository by lazy { ChatRepository(database, searchIndexManager) }
    val llmClient: LlmStreamingClient by lazy { LlmStreamingClient() }

    override fun onCreate() {
        super.onCreate()
        appScope.launch {
            repository.seedDefaultsIfNeeded()
            repository.recoverStaleStreamingVariants()
            searchIndexManager.ensureIndexUpToDate()
        }
    }
}
