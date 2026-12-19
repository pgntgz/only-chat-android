package dev.onlychat.app.data.repository

import dev.onlychat.app.data.db.ConversationEntity
import dev.onlychat.app.data.db.ConversationSummary
import dev.onlychat.app.data.db.MessageNodeEntity
import dev.onlychat.app.data.db.MessageNodeWithVariants
import dev.onlychat.app.data.db.MessageVariantEntity
import dev.onlychat.app.data.db.ModelPresetEntity
import dev.onlychat.app.data.db.OnlyChatDatabase
import dev.onlychat.app.data.db.ProviderEntity
import dev.onlychat.app.data.model.ApiPolicy
import dev.onlychat.app.data.model.MessagePart
import dev.onlychat.app.data.model.MessageRole
import dev.onlychat.app.data.model.ModelSnapshot
import dev.onlychat.app.data.model.ProviderType
import dev.onlychat.app.data.model.VariantStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

class ChatRepository(private val db: OnlyChatDatabase) {

    val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
        isLenient = true
    }

    fun observeProviders(): Flow<List<ProviderEntity>> = db.providerDao().observeAll()
    fun observeModels(): Flow<List<ModelPresetEntity>> = db.modelPresetDao().observeAll()
    fun observeConversationSummaries(): Flow<List<ConversationSummary>> = db.conversationDao().observeSummaries()
    fun observeConversation(id: String): Flow<ConversationEntity?> = db.conversationDao().observeById(id)
    fun observeMessages(conversationId: String): Flow<List<MessageNodeWithVariants>> =
        db.messageDao().observeNodesWithVariants(conversationId)

    suspend fun getAllProviders(): List<ProviderEntity> = db.providerDao().getAll()
    suspend fun getProvider(id: String): ProviderEntity? = db.providerDao().getById(id)
    suspend fun getModel(id: String): ModelPresetEntity? = db.modelPresetDao().getById(id)
    suspend fun getConversation(id: String): ConversationEntity? = db.conversationDao().getById(id)
    suspend fun getMessages(conversationId: String): List<MessageNodeWithVariants> =
        db.messageDao().getNodesWithVariants(conversationId)

    suspend fun seedDefaultsIfNeeded() {
        if (db.providerDao().count() > 0) return

        val openRouterId = "provider-openrouter"
        val nanoGptId = "provider-nanogpt"
        val geminiId = "provider-google-ai-studio"

        db.providerDao().upsert(
            ProviderEntity(
                id = openRouterId,
                name = "OpenRouter",
                type = ProviderType.OPENROUTER.name,
                baseUrl = ProviderType.OPENROUTER.defaultBaseUrl,
                sortOrder = 0
            )
        )
        db.providerDao().upsert(
            ProviderEntity(
                id = nanoGptId,
                name = "NanoGPT",
                type = ProviderType.NANOGPT.name,
                baseUrl = ProviderType.NANOGPT.defaultBaseUrl,
                sortOrder = 1
            )
        )
        db.providerDao().upsert(
            ProviderEntity(
                id = geminiId,
                name = "Google AI Studio",
                type = ProviderType.GOOGLE_AI_STUDIO.name,
                baseUrl = ProviderType.GOOGLE_AI_STUDIO.defaultBaseUrl,
                sortOrder = 2
            )
        )

        val starterModels = listOf(
            ModelPresetEntity(
                id = "model-or-claude-sonnet-4",
                providerId = openRouterId,
                baseModelId = "anthropic/claude-sonnet-4",
                displayName = "Claude Sonnet 4",
                isFavorite = true
            ),
            ModelPresetEntity(
                id = "model-or-deepseek-r1",
                providerId = openRouterId,
                baseModelId = "deepseek/deepseek-r1",
                displayName = "DeepSeek R1"
            ),
            ModelPresetEntity(
                id = "model-or-gemini-2.5-pro",
                providerId = openRouterId,
                baseModelId = "google/gemini-2.5-pro",
                displayName = "Gemini 2.5 Pro"
            ),
            ModelPresetEntity(
                id = "model-ng-deepseek-chat",
                providerId = nanoGptId,
                baseModelId = "deepseek-chat",
                displayName = "DeepSeek Chat",
                isFavorite = true
            ),
            ModelPresetEntity(
                id = "model-ng-claude-sonnet-4.5",
                providerId = nanoGptId,
                baseModelId = "anthropic/claude-sonnet-4.5",
                displayName = "Claude Sonnet 4.5"
            ),
            ModelPresetEntity(
                id = "model-gemini-2.5-flash",
                providerId = geminiId,
                baseModelId = "gemini-2.5-flash",
                displayName = "Gemini 2.5 Flash",
                isFavorite = true
            ),
            ModelPresetEntity(
                id = "model-gemini-2.5-pro",
                providerId = geminiId,
                baseModelId = "gemini-2.5-pro",
                displayName = "Gemini 2.5 Pro"
            )
        )
        db.modelPresetDao().upsertAll(starterModels)
    }

    suspend fun searchConversations(rawQuery: String): List<ConversationSummary> {
        val cleaned = rawQuery.trim()
        if (cleaned.isEmpty()) return emptyList()
        val ftsQuery = cleaned.replace("\"", "").split(Regex("\\s+"))
            .filter { it.isNotEmpty() }
            .joinToString(" ") { "\"$it\"*" }
        return runCatching {
            db.conversationDao().searchSummaries(cleaned, ftsQuery.ifEmpty { "\"$cleaned\"*" })
        }.getOrDefault(emptyList())
    }

    suspend fun upsertProvider(provider: ProviderEntity) = db.providerDao().upsert(provider)
    suspend fun deleteProvider(id: String) = db.providerDao().deleteById(id)

    suspend fun upsertModel(model: ModelPresetEntity) = db.modelPresetDao().upsert(model)
    suspend fun upsertModels(models: List<ModelPresetEntity>) = db.modelPresetDao().upsertAll(models)
    suspend fun deleteModel(id: String) = db.modelPresetDao().deleteById(id)

    suspend fun createConversation(
        title: String = "新对话",
        providerId: String? = null,
        modelId: String? = null,
        systemPrompt: String = ""
    ): ConversationEntity {
        val now = System.currentTimeMillis()
        val conv = ConversationEntity(
            id = UUID.randomUUID().toString(),
            title = title,
            systemPrompt = systemPrompt,
            activeProviderId = providerId,
            activeModelId = modelId,
            createdAt = now,
            updatedAt = now
        )
        db.conversationDao().upsert(conv)
        return conv
    }

    suspend fun updateConversationTitle(id: String, title: String) {
        db.conversationDao().updateTitle(id, title, System.currentTimeMillis())
    }

    suspend fun updateConversationSystemPrompt(id: String, systemPrompt: String) {
        val existing = db.conversationDao().getById(id) ?: return
        db.conversationDao().update(existing.copy(systemPrompt = systemPrompt, updatedAt = System.currentTimeMillis()))
    }

    suspend fun updateConversationPolicy(id: String, policy: ApiPolicy) {
        db.conversationDao().updatePolicy(id, encodePolicy(policy), System.currentTimeMillis())
    }

    suspend fun updateConversationActiveModel(id: String, providerId: String?, modelId: String?) {
        db.conversationDao().updateActiveModel(id, providerId, modelId, System.currentTimeMillis())
    }

    suspend fun togglePinConversation(id: String, pinned: Boolean) {
        db.conversationDao().setPinned(id, pinned)
    }

    suspend fun deleteConversation(id: String) = db.conversationDao().deleteById(id)

    suspend fun appendUserMessage(
        conversationId: String,
        text: String
    ): Pair<MessageNodeEntity, MessageVariantEntity> {
        val now = System.currentTimeMillis()
        val nextIndex = db.messageDao().getMaxNodeIndex(conversationId) + 1
        val node = MessageNodeEntity(
            id = UUID.randomUUID().toString(),
            conversationId = conversationId,
            nodeIndex = nextIndex,
            selectedVariantIndex = 0,
            createdAt = now
        )
        val parts = listOf(MessagePart.Text(text))
        val variant = MessageVariantEntity(
            id = UUID.randomUUID().toString(),
            nodeId = node.id,
            conversationId = conversationId,
            variantIndex = 0,
            role = MessageRole.USER,
            partsJson = encodeParts(parts),
            plainText = text,
            status = VariantStatus.SUCCESS,
            createdAt = now,
            finishedAt = now
        )
        db.messageDao().insertNode(node)
        db.messageDao().insertVariant(variant)
        val preview = text.replace('\n', ' ').take(100)
        db.conversationDao().updatePreview(conversationId, preview, now)
        return node to variant
    }

    suspend fun createAssistantPlaceholder(
        conversationId: String,
        snapshot: ModelSnapshot,
        existingNodeId: String? = null
    ): Pair<MessageNodeEntity, MessageVariantEntity> {
        val now = System.currentTimeMillis()
        val node: MessageNodeEntity
        val variantIndex: Int
        if (existingNodeId == null) {
            val nextIndex = db.messageDao().getMaxNodeIndex(conversationId) + 1
            node = MessageNodeEntity(
                id = UUID.randomUUID().toString(),
                conversationId = conversationId,
                nodeIndex = nextIndex,
                selectedVariantIndex = 0,
                createdAt = now
            )
            variantIndex = 0
            db.messageDao().insertNode(node)
        } else {
            variantIndex = db.messageDao().getMaxVariantIndex(existingNodeId) + 1
            db.messageDao().selectVariant(existingNodeId, variantIndex)
            node = MessageNodeEntity(
                id = existingNodeId,
                conversationId = conversationId,
                nodeIndex = 0,
                selectedVariantIndex = variantIndex,
                createdAt = now
            )
        }
        val variant = MessageVariantEntity(
            id = UUID.randomUUID().toString(),
            nodeId = node.id,
            conversationId = conversationId,
            variantIndex = variantIndex,
            role = MessageRole.ASSISTANT,
            partsJson = "[]",
            plainText = "",
            status = VariantStatus.STREAMING,
            modelSnapshotJson = json.encodeToString(snapshot),
            createdAt = now
        )
        db.messageDao().insertVariant(variant)
        return node to variant
    }

    suspend fun updateVariant(variant: MessageVariantEntity, updatePreview: Boolean = false) {
        db.messageDao().updateVariant(variant)
        if (updatePreview && variant.plainText.isNotBlank()) {
            db.conversationDao().updatePreview(
                variant.conversationId,
                variant.plainText.replace('\n', ' ').take(100),
                System.currentTimeMillis()
            )
        }
    }

    suspend fun selectVariant(nodeId: String, variantIndex: Int) {
        db.messageDao().selectVariant(nodeId, variantIndex)
    }

    suspend fun deleteNode(nodeId: String) = db.messageDao().deleteNode(nodeId)

    suspend fun deleteNodesAfter(conversationId: String, afterIndex: Int) {
        db.messageDao().deleteNodesAfter(conversationId, afterIndex)
    }

    fun decodePolicy(raw: String): ApiPolicy {
        if (raw.isBlank() || raw == "{}") return ApiPolicy()
        return runCatching { json.decodeFromString<ApiPolicy>(raw) }.getOrDefault(ApiPolicy())
    }

    fun encodePolicy(policy: ApiPolicy): String = json.encodeToString(policy)

    fun decodeParts(raw: String): List<MessagePart> {
        if (raw.isBlank() || raw == "[]") return emptyList()
        return runCatching { json.decodeFromString<List<MessagePart>>(raw) }.getOrDefault(emptyList())
    }

    fun encodeParts(parts: List<MessagePart>): String = json.encodeToString(parts)
}
