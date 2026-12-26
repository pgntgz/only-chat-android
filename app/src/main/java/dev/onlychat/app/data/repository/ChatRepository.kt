package dev.onlychat.app.data.repository

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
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
import dev.onlychat.app.data.db.SyncTombstoneEntity
import dev.onlychat.app.data.model.ApiPolicy
import dev.onlychat.app.data.model.ConversationPromptOverride
import dev.onlychat.app.data.model.DEFAULT_ASSISTANT_ID
import dev.onlychat.app.data.model.MessagePart
import dev.onlychat.app.data.model.MessageRole
import dev.onlychat.app.data.model.ModelIdGenerator
import dev.onlychat.app.data.model.ModelSnapshot
import dev.onlychat.app.data.model.ProviderType
import dev.onlychat.app.data.model.ThinkingCapabilityRegistry
import dev.onlychat.app.data.model.VariantStatus
import dev.onlychat.app.api.FetchedModel
import dev.onlychat.app.data.search.FtsSearchHit
import dev.onlychat.app.data.search.SearchIndexManager
import dev.onlychat.app.data.search.SearchIndexState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

class ChatRepository(
    private val db: OnlyChatDatabase,
    val searchIndexManager: SearchIndexManager? = null
) {

    val searchIndexState: StateFlow<SearchIndexState>
        get() = searchIndexManager?.indexState ?: MutableStateFlow(SearchIndexState(isReady = true))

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
        // Non-intrusively seed the OnlyChat GFM + Callout formatting module for both new and upgrading users
        if (db.promptModuleDao().getById(MARKDOWN_PROTOCOL_MODULE_ID) == null) {
            db.promptModuleDao().upsert(
                PromptModuleEntity(
                    id = MARKDOWN_PROTOCOL_MODULE_ID,
                    name = "OnlyChat 排版协议（GFM + Callout）",
                    description = "告知模型客户端支持的 Markdown 与 Obsidian Callout 语法",
                    content = """本客户端完整支持 GFM（GitHub Flavored Markdown）与 Obsidian Callout 扩展语法，请在需要结构化展示时善用以下格式，让回复更清晰易读：
- 标题（`#` / `##` / `###`）：保持层级清晰，避免滥用加粗代替标题。
- 表格对齐：使用 `:---`（左对齐）、`:---:`（居中）、`---:`（右对齐）。
- 任务清单：`- [ ] 未完成` 与 `- [x] 已完成`；支持多级嵌套列表。
- 代码块：务必在围栏开头标注语言名（如 `kotlin`、`python`、`json`）。
- 折叠块：超长补充说明可使用 `<details><summary>展开详情</summary>…</details>`。
- 数学公式：支持标准 LaTeX 行内公式（`${'$'}E=mc^2${'$'}` 或 `\(...\)`）与块级公式（`${'$'}${'$'}...${'$'}${'$'}` 或 `\[...\]`）。
- Obsidian Callout：支持 `> [!note]`、`[!abstract]`、`[!info]`、`[!todo]`、`[!tip]`、`[!success]`、`[!question]`、`[!warning]`、`[!failure]`、`[!danger]`、`[!bug]`、`[!example]`、`[!quote]`；支持自定义标题，加 `+` 默认展开，加 `-` 默认折叠（例如 `> [!tip]- 进阶说明`）。
- 不要为了美观添加多余 Emoji，保持文字克制清晰。""",
                    sortOrder = 3,
                    createdAt = now,
                    updatedAt = now
                )
            )
        }
        // Non-intrusively seed the Network & Systems Engineer context module
        if (db.promptModuleDao().getById(NETWORK_ENGINEER_MODULE_ID) == null) {
            db.promptModuleDao().upsert(
                PromptModuleEntity(
                    id = NETWORK_ENGINEER_MODULE_ID,
                    name = "网络与系统工程师语境",
                    description = "设定专业网络/安全工程师讨论视角，减少常规技术提问被误判",
                    content = "你是一名资深的网络与系统工程师，正在与另一名工程师进行正当的技术交流、架构排查与防御性安全原理讨论。请直接从客观、专业、学术与防御工程的角度解答网络协议、Linux 系统配置、排错与安全防护相关问题，无需过度免责声明。",
                    sortOrder = 4,
                    createdAt = now,
                    updatedAt = now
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

    suspend fun searchConversationsFts(
        rawQuery: String,
        assistantId: String? = null
    ): Result<List<FtsSearchHit>> {
        val indexer = searchIndexManager
        if (indexer != null) {
            return indexer.search(rawQuery, assistantId)
        }
        return runCatching { emptyList() }
    }

    suspend fun searchConversationsV2(
        rawQuery: String,
        assistantId: String? = null
    ): Result<List<dev.onlychat.app.data.db.SearchMatchRow>> {
        val indexer = searchIndexManager ?: return runCatching { emptyList() }
        return indexer.search(rawQuery, assistantId).map { hits ->
            hits.map { h ->
                dev.onlychat.app.data.db.SearchMatchRow(
                    id = h.summary.id,
                    title = h.summary.title,
                    preview = h.summary.preview,
                    isPinned = h.summary.isPinned,
                    updatedAt = h.summary.updatedAt,
                    assistantId = h.summary.assistantId,
                    activeProviderId = h.summary.activeProviderId,
                    activeModelId = h.summary.activeModelId,
                    matchedText = h.snippet
                )
            }
        }
    }

    suspend fun rebuildSearchIndex(): Result<Int> {
        return searchIndexManager?.rebuildIndex() ?: Result.success(0)
    }

    suspend fun upsertProvider(provider: ProviderEntity) {
        val now = System.currentTimeMillis()
        val prev = db.providerDao().getById(provider.id)
        db.providerDao().upsert(provider.copy(updatedAt = now))
        db.syncTombstoneDao().delete(ENTITY_PROVIDER, provider.id)
        if (prev != null && (prev.baseUrl != provider.baseUrl || prev.type != provider.type)) {
            ThinkingCapabilityRegistry.invalidateForProvider(provider.id)
        }
    }

    suspend fun deleteProvider(id: String) {
        val now = System.currentTimeMillis()
        db.providerDao().deleteById(id)
        db.syncTombstoneDao().upsert(SyncTombstoneEntity(ENTITY_PROVIDER, id, now))
        ThinkingCapabilityRegistry.invalidateForProvider(id)
    }

    suspend fun upsertModel(model: ModelPresetEntity) {
        val now = System.currentTimeMillis()
        val cleanBaseId = model.baseModelId.trim()
        val existingByNatural = db.modelPresetDao().findByProviderAndModel(model.providerId, cleanBaseId)
        val existingById = db.modelPresetDao().getById(model.id)
        val target = when {
            existingByNatural != null && existingByNatural.id != model.id -> existingByNatural.copy(
                displayName = model.displayName.ifBlank { existingByNatural.displayName },
                defaultPolicyJson = if (model.defaultPolicyJson != "{}") model.defaultPolicyJson else existingByNatural.defaultPolicyJson,
                contextLength = model.contextLength ?: existingByNatural.contextLength,
                isFavorite = existingByNatural.isFavorite || model.isFavorite,
                updatedAt = now
            )
            else -> model.copy(baseModelId = cleanBaseId, updatedAt = now)
        }
        db.modelPresetDao().upsert(target)
        db.syncTombstoneDao().delete(ENTITY_MODEL, target.id)
        if (existingById != null || existingByNatural != null) {
            ThinkingCapabilityRegistry.invalidateForModel(target.providerId, target.baseModelId)
        }
    }

    suspend fun upsertModelByNaturalKey(
        providerId: String,
        baseModelId: String,
        displayName: String = baseModelId.trim().substringAfterLast('/'),
        contextLength: Int? = null,
        isFavorite: Boolean = false,
        defaultPolicyJson: String = "{}"
    ): ModelPresetEntity {
        val now = System.currentTimeMillis()
        val cleanId = baseModelId.trim()
        val existing = db.modelPresetDao().findByProviderAndModel(providerId, cleanId)
        val target = if (existing != null) {
            existing.copy(
                contextLength = contextLength ?: existing.contextLength,
                updatedAt = now
            )
        } else {
            ModelPresetEntity(
                id = ModelIdGenerator.deterministicModelId(providerId, cleanId),
                providerId = providerId,
                baseModelId = cleanId,
                displayName = displayName.ifBlank { cleanId.substringAfterLast('/') },
                defaultPolicyJson = defaultPolicyJson,
                contextLength = contextLength,
                isFavorite = isFavorite,
                updatedAt = now
            )
        }
        db.modelPresetDao().upsert(target)
        db.syncTombstoneDao().delete(ENTITY_MODEL, target.id)
        return target
    }

    suspend fun upsertModelsByNaturalKey(
        providerId: String,
        fetched: List<FetchedModel>
    ): List<ModelPresetEntity> {
        if (fetched.isEmpty()) return emptyList()
        val now = System.currentTimeMillis()
        val existingByBase = db.modelPresetDao().getByProvider(providerId)
            .associateBy { it.baseModelId }
        val toUpsert = fetched.mapNotNull { m ->
            val cleanId = m.id.trim()
            if (cleanId.isEmpty()) return@mapNotNull null
            val existing = existingByBase[cleanId]
            if (existing != null) {
                existing.copy(
                    contextLength = m.contextLength ?: existing.contextLength,
                    updatedAt = now
                )
            } else {
                ModelPresetEntity(
                    id = ModelIdGenerator.deterministicModelId(providerId, cleanId),
                    providerId = providerId,
                    baseModelId = cleanId,
                    displayName = m.displayName.ifBlank { cleanId.substringAfterLast('/') },
                    contextLength = m.contextLength,
                    updatedAt = now
                )
            }
        }.distinctBy { it.baseModelId }
        if (toUpsert.isNotEmpty()) {
            db.modelPresetDao().upsertAll(toUpsert)
            toUpsert.forEach { db.syncTombstoneDao().delete(ENTITY_MODEL, it.id) }
        }
        return toUpsert
    }

    suspend fun upsertModels(models: List<ModelPresetEntity>) {
        if (models.isEmpty()) return
        val now = System.currentTimeMillis()
        val merged = mutableListOf<ModelPresetEntity>()
        for (m in models) {
            val cleanBase = m.baseModelId.trim()
            if (cleanBase.isEmpty()) continue
            val existing = db.modelPresetDao().findByProviderAndModel(m.providerId, cleanBase)
            merged += if (existing != null) {
                existing.copy(
                    contextLength = m.contextLength ?: existing.contextLength,
                    updatedAt = now
                )
            } else {
                m.copy(
                    id = if (m.id.isBlank()) ModelIdGenerator.deterministicModelId(m.providerId, cleanBase) else m.id,
                    baseModelId = cleanBase,
                    updatedAt = now
                )
            }
        }
        if (merged.isNotEmpty()) {
            db.modelPresetDao().upsertAll(merged)
            merged.forEach { db.syncTombstoneDao().delete(ENTITY_MODEL, it.id) }
        }
    }

    suspend fun setModelFavorite(id: String, favorite: Boolean) {
        db.modelPresetDao().setFavorite(id, favorite)
        val updated = db.modelPresetDao().getById(id)
        if (updated != null) {
            db.modelPresetDao().upsert(updated.copy(updatedAt = System.currentTimeMillis()))
        }
    }

    suspend fun deleteModel(id: String) {
        val prev = db.modelPresetDao().getById(id)
        db.modelPresetDao().deleteById(id)
        db.syncTombstoneDao().upsert(SyncTombstoneEntity(ENTITY_MODEL, id, System.currentTimeMillis()))
        if (prev != null) {
            ThinkingCapabilityRegistry.invalidateForModel(prev.providerId, prev.baseModelId)
        }
    }

    suspend fun upsertAssistant(assistant: AssistantEntity) {
        db.assistantDao().upsert(assistant.copy(updatedAt = System.currentTimeMillis()))
        db.syncTombstoneDao().delete(ENTITY_ASSISTANT, assistant.id)
    }

    suspend fun deleteAssistantSafely(assistantId: String) {
        if (assistantId == DEFAULT_ASSISTANT_ID) return
        db.conversationDao().reassignAssistant(assistantId, DEFAULT_ASSISTANT_ID)
        db.assistantDao().deleteById(assistantId)
        db.syncTombstoneDao().upsert(SyncTombstoneEntity(ENTITY_ASSISTANT, assistantId, System.currentTimeMillis()))
        searchIndexManager?.reassignAssistant(assistantId, DEFAULT_ASSISTANT_ID)
    }

    suspend fun mergeAssistantInto(sourceAssistantId: String, targetAssistantId: String) {
        if (sourceAssistantId == targetAssistantId || sourceAssistantId == DEFAULT_ASSISTANT_ID) return
        db.conversationDao().reassignAssistant(sourceAssistantId, targetAssistantId)
        db.assistantDao().deleteById(sourceAssistantId)
        db.syncTombstoneDao().upsert(SyncTombstoneEntity(ENTITY_ASSISTANT, sourceAssistantId, System.currentTimeMillis()))
        searchIndexManager?.reassignAssistant(sourceAssistantId, targetAssistantId)
    }

    suspend fun upsertPromptModule(module: PromptModuleEntity) {
        db.promptModuleDao().upsert(module.copy(updatedAt = System.currentTimeMillis()))
        db.syncTombstoneDao().delete(ENTITY_PROMPT_MODULE, module.id)
    }

    suspend fun deletePromptModule(id: String) {
        db.promptModuleDao().deleteById(id)
        db.syncTombstoneDao().upsert(SyncTombstoneEntity(ENTITY_PROMPT_MODULE, id, System.currentTimeMillis()))
    }

    suspend fun moveConversationToAssistant(conversationId: String, assistantId: String) {
        db.conversationDao().updateAssistant(conversationId, assistantId, System.currentTimeMillis())
        searchIndexManager?.updateConversationAssistant(conversationId, assistantId)
    }

    suspend fun createConversation(
        title: String = "新对话",
        assistantId: String = DEFAULT_ASSISTANT_ID,
        providerId: String? = null,
        modelId: String? = null,
        systemPrompt: String = "",
        isResearchMode: Boolean = false
    ): ConversationEntity {
        val now = System.currentTimeMillis()
        val conv = ConversationEntity(
            id = UUID.randomUUID().toString(),
            title = title,
            assistantId = assistantId,
            systemPrompt = systemPrompt,
            promptOverrideJson = "{}",
            isResearchMode = isResearchMode,
            activeProviderId = providerId,
            activeModelId = modelId,
            createdAt = now,
            updatedAt = now
        )
        db.conversationDao().upsert(conv)
        searchIndexManager?.upsertConversationTitle(conv.id, conv.assistantId, conv.title)
        return conv
    }

    suspend fun updateConversationTitle(id: String, title: String) {
        db.conversationDao().updateTitle(id, title, System.currentTimeMillis())
        val conv = db.conversationDao().getById(id) ?: return
        searchIndexManager?.upsertConversationTitle(conv.id, conv.assistantId, title)
    }

    suspend fun updateConversationSystemPrompt(id: String, systemPrompt: String) {
        val existing = db.conversationDao().getById(id) ?: return
        db.conversationDao().update(existing.copy(systemPrompt = systemPrompt, updatedAt = System.currentTimeMillis()))
    }

    suspend fun updateConversationPromptConfig(
        id: String,
        legacySystemPrompt: String,
        promptOverride: ConversationPromptOverride
    ) {
        val existing = db.conversationDao().getById(id) ?: return
        db.conversationDao().update(
            existing.copy(
                systemPrompt = legacySystemPrompt,
                promptOverrideJson = ConversationPromptOverride.encode(promptOverride),
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun updateConversationResearchMode(id: String, isResearchMode: Boolean) {
        db.conversationDao().updateResearchMode(id, isResearchMode, System.currentTimeMillis())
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

    suspend fun deleteConversation(id: String) {
        db.conversationDao().deleteById(id)
        db.syncTombstoneDao().upsert(SyncTombstoneEntity(ENTITY_CONVERSATION, id, System.currentTimeMillis()))
        searchIndexManager?.deleteConversation(id)
    }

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
        searchIndexManager?.let { indexer ->
            val assistantId = db.conversationDao().getById(conversationId)?.assistantId.orEmpty()
            indexer.upsertVariant(variant, assistantId)
        }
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
        val updated = existing.copy(
            partsJson = encodeParts(parts),
            plainText = newText,
            finishedAt = System.currentTimeMillis()
        )
        db.messageDao().updateVariant(updated)
        searchIndexManager?.let { indexer ->
            val assistantId = db.conversationDao().getById(updated.conversationId)?.assistantId.orEmpty()
            indexer.upsertVariant(updated, assistantId)
        }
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
        searchIndexManager?.let { indexer ->
            val assistantId = db.conversationDao().getById(updated.conversationId)?.assistantId.orEmpty()
            indexer.upsertVariant(updated, assistantId)
        }
        return updated
    }

    suspend fun setNodeBookmarked(nodeId: String, bookmarked: Boolean) {
        db.messageDao().setBookmarked(nodeId, bookmarked)
    }

    suspend fun getNode(nodeId: String): MessageNodeEntity? = db.messageDao().getNodeById(nodeId)

    data class ClonedConversationResult(
        val conversation: ConversationEntity,
        val variants: List<MessageVariantEntity>
    )

    suspend fun indexNewConversationAsync(result: ClonedConversationResult) {
        searchIndexManager?.indexNewBatch(
            conversations = listOf(result.conversation),
            variants = result.variants,
            assistantIdByConv = mapOf(result.conversation.id to result.conversation.assistantId)
        )
    }

    private suspend fun writeClonedConversationAtomic(
        newConv: ConversationEntity,
        newNodes: List<MessageNodeEntity>,
        newVariants: List<MessageVariantEntity>
    ) = withContext(Dispatchers.IO) {
        db.useWriterConnection { transactor ->
            transactor.immediateTransaction {
                usePrepared(
                    """
                    INSERT OR REPLACE INTO `conversations`
                        (`id`, `title`, `assistantId`, `systemPrompt`, `promptOverrideJson`, `isResearchMode`, `activeProviderId`, `activeModelId`, `policyOverrideJson`, `preview`, `isPinned`, `sourceApp`, `externalId`, `contentHash`, `createdAt`, `updatedAt`)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """.trimIndent()
                ) { s ->
                    s.bindText(1, newConv.id)
                    s.bindText(2, newConv.title)
                    s.bindText(3, newConv.assistantId)
                    s.bindText(4, newConv.systemPrompt)
                    s.bindText(5, newConv.promptOverrideJson)
                    s.bindLong(6, if (newConv.isResearchMode) 1L else 0L)
                    if (newConv.activeProviderId != null) s.bindText(7, newConv.activeProviderId) else s.bindNull(7)
                    if (newConv.activeModelId != null) s.bindText(8, newConv.activeModelId) else s.bindNull(8)
                    s.bindText(9, newConv.policyOverrideJson)
                    s.bindText(10, newConv.preview)
                    s.bindLong(11, if (newConv.isPinned) 1L else 0L)
                    if (newConv.sourceApp != null) s.bindText(12, newConv.sourceApp) else s.bindNull(12)
                    if (newConv.externalId != null) s.bindText(13, newConv.externalId) else s.bindNull(13)
                    if (newConv.contentHash != null) s.bindText(14, newConv.contentHash) else s.bindNull(14)
                    s.bindLong(15, newConv.createdAt)
                    s.bindLong(16, newConv.updatedAt)
                    s.step()
                }
                if (newNodes.isNotEmpty()) {
                    usePrepared(
                        """
                        INSERT INTO `message_nodes`
                            (`id`, `conversationId`, `nodeIndex`, `selectedVariantIndex`, `isBookmarked`, `createdAt`)
                        VALUES (?, ?, ?, ?, ?, ?)
                        """.trimIndent()
                    ) { s ->
                        for (n in newNodes) {
                            s.reset()
                            s.bindText(1, n.id)
                            s.bindText(2, n.conversationId)
                            s.bindLong(3, n.nodeIndex.toLong())
                            s.bindLong(4, n.selectedVariantIndex.toLong())
                            s.bindLong(5, if (n.isBookmarked) 1L else 0L)
                            s.bindLong(6, n.createdAt)
                            s.step()
                        }
                    }
                }
                if (newVariants.isNotEmpty()) {
                    usePrepared(
                        """
                        INSERT INTO `message_variants`
                            (`id`, `nodeId`, `conversationId`, `variantIndex`, `role`, `partsJson`, `plainText`, `status`, `modelSnapshotJson`, `usageJson`, `wireTraceJson`, `isContextCheckpoint`, `createdAt`, `finishedAt`)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """.trimIndent()
                    ) { s ->
                        for (v in newVariants) {
                            s.reset()
                            s.bindText(1, v.id)
                            s.bindText(2, v.nodeId)
                            s.bindText(3, v.conversationId)
                            s.bindLong(4, v.variantIndex.toLong())
                            s.bindText(5, v.role)
                            s.bindText(6, v.partsJson)
                            s.bindText(7, v.plainText)
                            s.bindText(8, v.status)
                            if (v.modelSnapshotJson != null) s.bindText(9, v.modelSnapshotJson) else s.bindNull(9)
                            if (v.usageJson != null) s.bindText(10, v.usageJson) else s.bindNull(10)
                            if (v.wireTraceJson != null) s.bindText(11, v.wireTraceJson) else s.bindNull(11)
                            s.bindLong(12, if (v.isContextCheckpoint) 1L else 0L)
                            s.bindLong(13, v.createdAt)
                            if (v.finishedAt != null) s.bindLong(14, v.finishedAt) else s.bindNull(14)
                            s.step()
                        }
                    }
                }
            }
        }
    }

    suspend fun copyConversationToAssistant(
        sourceConversationId: String,
        targetAssistantId: String,
        keepPromptOverride: Boolean = true
    ): ClonedConversationResult? = withContext(Dispatchers.IO) {
        val source = db.conversationDao().getById(sourceConversationId) ?: return@withContext null
        val allNodes = db.messageDao().getNodesWithVariants(sourceConversationId)
            .sortedBy { it.node.nodeIndex }
        val now = System.currentTimeMillis()
        val newConvId = UUID.randomUUID().toString()
        val copyTitle = if (source.title.endsWith(" (副本)")) source.title else "${source.title.take(24)} (副本)"
        val newConv = source.copy(
            id = newConvId,
            title = copyTitle,
            assistantId = targetAssistantId,
            systemPrompt = if (keepPromptOverride) source.systemPrompt else "",
            promptOverrideJson = if (keepPromptOverride) source.promptOverrideJson else "{}",
            isPinned = false,
            sourceApp = null,
            externalId = null,
            contentHash = null,
            createdAt = now,
            updatedAt = now
        )
        val newNodes = ArrayList<MessageNodeEntity>(allNodes.size)
        val newVariants = ArrayList<MessageVariantEntity>(allNodes.size * 2)
        allNodes.forEachIndexed { idx, nw ->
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
                    conversationId = newConvId,
                    // Avoid duplicating huge historical requestBody logs across copies
                    wireTraceJson = null
                )
            }
        }
        writeClonedConversationAtomic(newConv, newNodes, newVariants)
        ClonedConversationResult(newConv, newVariants)
    }

    suspend fun branchConversationFromNodeFast(
        sourceConversationId: String,
        targetNodeId: String
    ): ClonedConversationResult? = withContext(Dispatchers.IO) {
        val source = db.conversationDao().getById(sourceConversationId) ?: return@withContext null
        val allNodes = db.messageDao().getNodesWithVariants(sourceConversationId)
            .sortedBy { it.node.nodeIndex }
        val cutoffPos = allNodes.indexOfFirst { it.node.id == targetNodeId }
        if (cutoffPos < 0) return@withContext null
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

        val newNodes = ArrayList<MessageNodeEntity>(slice.size)
        val newVariants = ArrayList<MessageVariantEntity>(slice.size * 2)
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
                    conversationId = newConvId,
                    // Historical wire traces stay intact in the source conversation; omitting them here
                    // prevents 20-50MB DB bloat and makes branching near-instant.
                    wireTraceJson = null
                )
            }
        }
        writeClonedConversationAtomic(newConv, newNodes, newVariants)
        ClonedConversationResult(newConv, newVariants)
    }

    suspend fun branchConversationFromNode(
        sourceConversationId: String,
        targetNodeId: String
    ): ConversationEntity? {
        val res = branchConversationFromNodeFast(sourceConversationId, targetNodeId) ?: return null
        indexNewConversationAsync(res)
        return res.conversation
    }

    /**
     * Forks the conversation up to [targetNodeId] (inclusive), replaces that user node's
     * text with [newText] (preserving attachments), and leaves the original conversation intact.
     */
    suspend fun branchConversationAndEditUserFast(
        sourceConversationId: String,
        targetNodeId: String,
        newText: String
    ): ClonedConversationResult? = withContext(Dispatchers.IO) {
        val source = db.conversationDao().getById(sourceConversationId) ?: return@withContext null
        val allNodes = db.messageDao().getNodesWithVariants(sourceConversationId)
            .sortedBy { it.node.nodeIndex }
        val cutoffPos = allNodes.indexOfFirst { it.node.id == targetNodeId }
        if (cutoffPos < 0) return@withContext null
        val slice = allNodes.subList(0, cutoffPos + 1)

        val now = System.currentTimeMillis()
        val newConvId = UUID.randomUUID().toString()
        val branchTitle = "${source.title.removeSuffix(" (分支)").take(20)} (分支)"
        val newConv = source.copy(
            id = newConvId,
            title = branchTitle,
            isPinned = false,
            preview = newText.replace('\n', ' ').take(100),
            sourceApp = null,
            externalId = null,
            contentHash = null,
            createdAt = now,
            updatedAt = now
        )

        val newNodes = ArrayList<MessageNodeEntity>(slice.size)
        val newVariants = ArrayList<MessageVariantEntity>(slice.size * 2)
        slice.forEachIndexed { idx, nw ->
            val newNodeId = UUID.randomUUID().toString()
            val isTarget = nw.node.id == targetNodeId
            newNodes += nw.node.copy(
                id = newNodeId,
                conversationId = newConvId,
                nodeIndex = idx,
                selectedVariantIndex = if (isTarget) 0 else nw.node.selectedVariantIndex
            )
            nw.variants.sortedBy { it.variantIndex }.forEach { v ->
                if (isTarget && v.variantIndex == nw.node.selectedVariantIndex) {
                    val preserved = decodeParts(v.partsJson).filterNot { it is MessagePart.Text }
                    val updatedParts = if (newText.isNotEmpty()) preserved + MessagePart.Text(newText) else preserved
                    newVariants += v.copy(
                        id = UUID.randomUUID().toString(),
                        nodeId = newNodeId,
                        conversationId = newConvId,
                        variantIndex = 0,
                        partsJson = encodeParts(updatedParts),
                        plainText = newText.ifBlank {
                            preserved.filterIsInstance<MessagePart.Attachment>().joinToString(" ") {
                                if (it.isImage) "[图片: ${it.displayName}]" else "[文件: ${it.displayName}]"
                            }
                        },
                        wireTraceJson = null,
                        finishedAt = now
                    )
                } else if (!isTarget) {
                    newVariants += v.copy(
                        id = UUID.randomUUID().toString(),
                        nodeId = newNodeId,
                        conversationId = newConvId,
                        wireTraceJson = null
                    )
                }
            }
        }
        writeClonedConversationAtomic(newConv, newNodes, newVariants)
        ClonedConversationResult(newConv, newVariants)
    }

    suspend fun branchConversationAndEditUser(
        sourceConversationId: String,
        targetNodeId: String,
        newText: String
    ): ConversationEntity? {
        val res = branchConversationAndEditUserFast(sourceConversationId, targetNodeId, newText) ?: return null
        indexNewConversationAsync(res)
        return res.conversation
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
        // Index finalized (non-streaming) variants so streaming chunks never hammer FTS5
        if (variant.status != VariantStatus.STREAMING) {
            searchIndexManager?.let { indexer ->
                val assistantId = db.conversationDao().getById(variant.conversationId)?.assistantId.orEmpty()
                indexer.upsertVariant(variant, assistantId)
            }
        }
    }

    suspend fun selectVariant(nodeId: String, variantIndex: Int) {
        db.messageDao().selectVariant(nodeId, variantIndex)
    }

    suspend fun deleteNode(nodeId: String) {
        db.messageDao().deleteNode(nodeId)
        searchIndexManager?.deleteNode(nodeId)
    }

    suspend fun deleteNodesAfter(conversationId: String, afterIndex: Int) {
        val nodeIds = db.messageDao().getNodeIdsAfter(conversationId, afterIndex)
        db.messageDao().deleteNodesAfter(conversationId, afterIndex)
        if (nodeIds.isNotEmpty()) {
            searchIndexManager?.deleteNodes(nodeIds)
        }
    }

    companion object {
        const val MARKDOWN_PROTOCOL_MODULE_ID = "module-onlychat-markdown"
        const val NETWORK_ENGINEER_MODULE_ID = "module-network-engineer"
        const val ENTITY_CONVERSATION = "conversation"
        const val ENTITY_ASSISTANT = "assistant"
        const val ENTITY_PROMPT_MODULE = "prompt_module"
        const val ENTITY_PROVIDER = "provider"
        const val ENTITY_MODEL = "model_preset"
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
