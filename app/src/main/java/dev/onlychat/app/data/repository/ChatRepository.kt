package dev.onlychat.app.data.repository

import dev.onlychat.app.data.db.AssistantEntity
import dev.onlychat.app.data.db.ConversationEntity
import dev.onlychat.app.data.db.ConversationSummary
import dev.onlychat.app.data.db.MessageNodeEntity
import dev.onlychat.app.data.db.MessageNodeWithVariants
import dev.onlychat.app.data.db.MessageVariantEntity
import dev.onlychat.app.data.db.ModelPresetEntity
import dev.onlychat.app.data.db.OnlyChatDatabase
import dev.onlychat.app.data.db.PromptModuleEntity
import dev.onlychat.app.data.db.ProviderEntity
import dev.onlychat.app.data.model.ApiPolicy
import dev.onlychat.app.data.model.DEFAULT_ASSISTANT_ID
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
    fun observeAssistants(): Flow<List<AssistantEntity>> = db.assistantDao().observeAll()
    fun observePromptModules(): Flow<List<PromptModuleEntity>> = db.promptModuleDao().observeAll()
    fun observeConversationSummaries(): Flow<List<ConversationSummary>> = db.conversationDao().observeSummaries()
    fun observeConversation(id: String): Flow<ConversationEntity?> = db.conversationDao().observeById(id)
    fun observeMessages(conversationId: String): Flow<List<MessageNodeWithVariants>> =
        db.messageDao().observeNodesWithVariants(conversationId)

    suspend fun getAllProviders(): List<ProviderEntity> = db.providerDao().getAll()
    suspend fun getProvider(id: String): ProviderEntity? = db.providerDao().getById(id)
    suspend fun getModel(id: String): ModelPresetEntity? = db.modelPresetDao().getById(id)
    suspend fun getAllAssistants(): List<AssistantEntity> = db.assistantDao().getAll()
    suspend fun getAssistant(id: String): AssistantEntity? = db.assistantDao().getById(id)
    suspend fun getAllPromptModules(): List<PromptModuleEntity> = db.promptModuleDao().getAll()
    suspend fun getConversation(id: String): ConversationEntity? = db.conversationDao().getById(id)
    suspend fun getMessages(conversationId: String): List<MessageNodeWithVariants> =
        db.messageDao().getNodesWithVariants(conversationId)

    suspend fun seedDefaultsIfNeeded() {
        val now = System.currentTimeMillis()
        if (db.assistantDao().count() == 0) {
            db.assistantDao().upsert(
                AssistantEntity(
                    id = DEFAULT_ASSISTANT_ID,
                    name = "默认助手",
                    description = "未归类对话的默认角色",
                    corePrompt = "",
                    moduleIdsJson = "[]",
                    isDefault = true,
                    sortOrder = 0,
                    createdAt = now,
                    updatedAt = now
                )
            )
        }
        if (db.promptModuleDao().count() == 0) {
            db.promptModuleDao().upsertAll(
                listOf(
                    PromptModuleEntity(
                        id = "module-zh-cn",
                        name = "仅用简体中文",
                        description = "强制模型使用标准简体中文回复",
                        content = "你只能使用标准简体中文进行回复。除非用户明确要求或涉及专有名词/代码，否则不要混用繁体或英文。",
                        sortOrder = 0,
                        createdAt = now,
                        updatedAt = now
                    ),
                    PromptModuleEntity(
                        id = "module-concise",
                        name = "简洁直给",
                        description = "减少客套与废话，直接给结论",
                        content = "回答保持简洁直接，省略寒暄、重复总结与无意义铺垫，先给核心结论。",
                        sortOrder = 1,
                        createdAt = now,
                        updatedAt = now
                    ),
                    PromptModuleEntity(
                        id = "module-code-lang",
                        name = "代码块标注语言",
                        description = "所有代码围栏明确标注语言名",
                        content = "输出代码时务必在 Markdown 代码块开头标注准确语言名称（如 kotlin、python、json），便于高亮与复制。",
                        sortOrder = 2,
                        createdAt = now,
                        updatedAt = now
                    )
                )
            )
        }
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
                id = "model-or-claude-opus-5.5",
                providerId = openRouterId,
                baseModelId = "anthropic/claude-opus-5.5",
                displayName = "Claude Opus 5.5",
                isFavorite = true
            ),
            ModelPresetEntity(
                id = "model-or-claude-fable-5.2",
                providerId = openRouterId,
                baseModelId = "anthropic/claude-fable-5-2",
                displayName = "Claude Fable 5.2"
            ),
            ModelPresetEntity(
                id = "model-or-gpt-6.3-astra",
                providerId = openRouterId,
                baseModelId = "openai/gpt-6.3-astra",
                displayName = "GPT-6.3 Astra"
            ),
            ModelPresetEntity(
                id = "model-or-gemini-3.6-flash",
                providerId = openRouterId,
                baseModelId = "google/gemini-3.6-flash",
                displayName = "Gemini 3.6 Flash"
            ),
            ModelPresetEntity(
                id = "model-or-deepseek-v4.1-flash",
                providerId = openRouterId,
                baseModelId = "deepseek/deepseek-v4.1-flash-1214",
                displayName = "DeepSeek V4.1 Flash"
            ),
            ModelPresetEntity(
                id = "model-ng-deepseek-v4.1-flash",
                providerId = nanoGptId,
                baseModelId = "deepseek/deepseek-v4.1-flash-1214",
                displayName = "DeepSeek V4.1 Flash",
                isFavorite = true
            ),
            ModelPresetEntity(
                id = "model-ng-claude-opus-5.5",
                providerId = nanoGptId,
                baseModelId = "anthropic/claude-opus-5.5",
                displayName = "Claude Opus 5.5"
            ),
            ModelPresetEntity(
                id = "model-ng-gpt-6.3-astra",
                providerId = nanoGptId,
                baseModelId = "openai/gpt-6.3-astra",
                displayName = "GPT-6.3 Astra"
            ),
            ModelPresetEntity(
                id = "model-gemini-3.6-flash",
                providerId = geminiId,
                baseModelId = "gemini-3.6-flash",
                displayName = "Gemini 3.6 Flash",
                isFavorite = true
            ),
            ModelPresetEntity(
                id = "model-gemini-3.1-pro-preview",
                providerId = geminiId,
                baseModelId = "gemini-3.1-pro-preview",
                displayName = "Gemini 3.1 Pro"
            ),
            ModelPresetEntity(
                id = "model-gemini-4-carbon",
                providerId = geminiId,
                baseModelId = "gemini-4-carbon",
                displayName = "Gemini 4 Carbon"
            ),
            ModelPresetEntity(
                id = "model-gemini-4-neon",
                providerId = geminiId,
                baseModelId = "gemini-4-neon",
                displayName = "Gemini 4 Neon"
            )
        )
        db.modelPresetDao().upsertAll(starterModels)
    }

    suspend fun searchConversationsV2(
        rawQuery: String,
        assistantId: String? = null
    ): Result<List<dev.onlychat.app.data.db.SearchMatchRow>> = runCatching {
        val terms = SearchQueryParser.tokenize(rawQuery)
        if (terms.isEmpty()) return@runCatching emptyList()
        if (terms.size == 1) {
            val escaped = SearchQueryParser.escapeLike(terms[0])
            db.conversationDao().searchConversationsV2(
                pattern = "%$escaped%",
                assistantId = assistantId
            )
        } else {
            val (sql, args) = SearchQueryParser.buildRawSearchSql(terms, assistantId)
            db.conversationDao().searchConversationsRaw(
                androidx.sqlite.db.SimpleSQLiteQuery(sql, args)
            )
        }
    }

    suspend fun upsertProvider(provider: ProviderEntity) = db.providerDao().upsert(provider)
    suspend fun deleteProvider(id: String) = db.providerDao().deleteById(id)

    suspend fun upsertModel(model: ModelPresetEntity) = db.modelPresetDao().upsert(model)
    suspend fun upsertModels(models: List<ModelPresetEntity>) = db.modelPresetDao().upsertAll(models)
    suspend fun setModelFavorite(id: String, favorite: Boolean) = db.modelPresetDao().setFavorite(id, favorite)
    suspend fun deleteModel(id: String) = db.modelPresetDao().deleteById(id)

    suspend fun upsertAssistant(assistant: AssistantEntity) = db.assistantDao().upsert(assistant)

    suspend fun deleteAssistantSafely(assistantId: String) {
        if (assistantId == DEFAULT_ASSISTANT_ID) return
        db.conversationDao().reassignAssistant(assistantId, DEFAULT_ASSISTANT_ID)
        db.assistantDao().deleteById(assistantId)
    }

    suspend fun mergeAssistantInto(sourceAssistantId: String, targetAssistantId: String) {
        if (sourceAssistantId == targetAssistantId || sourceAssistantId == DEFAULT_ASSISTANT_ID) return
        db.conversationDao().reassignAssistant(sourceAssistantId, targetAssistantId)
        db.assistantDao().deleteById(sourceAssistantId)
    }

    suspend fun upsertPromptModule(module: PromptModuleEntity) = db.promptModuleDao().upsert(module)
    suspend fun deletePromptModule(id: String) = db.promptModuleDao().deleteById(id)

    suspend fun moveConversationToAssistant(conversationId: String, assistantId: String) {
        db.conversationDao().updateAssistant(conversationId, assistantId, System.currentTimeMillis())
    }

    suspend fun createConversation(
        title: String = "新对话",
        assistantId: String = DEFAULT_ASSISTANT_ID,
        providerId: String? = null,
        modelId: String? = null,
        systemPrompt: String = ""
    ): ConversationEntity {
        val now = System.currentTimeMillis()
        val conv = ConversationEntity(
            id = UUID.randomUUID().toString(),
            title = title,
            assistantId = assistantId,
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
        text: String,
        attachments: List<MessagePart.Attachment> = emptyList()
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
        val parts = mutableListOf<MessagePart>()
        parts.addAll(attachments)
        if (text.isNotEmpty()) {
            parts.add(MessagePart.Text(text))
        }
        val plain = text.ifBlank {
            attachments.joinToString(" ") { if (it.isImage) "[图片: ${it.displayName}]" else "[文件: ${it.displayName}]" }
        }
        val variant = MessageVariantEntity(
            id = UUID.randomUUID().toString(),
            nodeId = node.id,
            conversationId = conversationId,
            variantIndex = 0,
            role = MessageRole.USER,
            partsJson = encodeParts(parts),
            plainText = plain,
            status = VariantStatus.SUCCESS,
            createdAt = now,
            finishedAt = now
        )
        db.messageDao().insertNode(node)
        db.messageDao().insertVariant(variant)
        val preview = plain.replace('\n', ' ').take(100)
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
        if (existingNodeId != null) {
            db.messageDao().selectVariant(existingNodeId, variantIndex)
        }
        return node to variant
    }

    suspend fun createCompactionPlaceholder(
        conversationId: String,
        snapshot: ModelSnapshot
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
        val variant = MessageVariantEntity(
            id = UUID.randomUUID().toString(),
            nodeId = node.id,
            conversationId = conversationId,
            variantIndex = 0,
            role = MessageRole.SYSTEM,
            partsJson = "[]",
            plainText = "",
            status = VariantStatus.STREAMING,
            modelSnapshotJson = json.encodeToString(snapshot),
            isContextCheckpoint = true,
            createdAt = now
        )
        db.messageDao().insertNode(node)
        db.messageDao().insertVariant(variant)
        return node to variant
    }

    suspend fun updateCompactionText(variantId: String, newText: String) {
        val existing = db.messageDao().getVariantById(variantId) ?: return
        val parts = listOf(MessagePart.Text(newText))
        db.messageDao().updateVariant(
            existing.copy(
                partsJson = encodeParts(parts),
                plainText = newText,
                finishedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun updateVariantText(variantId: String, newText: String): MessageVariantEntity? {
        val existing = db.messageDao().getVariantById(variantId) ?: return null
        val oldParts = decodeParts(existing.partsJson)
        val preserved = oldParts.filterNot { it is MessagePart.Text }
        val updatedParts = preserved + MessagePart.Text(newText)
        val updated = existing.copy(
            partsJson = encodeParts(updatedParts),
            plainText = newText,
            finishedAt = System.currentTimeMillis()
        )
        db.messageDao().updateVariant(updated)
        return updated
    }

    suspend fun setNodeBookmarked(nodeId: String, bookmarked: Boolean) {
        db.messageDao().setBookmarked(nodeId, bookmarked)
    }

    suspend fun getNode(nodeId: String): MessageNodeEntity? = db.messageDao().getNodeById(nodeId)

    suspend fun branchConversationFromNode(
        sourceConversationId: String,
        targetNodeId: String
    ): ConversationEntity? {
        val source = db.conversationDao().getById(sourceConversationId) ?: return null
        val allNodes = db.messageDao().getNodesWithVariants(sourceConversationId)
            .sortedBy { it.node.nodeIndex }
        val cutoffPos = allNodes.indexOfFirst { it.node.id == targetNodeId }
        if (cutoffPos < 0) return null
        val slice = allNodes.subList(0, cutoffPos + 1)

        val now = System.currentTimeMillis()
        val newConvId = UUID.randomUUID().toString()
        val branchTitle = "${source.title.removeSuffix(" (分支)").take(20)} (分支)"
        val newConv = source.copy(
            id = newConvId,
            title = branchTitle,
            isPinned = false,
            sourceApp = null,
            externalId = null,
            contentHash = null,
            createdAt = now,
            updatedAt = now
        )
        db.conversationDao().upsert(newConv)

        val newNodes = mutableListOf<MessageNodeEntity>()
        val newVariants = mutableListOf<MessageVariantEntity>()
        slice.forEachIndexed { idx, nw ->
            val newNodeId = UUID.randomUUID().toString()
            newNodes += nw.node.copy(
                id = newNodeId,
                conversationId = newConvId,
                nodeIndex = idx
            )
            nw.variants.sortedBy { it.variantIndex }.forEach { v ->
                newVariants += v.copy(
                    id = UUID.randomUUID().toString(),
                    nodeId = newNodeId,
                    conversationId = newConvId
                )
            }
        }
        db.messageDao().insertNodes(newNodes)
        db.messageDao().insertVariants(newVariants)
        return newConv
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

    suspend fun recoverStaleStreamingVariants(): Int {
        return db.messageDao().recoverStaleStreamingVariants()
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

    fun decodeModuleIds(raw: String): List<String> {
        if (raw.isBlank() || raw == "[]") return emptyList()
        return runCatching { json.decodeFromString<List<String>>(raw) }.getOrDefault(emptyList())
    }

    fun encodeModuleIds(ids: List<String>): String = json.encodeToString(ids)
}
