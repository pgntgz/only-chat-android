package dev.onlychat.app.data.importer

import dev.onlychat.app.data.db.ModelPresetEntity
import dev.onlychat.app.data.db.OnlyChatDatabase
import dev.onlychat.app.data.db.ProviderEntity
import dev.onlychat.app.data.model.ModelIdGenerator
import dev.onlychat.app.data.model.ProviderType
import java.util.UUID

object ProviderRestoreHelper {
    fun inferProviderType(rawType: String?, baseUrl: String?): ProviderType {
        val t = rawType.orEmpty().lowercase()
        val u = baseUrl.orEmpty().lowercase()
        return when {
            u.contains("openrouter.ai") -> ProviderType.OPENROUTER
            u.contains("nano-gpt.com") -> ProviderType.NANOGPT
            t == "gemini" || t == "google" || u.contains("generativelanguage.googleapis.com") ->
                ProviderType.GOOGLE_AI_STUDIO
            else -> ProviderType.OPENAI_COMPAT
        }
    }

    /**
     * Merges restored providers into Room, filling API keys/models into existing matching
     * built-in templates (OpenRouter / NanoGPT / Google AI Studio) or same baseUrl entries
     * to avoid duplicate providers.
     */
    suspend fun restoreIntoDatabase(
        db: OnlyChatDatabase,
        restorable: List<RestorableProvider>
    ): Pair<Int, Int> {
        if (restorable.isEmpty()) return 0 to 0
        val existingProviders = db.providerDao().getAll().toMutableList()
        var providersCount = 0
        var modelsCount = 0

        for ((idx, rp) in restorable.withIndex()) {
            val cleanUrl = rp.baseUrl.trim().trimEnd('/').ifEmpty { rp.type.defaultBaseUrl }
            val match = existingProviders.firstOrNull { ep ->
                (rp.type != ProviderType.OPENAI_COMPAT && ep.type == rp.type.name) ||
                    ep.baseUrl.trim().trimEnd('/').equals(cleanUrl, ignoreCase = true)
            }

            val targetProvider = if (match != null) {
                match.copy(
                    apiKey = rp.apiKey.ifBlank { match.apiKey },
                    baseUrl = if (match.baseUrl.isBlank()) cleanUrl else match.baseUrl,
                    enabled = true
                )
            } else {
                ProviderEntity(
                    id = "prov-imp-${UUID.randomUUID()}",
                    name = rp.name.ifBlank { rp.type.label },
                    type = rp.type.name,
                    baseUrl = cleanUrl,
                    apiKey = rp.apiKey,
                    enabled = true,
                    sortOrder = existingProviders.size + idx
                ).also { existingProviders.add(it) }
            }

            db.providerDao().upsert(targetProvider)
            providersCount++

            if (rp.models.isNotEmpty()) {
                val modelEntities = rp.models.mapNotNull { rm ->
                    val cleanId = rm.baseModelId.trim()
                    if (cleanId.isEmpty()) return@mapNotNull null
                    val existing = db.modelPresetDao().findByProviderAndModel(targetProvider.id, cleanId)
                    if (existing != null) return@mapNotNull null
                    ModelPresetEntity(
                        id = ModelIdGenerator.deterministicModelId(targetProvider.id, cleanId),
                        providerId = targetProvider.id,
                        baseModelId = cleanId,
                        displayName = rm.displayName.ifBlank { cleanId.substringAfterLast('/') },
                        contextLength = rm.contextLength,
                        updatedAt = System.currentTimeMillis()
                    )
                }
                if (modelEntities.isNotEmpty()) {
                    db.modelPresetDao().upsertAll(modelEntities)
                    modelsCount += modelEntities.size
                }
            }
        }
        return providersCount to modelsCount
    }
}
