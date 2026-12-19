package dev.onlychat.app

import android.app.Application
import dev.onlychat.app.api.LlmStreamingClient
import dev.onlychat.app.data.db.OnlyChatDatabase
import dev.onlychat.app.data.prefs.UiPrefs
import dev.onlychat.app.data.repository.ChatRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class OnlyChatApplication : Application() {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val database: OnlyChatDatabase by lazy { OnlyChatDatabase.getInstance(this) }
    val repository: ChatRepository by lazy { ChatRepository(database) }
    val llmClient: LlmStreamingClient by lazy { LlmStreamingClient() }
    val uiPrefs: UiPrefs by lazy { UiPrefs(this) }

    override fun onCreate() {
        super.onCreate()
        appScope.launch {
            repository.seedDefaultsIfNeeded()
            repository.recoverStaleStreamingVariants()
        }
    }
}
