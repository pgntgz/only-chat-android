package dev.onlychat.app.ui.chat

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import dev.onlychat.app.api.ChatTurn
import dev.onlychat.app.api.FetchedModel
import dev.onlychat.app.api.LlmStreamingClient
import dev.onlychat.app.api.RequestBuilder
import dev.onlychat.app.api.StreamEvent
import dev.onlychat.app.data.db.AssistantEntity
import dev.onlychat.app.data.db.ConversationEntity
import dev.onlychat.app.data.db.ConversationSummary
import dev.onlychat.app.data.db.MessageNodeWithVariants
import dev.onlychat.app.data.db.MessageVariantEntity
import dev.onlychat.app.data.db.ModelPresetEntity
import dev.onlychat.app.data.db.PromptModuleEntity
import dev.onlychat.app.data.db.ProviderEntity
import dev.onlychat.app.data.model.ApiPolicy
import dev.onlychat.app.data.model.DEFAULT_ASSISTANT_ID
import dev.onlychat.app.data.model.MessagePart
import dev.onlychat.app.data.model.MessageRole
import dev.onlychat.app.data.model.MessageUsage
import dev.onlychat.app.data.model.ModelSnapshot
import dev.onlychat.app.data.model.PolicyMerger
import dev.onlychat.app.data.model.PromptAssembler
import dev.onlychat.app.data.model.ProviderType
import dev.onlychat.app.data.model.VariantStatus
import dev.onlychat.app.data.model.WireTrace
import dev.onlychat.app.data.repository.ChatRepository
import dev.onlychat.app.ui.markdown.MarkdownBlock
import dev.onlychat.app.ui.markdown.MarkdownParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import java.util.UUID

@Immutable
sealed interface ChatListItem {
    val stableKey: String
    val contentType: String

    @Immutable
    data class UserBubble(
        val nodeId: String,
        val variantId: String,
        val text: String
    ) : ChatListItem {
        override val stableKey = "u:$variantId"
        override val contentType = "user_bubble"
    }

    @Immutable
    data class AssistantHeader(
        val nodeId: String,
        val variantId: String,
        val modelLabel: String,
        val isStreaming: Boolean
    ) : ChatListItem {
        override val stableKey = "ah:$variantId"
        override val contentType = "assistant_header"
    }

    @Immutable
    data class ThinkingBlock(
        val nodeId: String,
        val variantId: String,
        val text: String,
        val isStreaming: Boolean
    ) : ChatListItem {
        override val stableKey = "th:$variantId"
        override val contentType = "thinking"
    }

    @Immutable
    data class MarkdownBlockItem(
        val nodeId: String,
        val variantId: String,
        val blockIndex: Int,
        val block: MarkdownBlock
    ) : ChatListItem {
        override val stableKey = "md:$variantId:$blockIndex"
        override val contentType = "md_${block::class.simpleName}"
    }

    @Immutable
    data class ErrorBlock(
        val nodeId: String,
        val variantId: String,
        val message: String
    ) : ChatListItem {
        override val stableKey = "er:$variantId"
        override val contentType = "error"
    }

    @Immutable
    data class AssistantFooter(
        val nodeId: String,
        val variantId: String,
        val plainText: String,
        val variantIndex: Int,
        val variantCount: Int,
        val status: String,
        val usageSummary: String?,
        val wireTraceJson: String?
    ) : ChatListItem {
        override val stableKey = "af:$variantId"
        override val contentType = "assistant_footer"
    }
}

@Immutable
data class StreamingSnapshot(
    val variantId: String,
    val reasoning: String,
    val text: String
)

@Immutable
data class ChatUiState(
    val providers: List<ProviderEntity> = emptyList(),
    val models: List<ModelPresetEntity> = emptyList(),
    val assistants: List<AssistantEntity> = emptyList(),
    val promptModules: List<PromptModuleEntity> = emptyList(),
    val selectedAssistantFilterId: String = DEFAULT_ASSISTANT_ID,
    val summaries: List<ConversationSummary> = emptyList(),
    val searchQuery: String = "",
    val searchResults: List<ConversationSummary> = emptyList(),
    val activeConversation: ConversationEntity? = null,
    val activeAssistant: AssistantEntity? = null,
    val effectiveSystemPrompt: String = "",
    val activeProvider: ProviderEntity? = null,
    val activeModel: ModelPresetEntity? = null,
    val effectivePolicy: ApiPolicy = ApiPolicy(),
    val sessionPolicyOverride: ApiPolicy = ApiPolicy(),
    val items: List<ChatListItem> = emptyList(),
    val isStreaming: Boolean = false,
    val inspectingWireTrace: WireTrace? = null,
    val statusBanner: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModel(
    private val repository: ChatRepository,
    private val llmClient: LlmStreamingClient
) : ViewModel() {

    private val activeConvId = MutableStateFlow<String?>(null)
    private val selectedAssistantFilterId = MutableStateFlow(DEFAULT_ASSISTANT_ID)
    private val streamingOverlay = MutableStateFlow<StreamingSnapshot?>(null)
    private val searchQuery = MutableStateFlow("")
    private val searchResults = MutableStateFlow<List<ConversationSummary>>(emptyList())
    private val inspectingWireTrace = MutableStateFlow<WireTrace?>(null)
    private val statusBanner = MutableStateFlow<String?>(null)

    private var activeStreamJob: Job? = null
    private val markdownCache = HashMap<Pair<String, Int>, List<MarkdownBlock>>()

    val providers: StateFlow<List<ProviderEntity>> = repository.observeProviders()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val models: StateFlow<List<ModelPresetEntity>> = repository.observeModels()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val assistants: StateFlow<List<AssistantEntity>> = repository.observeAssistants()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val promptModules: StateFlow<List<PromptModuleEntity>> = repository.observePromptModules()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val summaries: StateFlow<List<ConversationSummary>> = repository.observeConversationSummaries()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val activeConversation = activeConvId.flatMapLatest { id ->
        if (id == null) flowOf(null) else repository.observeConversation(id)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val activeNodes = activeConvId.flatMapLatest { id ->
        if (id == null) flowOf(emptyList()) else repository.observeMessages(id)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _uiState = MutableStateFlow(ChatUiState())
    val uiState: StateFlow<ChatUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.seedDefaultsIfNeeded()
        }

        // Auto-select latest conversation if none active
        viewModelScope.launch {
            summaries.collect { list ->
                if (activeConvId.value == null && list.isNotEmpty()) {
                    activeConvId.value = list.first().id
                }
            }
        }

        viewModelScope.launch {
            combine(
                combine(providers, models, summaries, activeConversation) { p, m, s, c ->
                    Tuple4(p, m, s, c)
                },
                combine(activeNodes, streamingOverlay, searchQuery, searchResults) { n, st, sq, sr ->
                    Tuple4(n, st, sq, sr)
                },
                combine(inspectingWireTrace, statusBanner) { w, b -> w to b },
                combine(assistants, promptModules, selectedAssistantFilterId) { a, pm, filterId ->
                    Triple(a, pm, filterId)
                }
            ) { left, right, extra, rolePack ->
                val (provList, modelList, sumList, conv) = left
                val (nodes, streamSnap, q, sRes) = right
                val (wire, banner) = extra
                val (assistantList, moduleList, filterId) = rolePack

                val targetAssistantId = conv?.assistantId ?: filterId
                val resolvedAssistant = assistantList.firstOrNull { it.id == targetAssistantId }
                    ?: assistantList.firstOrNull { it.isDefault }
                    ?: assistantList.firstOrNull()

                val moduleMap = moduleList.associateBy { it.id }
                val effectiveSysPrompt = PromptAssembler.resolveEffectivePrompt(
                    conversationOverride = conv?.systemPrompt.orEmpty(),
                    assistant = resolvedAssistant,
                    moduleMap = moduleMap,
                    moduleIds = resolvedAssistant?.let { repository.decodeModuleIds(it.moduleIdsJson) }.orEmpty()
                )

                val resolvedProvider = provList.firstOrNull { it.id == conv?.activeProviderId }
                    ?: provList.firstOrNull { it.id == resolvedAssistant?.defaultProviderId }
                    ?: provList.firstOrNull { it.enabled && it.apiKey.isNotBlank() }
                    ?: provList.firstOrNull()

                val resolvedModel = modelList.firstOrNull { it.id == conv?.activeModelId }
                    ?: modelList.firstOrNull { it.id == resolvedAssistant?.defaultModelId }
                    ?: modelList.firstOrNull { it.providerId == resolvedProvider?.id && it.isFavorite }
                    ?: modelList.firstOrNull { it.providerId == resolvedProvider?.id }

                val provPolicy = resolvedProvider?.let { repository.decodePolicy(it.defaultPolicyJson) } ?: ApiPolicy()
                val modelPolicy = resolvedModel?.let { repository.decodePolicy(it.defaultPolicyJson) } ?: ApiPolicy()
                val assistantPolicy = resolvedAssistant?.let { repository.decodePolicy(it.defaultPolicyJson) } ?: ApiPolicy()
                val convPolicy = conv?.let { repository.decodePolicy(it.policyOverrideJson) } ?: ApiPolicy()
                val effectivePolicy = PolicyMerger.merge(
                    PolicyMerger.merge(provPolicy, modelPolicy, assistantPolicy),
                    ApiPolicy(),
                    convPolicy
                )

                val flattened = withContext(Dispatchers.Default) {
                    buildFlattenedItems(nodes, streamSnap)
                }

                ChatUiState(
                    providers = provList,
                    models = modelList,
                    assistants = assistantList,
                    promptModules = moduleList,
                    selectedAssistantFilterId = filterId,
                    summaries = sumList,
                    searchQuery = q,
                    searchResults = sRes,
                    activeConversation = conv,
                    activeAssistant = resolvedAssistant,
                    effectiveSystemPrompt = effectiveSysPrompt,
                    activeProvider = resolvedProvider,
                    activeModel = resolvedModel,
                    effectivePolicy = effectivePolicy,
                    sessionPolicyOverride = convPolicy,
                    items = flattened,
                    isStreaming = streamSnap != null,
                    inspectingWireTrace = wire,
                    statusBanner = banner
                )
            }.collect { state ->
                _uiState.value = state
            }
        }
    }

    private fun buildFlattenedItems(
        nodes: List<MessageNodeWithVariants>,
        streamSnap: StreamingSnapshot?
    ): List<ChatListItem> {
        val items = ArrayList<ChatListItem>(nodes.size * 4)
        for (nw in nodes) {
            val sorted = nw.variants.sortedBy { it.variantIndex }
            if (sorted.isEmpty()) continue
            val selectedIdx = nw.node.selectedVariantIndex.coerceIn(0, sorted.lastIndex)
            val v = sorted[selectedIdx]

            if (v.role == MessageRole.USER) {
                items += ChatListItem.UserBubble(
                    nodeId = nw.node.id,
                    variantId = v.id,
                    text = v.plainText
                )
                continue
            }

            val isThisStreaming = streamSnap?.variantId == v.id || v.status == VariantStatus.STREAMING
            val snapshot = v.modelSnapshotJson?.let {
                runCatching { repository.json.decodeFromString<ModelSnapshot>(it) }.getOrNull()
            }
            items += ChatListItem.AssistantHeader(
                nodeId = nw.node.id,
                variantId = v.id,
                modelLabel = snapshot?.effectiveModelId ?: "Assistant",
                isStreaming = isThisStreaming
            )

            val parts = repository.decodeParts(v.partsJson)
            val reasoningText = if (streamSnap?.variantId == v.id) {
                streamSnap.reasoning
            } else {
                parts.filterIsInstance<MessagePart.Reasoning>().joinToString("") { it.text }
            }
            if (reasoningText.isNotEmpty()) {
                items += ChatListItem.ThinkingBlock(
                    nodeId = nw.node.id,
                    variantId = v.id,
                    text = reasoningText,
                    isStreaming = isThisStreaming && (streamSnap?.text.isNullOrEmpty())
                )
            }

            val bodyText = if (streamSnap?.variantId == v.id) {
                streamSnap.text
            } else {
                parts.filterIsInstance<MessagePart.Text>().joinToString("") { it.text }.ifEmpty { v.plainText }
            }

            if (bodyText.isNotEmpty()) {
                val blocks = if (isThisStreaming) {
                    MarkdownParser.parse(bodyText, isStreaming = true)
                } else {
                    val key = v.id to bodyText.hashCode()
                    markdownCache.getOrPut(key) {
                        MarkdownParser.parse(bodyText, isStreaming = false)
                    }
                }
                blocks.forEachIndexed { idx, block ->
                    items += ChatListItem.MarkdownBlockItem(
                        nodeId = nw.node.id,
                        variantId = v.id,
                        blockIndex = idx,
                        block = block
                    )
                }
            }

            val errPart = parts.filterIsInstance<MessagePart.Error>().firstOrNull()
            if (errPart != null) {
                items += ChatListItem.ErrorBlock(nw.node.id, v.id, errPart.message)
            }

            val usage = v.usageJson?.let {
                runCatching { repository.json.decodeFromString<MessageUsage>(it) }.getOrNull()
            }
            val usageStr = formatUsage(usage)
            items += ChatListItem.AssistantFooter(
                nodeId = nw.node.id,
                variantId = v.id,
                plainText = bodyText,
                variantIndex = selectedIdx,
                variantCount = sorted.size,
                status = if (isThisStreaming) VariantStatus.STREAMING else v.status,
                usageSummary = usageStr,
                wireTraceJson = v.wireTraceJson
            )
        }
        return items
    }

    private fun formatUsage(usage: MessageUsage?): String? {
        if (usage == null) return null
        val parts = mutableListOf<String>()
        usage.actualProvider?.takeIf { it.isNotBlank() }?.let { parts += it }
        usage.totalTokens?.let { parts += "$it tok" }
        usage.reasoningTokens?.takeIf { it > 0 }?.let { parts += "思考 $it" }
        usage.ttftMs?.let { parts += "首字 ${it}ms" }
        usage.totalMs?.let {
            val sec = it / 1000.0
            parts += String.format("%.1fs", sec)
        }
        return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ")
    }

    fun selectConversation(id: String) {
        if (activeConvId.value != id) {
            stopStreaming()
            activeConvId.value = id
            summaries.value.firstOrNull { it.id == id }?.let { sum ->
                selectedAssistantFilterId.value = sum.assistantId
            }
        }
    }

    fun selectAssistantFilter(assistantId: String) {
        if (selectedAssistantFilterId.value == assistantId) return
        stopStreaming()
        selectedAssistantFilterId.value = assistantId
        val nextConv = summaries.value.firstOrNull { it.assistantId == assistantId }
        activeConvId.value = nextConv?.id
    }

    fun saveAssistant(assistant: AssistantEntity) {
        viewModelScope.launch { repository.upsertAssistant(assistant) }
    }

    fun deleteAssistant(assistantId: String) {
        viewModelScope.launch {
            if (selectedAssistantFilterId.value == assistantId) {
                selectedAssistantFilterId.value = DEFAULT_ASSISTANT_ID
            }
            repository.deleteAssistantSafely(assistantId)
        }
    }

    fun savePromptModule(module: PromptModuleEntity) {
        viewModelScope.launch { repository.upsertPromptModule(module) }
    }

    fun deletePromptModule(moduleId: String) {
        viewModelScope.launch { repository.deletePromptModule(moduleId) }
    }

    fun moveConversationToAssistant(conversationId: String, assistantId: String) {
        viewModelScope.launch {
            repository.moveConversationToAssistant(conversationId, assistantId)
            val targetName = _uiState.value.assistants.firstOrNull { it.id == assistantId }?.name ?: "默认助手"
            statusBanner.value = "已移动到「$targetName」"
        }
    }

    fun newConversation() {
        viewModelScope.launch {
            stopStreaming()
            val s = _uiState.value
            val targetAssistantId = s.selectedAssistantFilterId
            val targetAssistant = s.assistants.firstOrNull { it.id == targetAssistantId }
            val conv = repository.createConversation(
                title = "新对话",
                assistantId = targetAssistantId,
                providerId = targetAssistant?.defaultProviderId ?: s.activeProvider?.id,
                modelId = targetAssistant?.defaultModelId ?: s.activeModel?.id
            )
            activeConvId.value = conv.id
        }
    }

    fun deleteConversation(id: String) {
        viewModelScope.launch {
            if (activeConvId.value == id) {
                stopStreaming()
                activeConvId.value = null
            }
            repository.deleteConversation(id)
        }
    }

    fun togglePin(id: String, pinned: Boolean) {
        viewModelScope.launch {
            repository.togglePinConversation(id, !pinned)
        }
    }

    fun onSearchQueryChange(query: String) {
        searchQuery.value = query
        viewModelScope.launch {
            searchResults.value = if (query.isBlank()) {
                emptyList()
            } else {
                repository.searchConversations(query)
            }
        }
    }

    fun selectModel(provider: ProviderEntity, model: ModelPresetEntity) {
        viewModelScope.launch {
            val conv = ensureActiveConversation(provider.id, model.id)
            repository.updateConversationActiveModel(conv.id, provider.id, model.id)
        }
    }

    fun updateSessionPolicy(policy: ApiPolicy) {
        viewModelScope.launch {
            val conv = ensureActiveConversation()
            repository.updateConversationPolicy(conv.id, policy)
        }
    }

    fun updateSystemPrompt(prompt: String) {
        viewModelScope.launch {
            val conv = ensureActiveConversation()
            repository.updateConversationSystemPrompt(conv.id, prompt)
        }
    }

    fun sendMessage(userText: String) {
        val trimmed = userText.trim()
        if (trimmed.isEmpty() || activeStreamJob?.isActive == true) return
        viewModelScope.launch {
            val conv = ensureActiveConversation()
            if (conv.title == "新对话") {
                repository.updateConversationTitle(conv.id, trimmed.replace('\n', ' ').take(24))
            }
            repository.appendUserMessage(conv.id, trimmed)
            generateAssistantReply(conv.id, existingNodeId = null)
        }
    }

    fun regenerateNode(nodeId: String) {
        if (activeStreamJob?.isActive == true) return
        val convId = activeConvId.value ?: return
        viewModelScope.launch {
            generateAssistantReply(convId, existingNodeId = nodeId)
        }
    }

    fun switchVariant(nodeId: String, newIndex: Int) {
        viewModelScope.launch {
            repository.selectVariant(nodeId, newIndex)
        }
    }

    fun deleteNode(nodeId: String) {
        viewModelScope.launch {
            repository.deleteNode(nodeId)
        }
    }

    fun stopStreaming() {
        activeStreamJob?.cancel()
        activeStreamJob = null
    }

    fun openWireInspector(wireTraceJson: String?) {
        if (wireTraceJson.isNullOrBlank()) return
        val trace = runCatching {
            repository.json.decodeFromString<WireTrace>(wireTraceJson)
        }.getOrNull()
        inspectingWireTrace.value = trace
    }

    fun closeWireInspector() {
        inspectingWireTrace.value = null
    }

    fun clearBanner() {
        statusBanner.value = null
    }

    // Provider & model management for SettingsScreen
    fun saveProvider(provider: ProviderEntity) {
        viewModelScope.launch { repository.upsertProvider(provider) }
    }

    fun deleteProvider(id: String) {
        viewModelScope.launch { repository.deleteProvider(id) }
    }

    fun saveModel(model: ModelPresetEntity) {
        viewModelScope.launch { repository.upsertModel(model) }
    }

    fun deleteModel(id: String) {
        viewModelScope.launch { repository.deleteModel(id) }
    }

    suspend fun fetchModelsForProvider(provider: ProviderEntity): Result<List<FetchedModel>> {
        return llmClient.fetchModels(provider)
    }

    fun importFetchedModels(providerId: String, fetched: List<FetchedModel>) {
        viewModelScope.launch {
            val presets = fetched.map { m ->
                ModelPresetEntity(
                    id = "model-${providerId}-${m.id.hashCode()}",
                    providerId = providerId,
                    baseModelId = m.id,
                    displayName = m.displayName,
                    contextLength = m.contextLength
                )
            }
            repository.upsertModels(presets)
            statusBanner.value = "已导入 ${presets.size} 个模型"
        }
    }

    private suspend fun ensureActiveConversation(
        providerId: String? = null,
        modelId: String? = null
    ): ConversationEntity {
        val current = activeConvId.value?.let { repository.getConversation(it) }
        if (current != null) return current
        val s = _uiState.value
        val targetAssistantId = s.selectedAssistantFilterId
        val targetAssistant = s.assistants.firstOrNull { it.id == targetAssistantId }
        val created = repository.createConversation(
            assistantId = targetAssistantId,
            providerId = providerId ?: targetAssistant?.defaultProviderId ?: s.activeProvider?.id,
            modelId = modelId ?: targetAssistant?.defaultModelId ?: s.activeModel?.id
        )
        activeConvId.value = created.id
        return created
    }

    private suspend fun generateAssistantReply(conversationId: String, existingNodeId: String?) {
        val s = _uiState.value
        val provider = s.activeProvider ?: run {
            statusBanner.value = "请先在设置中添加并配置服务商"
            return
        }
        val model = s.activeModel ?: run {
            statusBanner.value = "请先为 ${provider.name} 添加至少一个模型"
            return
        }
        val providerType = runCatching { ProviderType.valueOf(provider.type) }
            .getOrDefault(ProviderType.OPENAI_COMPAT)

        if (provider.apiKey.isBlank()) {
            statusBanner.value = "请先在设置中填写 ${provider.name} 的 API Key"
            return
        }

        val conv = repository.getConversation(conversationId) ?: return
        val allNodes = repository.getMessages(conversationId).sortedBy { it.node.nodeIndex }
        val cutoffIndex = if (existingNodeId != null) {
            allNodes.firstOrNull { it.node.id == existingNodeId }?.node?.nodeIndex ?: Int.MAX_VALUE
        } else {
            Int.MAX_VALUE
        }

        val turns = allNodes
            .filter { it.node.nodeIndex < cutoffIndex }
            .mapNotNull { nw ->
                val sorted = nw.variants.sortedBy { it.variantIndex }
                if (sorted.isEmpty()) return@mapNotNull null
                val v = sorted[nw.node.selectedVariantIndex.coerceIn(0, sorted.lastIndex)]
                if (v.status == VariantStatus.ERROR && v.plainText.isBlank()) return@mapNotNull null
                ChatTurn(role = v.role, parts = repository.decodeParts(v.partsJson))
            }

        val assistant = repository.getAssistant(conv.assistantId)
        val moduleMap = repository.getAllPromptModules().associateBy { it.id }
        val effectivePrompt = PromptAssembler.resolveEffectivePrompt(
            conversationOverride = conv.systemPrompt,
            assistant = assistant,
            moduleMap = moduleMap,
            moduleIds = assistant?.let { repository.decodeModuleIds(it.moduleIdsJson) }.orEmpty()
        )

        val built = RequestBuilder.buildRequest(
            providerType = providerType,
            baseUrl = provider.baseUrl,
            apiKey = provider.apiKey,
            baseModelId = model.baseModelId,
            systemPrompt = effectivePrompt,
            turns = turns,
            policy = s.effectivePolicy
        )

        val snapshot = ModelSnapshot(
            providerType = providerType,
            providerName = provider.name,
            baseModelId = model.baseModelId,
            effectiveModelId = built.effectiveModelId
        )

        val (_, placeholder) = repository.createAssistantPlaceholder(
            conversationId = conversationId,
            snapshot = snapshot,
            existingNodeId = existingNodeId
        )

        val startTime = System.currentTimeMillis()
        var firstTokenMs: Long? = null
        val textBuf = StringBuilder()
        val reasoningBuf = StringBuilder()
        var lastReasoningMeta: String? = null
        var lastTextMeta: String? = null
        var latestUsage: MessageUsage? = null
        var detectedProvider: String? = null
        var wireTrace: WireTrace? = null
        var errorMessage: String? = null
        var lastUiEmit = 0L

        streamingOverlay.value = StreamingSnapshot(placeholder.id, "", "")

        activeStreamJob = viewModelScope.launch {
            var finalStatus = VariantStatus.SUCCESS
            try {
                llmClient.stream(providerType, built).collect { ev ->
                    when (ev) {
                        is StreamEvent.WirePrepared -> {
                            wireTrace = ev.wireTrace
                        }
                        is StreamEvent.ReasoningDelta -> {
                            if (firstTokenMs == null) firstTokenMs = System.currentTimeMillis() - startTime
                            reasoningBuf.append(ev.text)
                            if (ev.metadataJson != null) lastReasoningMeta = ev.metadataJson
                        }
                        is StreamEvent.TextDelta -> {
                            if (firstTokenMs == null) firstTokenMs = System.currentTimeMillis() - startTime
                            textBuf.append(ev.text)
                            if (ev.metadataJson != null) lastTextMeta = ev.metadataJson
                        }
                        is StreamEvent.MetadataUpdate -> {
                            if (ev.usage != null) latestUsage = ev.usage
                            if (!ev.actualProvider.isNullOrBlank()) detectedProvider = ev.actualProvider
                        }
                        is StreamEvent.Completed -> {
                            wireTrace = wireTrace?.copy(
                                responseStatus = ev.statusCode,
                                actualProvider = detectedProvider
                            )
                        }
                        is StreamEvent.Error -> {
                            finalStatus = VariantStatus.ERROR
                            errorMessage = ev.message
                            wireTrace = wireTrace?.copy(
                                responseStatus = ev.statusCode,
                                errorMessage = ev.message,
                                actualProvider = detectedProvider
                            )
                        }
                    }

                    // Throttle UI updates to ~55ms intervals to prevent Compose thrashing
                    val now = System.currentTimeMillis()
                    if (now - lastUiEmit >= 55L || ev is StreamEvent.Completed || ev is StreamEvent.Error) {
                        lastUiEmit = now
                        streamingOverlay.value = StreamingSnapshot(
                            variantId = placeholder.id,
                            reasoning = reasoningBuf.toString(),
                            text = textBuf.toString()
                        )
                    }
                }
            } catch (_: kotlinx.coroutines.CancellationException) {
                finalStatus = VariantStatus.STOPPED
            } finally {
                val totalMs = System.currentTimeMillis() - startTime
                val parts = mutableListOf<MessagePart>()
                if (reasoningBuf.isNotEmpty() || lastReasoningMeta != null) {
                    parts += MessagePart.Reasoning(
                        text = reasoningBuf.toString(),
                        metadataJson = lastReasoningMeta
                    )
                }
                if (textBuf.isNotEmpty()) {
                    parts += MessagePart.Text(
                        text = textBuf.toString(),
                        metadataJson = lastTextMeta
                    )
                }
                if (errorMessage != null) {
                    parts += MessagePart.Error(errorMessage!!)
                }
                val finalUsage = (latestUsage ?: MessageUsage()).copy(
                    ttftMs = firstTokenMs,
                    totalMs = totalMs,
                    actualProvider = detectedProvider ?: latestUsage?.actualProvider
                )
                val updated = placeholder.copy(
                    partsJson = repository.encodeParts(parts),
                    plainText = textBuf.toString(),
                    status = finalStatus,
                    usageJson = repository.json.encodeToString(finalUsage),
                    wireTraceJson = wireTrace?.let { repository.json.encodeToString(it) },
                    finishedAt = System.currentTimeMillis()
                )
                repository.updateVariant(updated, updatePreview = true)
                streamingOverlay.value = null
                activeStreamJob = null
            }
        }
    }

    private data class Tuple4<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)

    class Factory(
        private val repository: ChatRepository,
        private val llmClient: LlmStreamingClient
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ChatViewModel(repository, llmClient) as T
        }
    }
}
