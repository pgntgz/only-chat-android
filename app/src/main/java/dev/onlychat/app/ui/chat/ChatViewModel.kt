package dev.onlychat.app.ui.chat

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import dev.onlychat.app.api.ChatTurn
import dev.onlychat.app.api.FetchedModel
import dev.onlychat.app.api.LlmStreamingClient
import dev.onlychat.app.api.RequestBuilder
import dev.onlychat.app.api.StreamEvent
import dev.onlychat.app.service.StreamKeepAliveService
import dev.onlychat.app.data.db.AssistantEntity
import dev.onlychat.app.data.db.ConversationEntity
import dev.onlychat.app.data.db.ConversationSummary
import dev.onlychat.app.data.db.MessageNodeWithVariants
import dev.onlychat.app.data.db.ModelPresetEntity
import dev.onlychat.app.data.db.PromptModuleEntity
import dev.onlychat.app.data.db.ProviderEntity
import dev.onlychat.app.data.model.ApiPolicy
import dev.onlychat.app.data.model.CitationSource
import dev.onlychat.app.data.model.ConversationPromptOverride
import dev.onlychat.app.data.model.DEFAULT_ASSISTANT_ID
import dev.onlychat.app.data.model.GeminiThinkingMode
import dev.onlychat.app.data.model.MessagePart
import dev.onlychat.app.data.model.MessageRole
import dev.onlychat.app.data.model.MessageUsage
import dev.onlychat.app.data.model.MinThinkingSpec
import dev.onlychat.app.data.model.ModelSnapshot
import dev.onlychat.app.data.model.PolicyMerger
import dev.onlychat.app.data.model.PromptAssembler
import dev.onlychat.app.data.model.ProviderType
import dev.onlychat.app.data.model.ResearchLogStep
import dev.onlychat.app.data.model.ThinkingCapabilityRegistry
import dev.onlychat.app.data.model.VariantStatus
import dev.onlychat.app.data.model.WireTrace
import dev.onlychat.app.data.prefs.AuxThinkingMode
import dev.onlychat.app.data.prefs.UiPrefs
import dev.onlychat.app.data.repository.ChatRepository
import dev.onlychat.app.data.repository.SearchQueryParser
import dev.onlychat.app.data.search.SearchIndexState
import dev.onlychat.app.data.search.SearchMatchTier
import dev.onlychat.app.data.websearch.RemoteMcpTool
import dev.onlychat.app.data.websearch.ResearchPipeline
import dev.onlychat.app.data.websearch.ResearchSettings
import dev.onlychat.app.data.websearch.WebSearchClient
import dev.onlychat.app.data.websearch.WebSearchConfig
import dev.onlychat.app.data.websearch.WebSearchEngine
import dev.onlychat.app.data.websearch.WebSearchMode
import dev.onlychat.app.ui.markdown.MarkdownBlock
import dev.onlychat.app.ui.markdown.MarkdownParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString

@Immutable
sealed interface ChatListItem {
    val stableKey: String
    val contentType: String
    val ownerNodeId: String

    @Immutable
    data class UserBubble(
        val nodeId: String,
        val variantId: String,
        val text: String,
        val attachments: List<MessagePart.Attachment> = emptyList(),
        val isBookmarked: Boolean = false
    ) : ChatListItem {
        override val stableKey = "u:$variantId"
        override val contentType = "user_bubble"
        override val ownerNodeId = nodeId
    }

    @Immutable
    data class CompactionBlock(
        val nodeId: String,
        val variantId: String,
        val text: String,
        val isStreaming: Boolean
    ) : ChatListItem {
        override val stableKey = "cp:$variantId"
        override val contentType = "compaction"
        override val ownerNodeId = nodeId
    }

    @Immutable
    data class AssistantHeader(
        val nodeId: String,
        val variantId: String,
        val modelLabel: String,
        val isStreaming: Boolean,
        val isBookmarked: Boolean = false,
        val providerType: ProviderType? = null,
        val providerName: String? = null
    ) : ChatListItem {
        override val stableKey = "ah:$variantId"
        override val contentType = "assistant_header"
        override val ownerNodeId = nodeId
    }

    @Immutable
    data class ThinkingBlock(
        val nodeId: String,
        val variantId: String,
        val text: String,
        val isStreaming: Boolean,
        val modelId: String? = null,
        val providerType: ProviderType? = null,
        val providerName: String? = null
    ) : ChatListItem {
        override val stableKey = "th:$variantId"
        override val contentType = "thinking"
        override val ownerNodeId = nodeId
    }

    @Immutable
    data class MarkdownBlockItem(
        val nodeId: String,
        val variantId: String,
        val blockIndex: Int,
        val block: MarkdownBlock,
        val isStreamingTail: Boolean = false
    ) : ChatListItem {
        override val stableKey = "md:$variantId:$blockIndex"
        override val contentType = "md_${block::class.simpleName}"
        override val ownerNodeId = nodeId
    }

    @Immutable
    data class ErrorBlock(
        val nodeId: String,
        val variantId: String,
        val message: String
    ) : ChatListItem {
        override val stableKey = "er:$variantId"
        override val contentType = "error"
        override val ownerNodeId = nodeId
    }

    @Immutable
    data class BlockedNotice(
        val nodeId: String,
        val variantId: String,
        val reasonCode: String,
        val providerLabel: String,
        val stage: String = "",
        val detail: String?,
        val categories: List<String>,
        val wireTraceJson: String?
    ) : ChatListItem {
        override val stableKey = "blk:$variantId"
        override val contentType = "blocked_notice"
        override val ownerNodeId = nodeId
    }

    @Immutable
    data class CitationsCard(
        val nodeId: String,
        val variantId: String,
        val queries: List<String>,
        val sources: List<CitationSource>,
        val engine: String
    ) : ChatListItem {
        override val stableKey = "cit:$variantId"
        override val contentType = "citations"
        override val ownerNodeId = nodeId
    }

    @Immutable
    data class ResearchLogCard(
        val nodeId: String,
        val variantId: String,
        val rounds: Int,
        val backendLabel: String,
        val steps: List<ResearchLogStep>,
        val totalSources: Int,
        val liveStatus: String? = null
    ) : ChatListItem {
        override val stableKey = "rlog:$variantId"
        override val contentType = "research_log"
        override val ownerNodeId = nodeId
    }

    @Immutable
    data class AssistantFooter(
        val nodeId: String,
        val variantId: String,
        val plainText: String,
        val variantIndex: Int,
        val variantCount: Int,
        val status: String,
        val isBookmarked: Boolean = false,
        val promptTokens: Int?,
        val completionTokens: Int?,
        val cachedTokens: Int?,
        val cacheCreationTokens: Int? = null,
        val detailedMetricsSummary: String?,
        val wireTraceJson: String?
    ) : ChatListItem {
        override val stableKey = "af:$variantId"
        override val contentType = "assistant_footer"
        override val ownerNodeId = nodeId
    }
}

@Immutable
data class StreamingSnapshot(
    val variantId: String,
    val reasoning: String,
    val text: String,
    val seq: Long = 0L,
    val researchStatus: String? = null
)

@Immutable
data class SearchUiResult(
    val summary: ConversationSummary,
    val snippet: String? = null,
    val targetNodeId: String? = null,
    val matchTier: SearchMatchTier = SearchMatchTier.EXACT,
    val isCrossMessage: Boolean = false,
    val matchedTerms: List<String> = emptyList()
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
    val searchUiResults: List<SearchUiResult> = emptyList(),
    val isSearching: Boolean = false,
    val searchError: String? = null,
    val activeConversation: ConversationEntity? = null,
    val activeAssistant: AssistantEntity? = null,
    val activeAssistantModuleIds: List<String> = emptyList(),
    val activePromptOverride: ConversationPromptOverride = ConversationPromptOverride(),
    val effectiveSystemPrompt: String = "",
    val activeProvider: ProviderEntity? = null,
    val activeModel: ModelPresetEntity? = null,
    val effectivePolicy: ApiPolicy = ApiPolicy(),
    val sessionPolicyOverride: ApiPolicy = ApiPolicy(),
    val items: List<ChatListItem> = emptyList(),
    val timelineEntries: List<TimelineEntry> = emptyList(),
    val activeContextTurnCount: Int = 0,
    val errorCount: Int = 0,
    val latestWireTraceJson: String? = null,
    val isStreaming: Boolean = false,
    val streamingVariantId: String? = null,
    val streamingSeq: Long = 0L,
    val inspectingWireTrace: WireTrace? = null,
    val statusBanner: String? = null,
    val pendingJumpNodeId: String? = null
)

private data class VariantCacheKey(
    val variantId: String,
    val partsHash: Int,
    val plainTextHash: Int,
    val status: String,
    val isBookmarked: Boolean,
    val selectedIdx: Int,
    val variantCount: Int,
    val usageHash: Int,
    val hasWireTrace: Boolean
)

@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModel(
    private val repository: ChatRepository,
    private val llmClient: LlmStreamingClient,
    private val uiPrefs: UiPrefs,
    private val appContext: Context,
    private val appScope: CoroutineScope
) : ViewModel() {

    private val activeConvId = MutableStateFlow<String?>(null)
    private val selectedAssistantFilterId = MutableStateFlow(DEFAULT_ASSISTANT_ID)
    private val streamingOverlay = MutableStateFlow<StreamingSnapshot?>(null)
    private val searchQuery = MutableStateFlow("")
    private val searchResults = MutableStateFlow<List<ConversationSummary>>(emptyList())
    private val searchUiResults = MutableStateFlow<List<SearchUiResult>>(emptyList())
    private val isSearching = MutableStateFlow(false)
    private val searchError = MutableStateFlow<String?>(null)
    private var searchJob: Job? = null
    private val inspectingWireTrace = MutableStateFlow<WireTrace?>(null)
    private val statusBanner = MutableStateFlow<String?>(null)
    private val pendingJumpNodeId = MutableStateFlow<String?>(null)

    val searchIndexState: StateFlow<SearchIndexState> = repository.searchIndexState

    private var activeStreamJob: Job? = null
    private val isCloningConversation = java.util.concurrent.atomic.AtomicBoolean(false)
    private val webSearchClient = WebSearchClient()
    private val researchPipeline = ResearchPipeline(webSearchClient)
    private val streamSeqCounter = java.util.concurrent.atomic.AtomicLong(0L)
    private val markdownCache = android.util.LruCache<String, List<MarkdownBlock>>(256)
    private val variantItemsCache = LinkedHashMap<VariantCacheKey, List<ChatListItem>>(256, 0.75f, true)
    // Frozen prefix cache for smooth incremental streaming Markdown parsing
    private var streamingCacheVariantId: String? = null
    private var streamingFrozenCharLen: Int = 0
    private var streamingFrozenBlocks: List<MarkdownBlock> = emptyList()
    private var lastTimelineNodesRef: List<MessageNodeWithVariants>? = null
    private var cachedTimelineEntries: List<TimelineEntry> = emptyList()
    private var cachedActiveContextTurns: Int = 0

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
        StreamKeepAliveService.onStopRequested = { stopStreaming() }

        // Auto-select latest conversation if none active
        viewModelScope.launch {
            summaries.collect { list ->
                if (activeConvId.value == null && list.isNotEmpty()) {
                    activeConvId.value = list.first().id
                    selectedAssistantFilterId.value = list.first().assistantId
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
                combine(inspectingWireTrace, statusBanner, searchUiResults, isSearching) { w, b, sur, searching ->
                    Tuple4(w, b, sur, searching)
                },
                combine(assistants, promptModules, selectedAssistantFilterId, searchError) { a, pm, filterId, sErr ->
                    Tuple4(a, pm, filterId, sErr)
                }
            ) { left, right, extra, rolePack ->
                val (provList, modelList, sumList, conv) = left
                val (nodes, streamSnap, q, sRes) = right
                val (wire, banner, sUiRes, searching) = extra
                val (assistantList, moduleList, filterId, sErr) = rolePack

                val targetAssistantId = conv?.assistantId ?: filterId
                val resolvedAssistant = assistantList.firstOrNull { it.id == targetAssistantId }
                    ?: assistantList.firstOrNull { it.isDefault }
                    ?: assistantList.firstOrNull()

                val moduleMap = moduleList.associateBy { it.id }
                val assistantModuleIds = resolvedAssistant?.let { repository.decodeModuleIds(it.moduleIdsJson) }.orEmpty()
                val convPromptOverride = ConversationPromptOverride.decode(conv?.promptOverrideJson)
                val effectiveSysPrompt = PromptAssembler.resolveEffectivePrompt(
                    conversationOverride = conv?.systemPrompt.orEmpty(),
                    assistant = resolvedAssistant,
                    moduleMap = moduleMap,
                    moduleIds = assistantModuleIds,
                    promptOverride = convPromptOverride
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

                val computed = withContext(Dispatchers.Default) {
                    val flattened = buildFlattenedItems(nodes, streamSnap)
                    // Avoid rebuilding timeline & turn counts on every 40ms streaming chunk
                    if (nodes !== lastTimelineNodesRef) {
                        lastTimelineNodesRef = nodes
                        cachedTimelineEntries = buildTimelineEntries(nodes)
                        cachedActiveContextTurns = countActiveContextTurns(nodes)
                    }
                    var errCnt = 0
                    var lastWire: String? = null
                    for (item in flattened) {
                        when (item) {
                            is ChatListItem.ErrorBlock -> errCnt++
                            is ChatListItem.AssistantFooter -> if (!item.wireTraceJson.isNullOrBlank()) {
                                lastWire = item.wireTraceJson
                            }
                            else -> Unit
                        }
                    }
                    Tuple5(flattened, cachedTimelineEntries, cachedActiveContextTurns, errCnt, lastWire)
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
                    searchUiResults = sUiRes,
                    isSearching = searching,
                    searchError = sErr,
                    activeConversation = conv,
                    activeAssistant = resolvedAssistant,
                    activeAssistantModuleIds = assistantModuleIds,
                    activePromptOverride = convPromptOverride,
                    effectiveSystemPrompt = effectiveSysPrompt,
                    activeProvider = resolvedProvider,
                    activeModel = resolvedModel,
                    effectivePolicy = effectivePolicy,
                    sessionPolicyOverride = convPolicy,
                    items = computed.first,
                    timelineEntries = computed.second,
                    activeContextTurnCount = computed.third,
                    errorCount = computed.fourth,
                    latestWireTraceJson = computed.fifth,
                    isStreaming = streamSnap != null,
                    streamingVariantId = streamSnap?.variantId,
                    streamingSeq = streamSnap?.seq ?: 0L,
                    inspectingWireTrace = wire,
                    statusBanner = banner,
                    pendingJumpNodeId = pendingJumpNodeId.value
                )
            }.collect { state ->
                _uiState.value = state
            }
        }
    }

    private fun buildTimelineEntries(nodes: List<MessageNodeWithVariants>): List<TimelineEntry> {
        val entries = mutableListOf<TimelineEntry>()
        var turn = 0
        for (i in nodes.indices) {
            val nw = nodes[i]
            val sorted = nw.variants.sortedBy { it.variantIndex }
            if (sorted.isEmpty()) continue
            val v = sorted[nw.node.selectedVariantIndex.coerceIn(0, sorted.lastIndex)]
            if (v.isContextCheckpoint) {
                entries += TimelineEntry(
                    nodeId = nw.node.id,
                    turnNumber = turn,
                    isCompaction = true,
                    isBookmarked = nw.node.isBookmarked,
                    preview = v.plainText.replace('\n', ' ').take(80),
                    assistantModel = null,
                    timestamp = v.createdAt
                )
            } else if (v.role == MessageRole.USER) {
                turn++
                val nextAssistantNode = nodes.getOrNull(i + 1)
                val nextAssistantVariant = nextAssistantNode?.let { next ->
                    val nv = next.variants.sortedBy { it.variantIndex }
                        .getOrNull(next.node.selectedVariantIndex)
                    if (nv != null && nv.role == MessageRole.ASSISTANT && !nv.isContextCheckpoint) nv else null
                }
                val nextAssistantModel = nextAssistantVariant?.modelSnapshotJson?.let {
                    runCatching { repository.json.decodeFromString<ModelSnapshot>(it).effectiveModelId }.getOrNull()
                }
                val nextAssistantPreview = nextAssistantVariant?.plainText
                    ?.replace(Regex("\\s+"), " ")
                    ?.trim()
                    ?.takeIf { it.isNotBlank() }
                    ?.take(110)
                entries += TimelineEntry(
                    nodeId = nw.node.id,
                    assistantNodeId = nextAssistantNode?.takeIf { nextAssistantVariant != null }?.node?.id,
                    turnNumber = turn,
                    isCompaction = false,
                    isBookmarked = nw.node.isBookmarked || (nextAssistantNode?.node?.isBookmarked == true),
                    preview = v.plainText.replace(Regex("\\s+"), " ").trim().ifBlank { "(空消息)" }.take(110),
                    assistantPreview = nextAssistantPreview,
                    assistantModel = nextAssistantModel,
                    timestamp = v.createdAt
                )
            }
        }
        return entries
    }

    private fun countActiveContextTurns(nodes: List<MessageNodeWithVariants>): Int {
        val lastCheckpointIdx = nodes.indexOfLast { nw ->
            val sorted = nw.variants.sortedBy { it.variantIndex }
            val v = sorted.getOrNull(nw.node.selectedVariantIndex.coerceIn(0, (sorted.size - 1).coerceAtLeast(0)))
            v != null && v.isContextCheckpoint && v.plainText.isNotBlank()
        }
        val slice = if (lastCheckpointIdx >= 0) nodes.subList(lastCheckpointIdx, nodes.size) else nodes
        return slice.size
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

            if (v.isContextCheckpoint) {
                val isThisStreaming = streamSnap?.variantId == v.id
                val text = if (isThisStreaming) streamSnap!!.text else v.plainText
                items += ChatListItem.CompactionBlock(
                    nodeId = nw.node.id,
                    variantId = v.id,
                    text = text,
                    isStreaming = isThisStreaming || v.status == VariantStatus.STREAMING
                )
                continue
            }

            if (v.role == MessageRole.USER) {
                val userAttachments = if (v.partsJson.contains("\"attachment\"")) {
                    repository.decodeParts(v.partsJson).filterIsInstance<MessagePart.Attachment>()
                } else emptyList()
                items += ChatListItem.UserBubble(
                    nodeId = nw.node.id,
                    variantId = v.id,
                    text = v.plainText,
                    attachments = userAttachments,
                    isBookmarked = nw.node.isBookmarked
                )
                continue
            }

            val isThisStreaming = streamSnap?.variantId == v.id
            val effectiveStreaming = isThisStreaming || (v.status == VariantStatus.STREAMING && activeStreamJob?.isActive == true)

            if (!effectiveStreaming) {
                val cacheKey = VariantCacheKey(
                    variantId = v.id,
                    partsHash = v.partsJson.hashCode(),
                    plainTextHash = v.plainText.hashCode(),
                    status = v.status,
                    isBookmarked = nw.node.isBookmarked,
                    selectedIdx = selectedIdx,
                    variantCount = sorted.size,
                    usageHash = v.usageJson?.hashCode() ?: 0,
                    hasWireTrace = !v.wireTraceJson.isNullOrBlank()
                )
                val cached = variantItemsCache[cacheKey]
                if (cached != null) {
                    items.addAll(cached)
                    continue
                }
                val built = buildAssistantItemsForVariant(
                    nodeId = nw.node.id,
                    variant = v,
                    selectedIdx = selectedIdx,
                    variantCount = sorted.size,
                    isBookmarked = nw.node.isBookmarked,
                    isThisStreaming = false,
                    streamSnap = null
                )
                variantItemsCache[cacheKey] = built
                if (variantItemsCache.size > 400) {
                    val iter = variantItemsCache.entries.iterator()
                    if (iter.hasNext()) {
                        iter.next()
                        iter.remove()
                    }
                }
                items.addAll(built)
            } else {
                items.addAll(
                    buildAssistantItemsForVariant(
                        nodeId = nw.node.id,
                        variant = v,
                        selectedIdx = selectedIdx,
                        variantCount = sorted.size,
                        isBookmarked = nw.node.isBookmarked,
                        isThisStreaming = true,
                        streamSnap = if (isThisStreaming) streamSnap else null
                    )
                )
            }
        }
        return items
    }

    private fun buildAssistantItemsForVariant(
        nodeId: String,
        variant: dev.onlychat.app.data.db.MessageVariantEntity,
        selectedIdx: Int,
        variantCount: Int,
        isBookmarked: Boolean,
        isThisStreaming: Boolean,
        streamSnap: StreamingSnapshot?
    ): List<ChatListItem> {
        val out = ArrayList<ChatListItem>(6)
        val snapshot = variant.modelSnapshotJson?.let {
            runCatching { repository.json.decodeFromString<ModelSnapshot>(it) }.getOrNull()
        }
        out += ChatListItem.AssistantHeader(
            nodeId = nodeId,
            variantId = variant.id,
            modelLabel = snapshot?.effectiveModelId ?: "Assistant",
            isStreaming = isThisStreaming,
            isBookmarked = isBookmarked,
            providerType = snapshot?.providerType,
            providerName = snapshot?.providerName
        )

        val parts = if (isThisStreaming && streamSnap != null) {
            emptyList()
        } else {
            repository.decodeParts(variant.partsJson)
        }
        val liveResearch = streamSnap?.researchStatus?.takeIf { it.isNotBlank() }
        if (liveResearch != null) {
            out += ChatListItem.ResearchLogCard(
                nodeId = nodeId,
                variantId = variant.id,
                rounds = 0,
                backendLabel = "",
                steps = emptyList(),
                totalSources = 0,
                liveStatus = liveResearch
            )
        } else {
            val rLog = parts.filterIsInstance<MessagePart.ResearchLog>().firstOrNull()
            if (rLog != null && (rLog.steps.isNotEmpty() || rLog.totalSources > 0)) {
                out += ChatListItem.ResearchLogCard(
                    nodeId = nodeId,
                    variantId = variant.id,
                    rounds = rLog.rounds,
                    backendLabel = rLog.backendLabel,
                    steps = rLog.steps,
                    totalSources = rLog.totalSources,
                    liveStatus = null
                )
            }
        }
        val reasoningText = if (streamSnap != null) {
            streamSnap.reasoning
        } else {
            parts.filterIsInstance<MessagePart.Reasoning>().joinToString("") { it.text }
        }
        if (reasoningText.isNotEmpty()) {
            out += ChatListItem.ThinkingBlock(
                nodeId = nodeId,
                variantId = variant.id,
                text = reasoningText,
                isStreaming = isThisStreaming && (streamSnap?.text.isNullOrEmpty()),
                modelId = snapshot?.baseModelId ?: snapshot?.effectiveModelId,
                providerType = snapshot?.providerType,
                providerName = snapshot?.providerName
            )
        }

        val bodyText = if (streamSnap != null) {
            streamSnap.text
        } else {
            parts.filterIsInstance<MessagePart.Text>().joinToString("") { it.text }.ifEmpty { variant.plainText }
        }

        if (bodyText.isNotEmpty()) {
            val blocks = if (isThisStreaming) {
                parseStreamingMarkdownIncremental(variant.id, bodyText)
            } else {
                val key = "${variant.id}:${bodyText.length}:${bodyText.hashCode()}"
                markdownCache.get(key) ?: MarkdownParser.parse(bodyText, isStreaming = false).also {
                    markdownCache.put(key, it)
                }
            }
            blocks.forEachIndexed { idx, block ->
                out += ChatListItem.MarkdownBlockItem(
                    nodeId = nodeId,
                    variantId = variant.id,
                    blockIndex = idx,
                    block = block,
                    isStreamingTail = isThisStreaming && idx == blocks.lastIndex
                )
            }
        }

        val errPart = parts.filterIsInstance<MessagePart.Error>().firstOrNull()
        if (errPart != null) {
            out += ChatListItem.ErrorBlock(nodeId, variant.id, errPart.message)
        }

        val blockedPart = parts.filterIsInstance<MessagePart.Blocked>().firstOrNull()
        if (blockedPart != null) {
            out += ChatListItem.BlockedNotice(
                nodeId = nodeId,
                variantId = variant.id,
                reasonCode = blockedPart.reasonCode,
                providerLabel = blockedPart.providerLabel,
                stage = blockedPart.stage,
                detail = blockedPart.detail,
                categories = blockedPart.categories,
                wireTraceJson = variant.wireTraceJson
            )
        }

        val citationsPart = parts.filterIsInstance<MessagePart.Citations>().firstOrNull()
        if (citationsPart != null && (citationsPart.sources.isNotEmpty() || citationsPart.queries.isNotEmpty())) {
            out += ChatListItem.CitationsCard(
                nodeId = nodeId,
                variantId = variant.id,
                queries = citationsPart.queries,
                sources = citationsPart.sources,
                engine = citationsPart.engine
            )
        }

        val usage = variant.usageJson?.let {
            runCatching { repository.json.decodeFromString<MessageUsage>(it) }.getOrNull()
        }
        out += ChatListItem.AssistantFooter(
            nodeId = nodeId,
            variantId = variant.id,
            plainText = bodyText,
            variantIndex = selectedIdx,
            variantCount = variantCount,
            status = if (isThisStreaming) VariantStatus.STREAMING else variant.status,
            isBookmarked = isBookmarked,
            promptTokens = usage?.promptTokens,
            completionTokens = usage?.completionTokens,
            cachedTokens = usage?.cachedTokens,
            cacheCreationTokens = usage?.cacheCreationTokens,
            detailedMetricsSummary = formatDetailedMetrics(usage),
            wireTraceJson = variant.wireTraceJson
        )
        return out
    }

    /**
     * Incrementally parses streaming Markdown by freezing completed prefix blocks separated
     * by a blank line outside fenced code blocks and `<details>` blocks.
     * Prevents re-parsing 3,000+ chars on every 32ms frame and keeps earlier block references
     * stable so Compose skips recomposing them (silky scrolling & zero anchor jitter).
     */
    private fun parseStreamingMarkdownIncremental(variantId: String, bodyText: String): List<MarkdownBlock> {
        if (streamingCacheVariantId != variantId || bodyText.length < streamingFrozenCharLen) {
            streamingCacheVariantId = variantId
            streamingFrozenCharLen = 0
            streamingFrozenBlocks = emptyList()
        }
        val safeSplit = findSafeStreamingSplit(bodyText, streamingFrozenCharLen)
        if (safeSplit > streamingFrozenCharLen) {
            val newlyClosedChunk = bodyText.substring(streamingFrozenCharLen, safeSplit)
            val closedBlocks = MarkdownParser.parse(newlyClosedChunk, isStreaming = false)
            if (closedBlocks.isNotEmpty()) {
                streamingFrozenBlocks = streamingFrozenBlocks + closedBlocks
                streamingFrozenCharLen = safeSplit
            }
        }
        val tail = bodyText.substring(streamingFrozenCharLen)
        val tailBlocks = if (tail.isNotEmpty()) {
            MarkdownParser.parse(tail, isStreaming = true)
        } else {
            emptyList()
        }
        return if (streamingFrozenBlocks.isEmpty()) tailBlocks else streamingFrozenBlocks + tailBlocks
    }

    private fun findSafeStreamingSplit(text: String, fromIndex: Int): Int {
        // Only freeze when we are well past the last blank line and not inside code/details/quote/table
        var inFence = false
        var fenceChar = '`'
        var fenceLen = 0
        var inMathBlock = false
        var detailsDepth = 0
        var lastSafe = fromIndex
        var idx = 0
        val len = text.length
        while (idx < len) {
            val nl = text.indexOf('\n', idx)
            val lineEnd = if (nl >= 0) nl else len
            val line = text.substring(idx, lineEnd)
            val trim = line.trimStart()
            if (!inFence) {
                val marker = when {
                    trim.startsWith("```") -> '`'
                    trim.startsWith("~~~") -> '~'
                    else -> null
                }
                if (marker != null) {
                    val count = trim.takeWhile { it == marker }.length
                    if (count >= 3) {
                        inFence = true
                        fenceChar = marker
                        fenceLen = count
                    }
                } else {
                    val fullTrim = trim.trim()
                    if (fullTrim == "$$" || (fullTrim.startsWith("$$") && !fullTrim.endsWith("$$"))) {
                        inMathBlock = !inMathBlock
                    } else if (!inMathBlock && fullTrim.startsWith("\\[") && !fullTrim.endsWith("\\]")) {
                        inMathBlock = true
                    } else if (inMathBlock && fullTrim.endsWith("\\]")) {
                        inMathBlock = false
                    }
                    if (!inMathBlock) {
                        if (trim.startsWith("<details", ignoreCase = true)) detailsDepth++
                        else if (trim.startsWith("</details", ignoreCase = true) && detailsDepth > 0) detailsDepth--
                    }
                }
            } else {
                val count = trim.takeWhile { it == fenceChar }.length
                if (count >= fenceLen && trim.drop(count).isBlank()) {
                    inFence = false
                }
            }

            if (!inFence && !inMathBlock && detailsDepth == 0 && nl >= 0 && line.isBlank() && nl + 1 > fromIndex) {
                // Peek next line: avoid splitting inside consecutive blockquote/callout or table
                val nextStart = nl + 1
                if (nextStart < len) {
                    val nextChar = text[nextStart]
                    if (nextChar != '>' && nextChar != '|' && nextChar != ' ' && nextChar != '\t') {
                        lastSafe = nextStart
                    }
                }
            }
            if (nl < 0) break
            idx = nl + 1
        }
        return lastSafe
    }

    private fun finalizeStreamingMarkdownIntoCache(variantId: String, bodyText: String) {
        if (bodyText.isEmpty()) return
        val key = "$variantId:${bodyText.length}:${bodyText.hashCode()}"
        if (markdownCache.get(key) != null) return
        val blocks = if (streamingCacheVariantId == variantId && bodyText.length >= streamingFrozenCharLen) {
            val tail = bodyText.substring(streamingFrozenCharLen)
            val tailBlocks = if (tail.isNotEmpty()) {
                MarkdownParser.parse(tail, isStreaming = false)
            } else {
                emptyList()
            }
            if (streamingFrozenBlocks.isEmpty()) tailBlocks else streamingFrozenBlocks + tailBlocks
        } else {
            MarkdownParser.parse(bodyText, isStreaming = false)
        }
        markdownCache.put(key, blocks)
    }

    private fun clearStreamingMarkdownCache() {
        streamingCacheVariantId = null
        streamingFrozenCharLen = 0
        streamingFrozenBlocks = emptyList()
    }

    private fun resolveAbnormalBlockReason(
        blockReason: String?,
        finishReason: String?,
        isEmptyOutput: Boolean,
        wasCancelled: Boolean
    ): String? {
        if (wasCancelled) return null
        if (!blockReason.isNullOrBlank()) return blockReason.uppercase()
        val normFinish = finishReason?.trim()?.uppercase()
        if (normFinish != null && normFinish !in setOf("STOP", "END_TURN", "COMPLETE", "FINISH_REASON_UNSPECIFIED")) {
            return normFinish
        }
        if (isEmptyOutput) return "EMPTY_RESPONSE"
        return null
    }

    private fun formatDetailedMetrics(usage: MessageUsage?): String? {
        if (usage == null) return null
        val parts = mutableListOf<String>()
        usage.actualProvider?.takeIf { it.isNotBlank() }?.let { parts += it }
        val cached = usage.cachedTokens ?: 0
        if (cached > 0) {
            val prompt = usage.promptTokens ?: 0
            val pct = if (prompt > 0) " (${((cached * 100L) / prompt).toInt().coerceIn(1, 100)}%)" else ""
            parts += "缓存读 $cached$pct"
        }
        usage.cacheCreationTokens?.takeIf { it > 0 }?.let { parts += "缓存写 $it" }
        usage.reasoningTokens?.takeIf { it > 0 }?.let { parts += "思考 $it" }
        usage.ttftMs?.let { parts += "首字 ${it}ms" }
        usage.totalMs?.let { parts += String.format("%.1fs", it / 1000.0) }
        return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ")
    }

    fun selectConversation(id: String, targetNodeId: String? = null) {
        pendingJumpNodeId.value = targetNodeId
        if (activeConvId.value != id) {
            stopStreaming()
            activeConvId.value = id
            summaries.value.firstOrNull { it.id == id }?.let { sum ->
                selectedAssistantFilterId.value = sum.assistantId
            }
        } else if (targetNodeId != null) {
            // Re-emit uiState so ChatScreen triggers the jump even within the same conversation
            _uiState.value = _uiState.value.copy(pendingJumpNodeId = targetNodeId)
        }
    }

    fun consumePendingJumpNode() {
        pendingJumpNodeId.value = null
        if (_uiState.value.pendingJumpNodeId != null) {
            _uiState.value = _uiState.value.copy(pendingJumpNodeId = null)
        }
    }

    fun rebuildSearchIndex(onComplete: ((Result<Int>) -> Unit)? = null) {
        viewModelScope.launch {
            val res = repository.rebuildSearchIndex()
            onComplete?.invoke(res)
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

    fun mergeAssistants(sourceAssistantId: String, targetAssistantId: String) {
        viewModelScope.launch {
            if (sourceAssistantId == targetAssistantId) return@launch
            if (selectedAssistantFilterId.value == sourceAssistantId) {
                selectedAssistantFilterId.value = targetAssistantId
            }
            repository.mergeAssistantInto(sourceAssistantId, targetAssistantId)
            statusBanner.value = "已合并角色并迁移对话"
        }
    }

    fun mergeDuplicateAssistantsByName() {
        viewModelScope.launch {
            val all = repository.getAllAssistants()
            val groups = all
                .filter { it.name.trim().isNotBlank() }
                .groupBy { it.name.trim().lowercase() }
                .filter { (_, list) -> list.size > 1 }
            if (groups.isEmpty()) {
                statusBanner.value = "没有发现同名重复角色"
                return@launch
            }
            var mergedCount = 0
            groups.values.forEach { duplicates ->
                val sorted = duplicates.sortedWith(
                    compareByDescending<AssistantEntity> { it.isDefault }
                        .thenByDescending { it.corePrompt.length }
                        .thenBy { it.createdAt }
                )
                val target = sorted.first()
                sorted.drop(1).forEach { src ->
                    if (selectedAssistantFilterId.value == src.id) {
                        selectedAssistantFilterId.value = target.id
                    }
                    repository.mergeAssistantInto(src.id, target.id)
                    mergedCount++
                }
            }
            statusBanner.value = "已自动合并 $mergedCount 个重复角色"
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
            if (activeConvId.value == conversationId) {
                selectedAssistantFilterId.value = assistantId
            }
            val targetName = _uiState.value.assistants.firstOrNull { it.id == assistantId }?.name ?: "默认助手"
            statusBanner.value = "已移动到「$targetName」"
        }
    }

    fun copyConversationToAssistant(
        conversationId: String,
        targetAssistantId: String,
        keepPromptOverride: Boolean = false
    ) {
        if (!isCloningConversation.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                val res = repository.copyConversationToAssistant(
                    sourceConversationId = conversationId,
                    targetAssistantId = targetAssistantId,
                    keepPromptOverride = keepPromptOverride
                ) ?: return@launch
                selectedAssistantFilterId.value = targetAssistantId
                activeConvId.value = res.conversation.id
                val targetName = _uiState.value.assistants.firstOrNull { it.id == targetAssistantId }?.name ?: "默认助手"
                statusBanner.value = "已复制到「$targetName」并切换至副本"
                appScope.launch { repository.indexNewConversationAsync(res) }
            } finally {
                isCloningConversation.set(false)
            }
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
                modelId = targetAssistant?.defaultModelId ?: s.activeModel?.id,
                isResearchMode = false
            )
            activeConvId.value = conv.id
        }
    }

    fun newResearchConversation() {
        viewModelScope.launch {
            stopStreaming()
            val s = _uiState.value
            val targetAssistantId = s.selectedAssistantFilterId
            val targetAssistant = s.assistants.firstOrNull { it.id == targetAssistantId }
            val conv = repository.createConversation(
                title = "新研究",
                assistantId = targetAssistantId,
                providerId = targetAssistant?.defaultProviderId ?: s.activeProvider?.id,
                modelId = targetAssistant?.defaultModelId ?: s.activeModel?.id,
                isResearchMode = true
            )
            activeConvId.value = conv.id
            statusBanner.value = "已进入隔离的深度研究模式"
        }
    }

    fun toggleActiveConversationResearchMode() {
        viewModelScope.launch {
            val conv = ensureActiveConversation()
            val next = !conv.isResearchMode
            repository.updateConversationResearchMode(conv.id, next)
            statusBanner.value = if (next) "已为本对话开启深度研究模式" else "已切回普通对话模式"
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
        onSearch(query, assistantId = null)
    }

    fun onSearch(query: String, assistantId: String? = null) {
        val cleaned = query.trim()
        searchQuery.value = cleaned
        searchJob?.cancel()
        searchError.value = null
        if (cleaned.isEmpty()) {
            searchResults.value = emptyList()
            searchUiResults.value = emptyList()
            isSearching.value = false
            return
        }
        isSearching.value = true
        searchJob = viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                repository.searchConversationsFts(cleaned, assistantId)
            }
            if (searchQuery.value != cleaned) return@launch
            result.onSuccess { hits ->
                val uiList = hits.map { hit ->
                    val terms = hit.matchedTerms.ifEmpty { SearchQueryParser.tokenize(cleaned) }
                    val snippet = hit.snippet?.let { SearchQueryParser.buildCenteredSnippet(it, terms) }
                    SearchUiResult(
                        summary = hit.summary,
                        snippet = snippet,
                        targetNodeId = hit.targetNodeId,
                        matchTier = hit.matchTier,
                        isCrossMessage = hit.isCrossMessage,
                        matchedTerms = terms
                    )
                }
                searchResults.value = uiList.map { it.summary }
                searchUiResults.value = uiList
                searchError.value = null
            }.onFailure { err ->
                searchResults.value = emptyList()
                searchUiResults.value = emptyList()
                searchError.value = err.message ?: "搜索失败"
            }
            isSearching.value = false
        }
    }

    fun renameConversation(id: String, newTitle: String) {
        val cleaned = newTitle.trim()
        if (cleaned.isEmpty()) return
        viewModelScope.launch {
            repository.updateConversationTitle(id, cleaned)
        }
    }

    fun regenerateConversationTitle(conversationId: String) {
        viewModelScope.launch {
            val nodes = repository.getMessages(conversationId)
            val userText = nodes.firstNotNullOfOrNull { nw ->
                nw.variants.firstOrNull { it.role == MessageRole.USER && it.plainText.isNotBlank() }?.plainText
            }.orEmpty()
            val assistantText = nodes.firstNotNullOfOrNull { nw ->
                nw.variants.firstOrNull { it.role == MessageRole.ASSISTANT && it.plainText.isNotBlank() }?.plainText
            }.orEmpty()
            if (userText.isBlank() && assistantText.isBlank()) {
                statusBanner.value = "对话内容为空，无法生成标题"
                return@launch
            }
            statusBanner.value = "正在生成标题…"
            generateTitleForContent(userText, assistantText)
                .onSuccess { generated ->
                    repository.updateConversationTitle(conversationId, generated)
                    statusBanner.value = "已更新标题：$generated"
                }
                .onFailure { err ->
                    statusBanner.value = "生成标题失败：${err.message ?: "未知错误"}"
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

    fun updatePromptConfig(legacyPrompt: String, override: ConversationPromptOverride) {
        viewModelScope.launch {
            val conv = ensureActiveConversation()
            repository.updateConversationPromptConfig(conv.id, legacyPrompt, override)
        }
    }

    fun sendMessage(userText: String, attachments: List<MessagePart.Attachment> = emptyList()) {
        val trimmed = userText.trim()
        if ((trimmed.isEmpty() && attachments.isEmpty()) || activeStreamJob?.isActive == true) return
        viewModelScope.launch {
            val conv = ensureActiveConversation()
            val isFirstTitle = conv.title == "新对话" || conv.title == "新研究"
            val initialSnippet = trimmed.ifBlank {
                attachments.firstOrNull()?.displayName ?: "附件对话"
            }.replace('\n', ' ').take(24)
            if (isFirstTitle) {
                repository.updateConversationTitle(conv.id, initialSnippet)
            }
            repository.appendUserMessage(conv.id, trimmed, attachments)
            generateAssistantReply(
                conversationId = conv.id,
                existingNodeId = null,
                autoTitlePlaceholder = if (isFirstTitle) initialSnippet else null
            )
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

    fun editMessageText(variantId: String, newText: String) {
        viewModelScope.launch {
            repository.updateVariantText(variantId, newText)
            statusBanner.value = "已保存消息修改"
        }
    }

    fun editUserMessageAndResend(nodeId: String, variantId: String, newText: String) {
        if (activeStreamJob?.isActive == true) return
        val convId = activeConvId.value ?: return
        viewModelScope.launch {
            val node = repository.getNode(nodeId) ?: return@launch
            repository.updateVariantText(variantId, newText)
            repository.deleteNodesAfter(convId, node.nodeIndex)
            generateAssistantReply(convId, existingNodeId = null)
        }
    }

    fun branchAndEditUserMessageAndResend(nodeId: String, newText: String) {
        if (activeStreamJob?.isActive == true) return
        if (!isCloningConversation.compareAndSet(false, true)) return
        val convId = activeConvId.value ?: run {
            isCloningConversation.set(false)
            return
        }
        viewModelScope.launch {
            try {
                val res = repository.branchConversationAndEditUserFast(convId, nodeId, newText) ?: return@launch
                activeConvId.value = res.conversation.id
                statusBanner.value = "已在新分支「${res.conversation.title}」重发"
                appScope.launch { repository.indexNewConversationAsync(res) }
                generateAssistantReply(res.conversation.id, existingNodeId = null)
            } finally {
                isCloningConversation.set(false)
            }
        }
    }

    fun toggleBookmark(nodeId: String, currentBookmarked: Boolean) {
        viewModelScope.launch {
            repository.setNodeBookmarked(nodeId, !currentBookmarked)
        }
    }

    fun branchFromNode(nodeId: String) {
        if (activeStreamJob?.isActive == true) return
        if (!isCloningConversation.compareAndSet(false, true)) return
        val convId = activeConvId.value ?: run {
            isCloningConversation.set(false)
            return
        }
        viewModelScope.launch {
            try {
                val res = repository.branchConversationFromNodeFast(convId, nodeId)
                if (res != null) {
                    activeConvId.value = res.conversation.id
                    statusBanner.value = "已创建分支「${res.conversation.title}」"
                    appScope.launch { repository.indexNewConversationAsync(res) }
                }
            } finally {
                isCloningConversation.set(false)
            }
        }
    }

    fun editCompaction(variantId: String, newText: String) {
        viewModelScope.launch {
            repository.updateCompactionText(variantId, newText)
            statusBanner.value = "已更新上下文压缩摘要"
        }
    }

    fun compactContext(
        customPrompt: String,
        saveAsDefault: Boolean,
        verbosity: CompactionVerbosity,
        providerId: String?,
        modelId: String?
    ) {
        if (activeStreamJob?.isActive == true) return
        val convId = activeConvId.value ?: return
        if (saveAsDefault && customPrompt.isNotBlank()) {
            uiPrefs.setCompactPrompt(customPrompt)
        }
        val fullInstruction = buildString {
            append(customPrompt.trim())
            append("\n\n")
            append(verbosity.instruction)
        }
        viewModelScope.launch {
            runContextCompaction(convId, fullInstruction, providerId, modelId)
        }
    }

    fun stopStreaming() {
        val job = activeStreamJob
        activeStreamJob = null
        streamingOverlay.value = null
        job?.cancel()
        StreamKeepAliveService.stop(appContext)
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

    fun toggleModelFavorite(modelId: String, favorite: Boolean) {
        viewModelScope.launch { repository.setModelFavorite(modelId, favorite) }
    }

    fun deleteModel(id: String) {
        viewModelScope.launch { repository.deleteModel(id) }
    }

    suspend fun fetchModelsForProvider(provider: ProviderEntity): Result<List<FetchedModel>> {
        return llmClient.fetchModels(provider)
    }

    private fun enrichSearchConfigWithProviders(base: WebSearchConfig): WebSearchConfig {
        val googleProvider = _uiState.value.providers.firstOrNull {
            it.type == ProviderType.GOOGLE_AI_STUDIO.name && it.apiKey.isNotBlank()
        }
        return base.copy(
            googleStudioApiKey = googleProvider?.apiKey.orEmpty(),
            googleStudioBaseUrl = googleProvider?.baseUrl.orEmpty()
        )
    }

    suspend fun testWebSearch(config: WebSearchConfig, query: String): Result<List<CitationSource>> {
        return webSearchClient.search(enrichSearchConfigWithProviders(config), query)
    }

    suspend fun testRemoteMcp(endpointUrl: String, authHeader: String): Result<Pair<String, List<RemoteMcpTool>>> {
        return webSearchClient.testRemoteMcp(endpointUrl, authHeader)
    }

    fun importFetchedModels(providerId: String, fetched: List<FetchedModel>) {
        viewModelScope.launch {
            val presets = repository.upsertModelsByNaturalKey(providerId, fetched)
            statusBanner.value = "已同步 ${presets.size} 个模型"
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

    /**
     * Assembles API turns respecting:
     * 1. The latest active compaction checkpoint (all messages before it stay in UI/DB,
     *    but API receives the compaction summary + messages after it).
     * 2. User-configured max historical turns limit (if > 0).
     */
    private fun assembleTurns(
        allNodes: List<MessageNodeWithVariants>,
        cutoffIndex: Int,
        applyTurnLimit: Boolean
    ): List<ChatTurn> {
        val eligible = allNodes.filter { it.node.nodeIndex < cutoffIndex }
        val lastCheckpointPos = eligible.indexOfLast { nw ->
            val sorted = nw.variants.sortedBy { it.variantIndex }
            val v = sorted.getOrNull(nw.node.selectedVariantIndex.coerceIn(0, (sorted.size - 1).coerceAtLeast(0)))
            v != null && v.isContextCheckpoint && v.plainText.isNotBlank()
        }
        val slice = if (lastCheckpointPos >= 0) eligible.subList(lastCheckpointPos, eligible.size) else eligible

        val turns = mutableListOf<ChatTurn>()
        for (nw in slice) {
            val sorted = nw.variants.sortedBy { it.variantIndex }
            if (sorted.isEmpty()) continue
            val v = sorted[nw.node.selectedVariantIndex.coerceIn(0, sorted.lastIndex)]
            if (v.status == VariantStatus.ERROR && v.plainText.isBlank()) continue
            if (v.isContextCheckpoint) {
                turns += ChatTurn(
                    role = MessageRole.USER,
                    parts = listOf(
                        MessagePart.Text("【前文上下文压缩摘要】\n${v.plainText}\n\n请基于以上摘要继续后续对话。")
                    )
                )
            } else {
                turns += ChatTurn(role = v.role, parts = repository.decodeParts(v.partsJson))
            }
        }

        var result = turns.toList()
        val hasCheckpointHead = lastCheckpointPos >= 0 && result.isNotEmpty()

        val turnLimit = uiPrefs.contextTurnLimit.value
        if (applyTurnLimit && turnLimit > 0) {
            val maxMessages = turnLimit * 2
            val cacheFriendly = uiPrefs.cacheFriendlyTrimming.value
            if (result.size > maxMessages) {
                val head = if (hasCheckpointHead) result.first() else null
                val body = if (hasCheckpointHead) result.drop(1) else result
                val targetBodyMax = if (hasCheckpointHead) (maxMessages - 1).coerceAtLeast(1) else maxMessages
                val trimmedBody = if (cacheFriendly) {
                    // Stepwise batch trimming: drop in fixed 8-message (4-turn) chunks so the
                    // retained prefix stays byte-identical across turns and preserves KV prompt cache!
                    val step = 8
                    val excess = body.size - targetBodyMax
                    if (excess <= 0) body
                    else {
                        val dropCount = (excess / step) * step
                        if (dropCount > 0) body.drop(dropCount) else body
                    }
                } else {
                    body.takeLast(targetBodyMax)
                }
                result = if (head != null) listOf(head) + trimmedBody else trimmedBody
            }
        }

        val tokenLimit = uiPrefs.contextTokenLimit.value
        if (applyTurnLimit && tokenLimit > 0 && result.size > 1) {
            val kept = ArrayDeque<ChatTurn>()
            var used = 0
            val head = if (hasCheckpointHead) result.first() else null
            val headTokens = head?.let(::estimateTurnTokens) ?: 0
            if (head != null) used += headTokens

            val startIdx = if (head != null) 1 else 0
            for (idx in result.lastIndex downTo startIdx) {
                val t = result[idx]
                val est = estimateTurnTokens(t)
                if (kept.isNotEmpty() && used + est > tokenLimit) break
                kept.addFirst(t)
                used += est
            }
            result = if (head != null) listOf(head) + kept else kept.toList()
        }
        return result
    }

    private fun estimateTurnTokens(turn: ChatTurn): Int {
        var cjk = 0
        var ascii = 0
        for (part in turn.parts) {
            val text = when (part) {
                is MessagePart.Text -> part.text
                is MessagePart.Reasoning -> part.text
                else -> ""
            }
            for (ch in text) {
                if (ch.code > 127) cjk++ else ascii++
            }
        }
        return (cjk * 1.5f + ascii * 0.3f).toInt() + 6
    }

    private suspend fun generateAssistantReply(
        conversationId: String,
        existingNodeId: String?,
        autoTitlePlaceholder: String? = null
    ) {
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

        val turns = assembleTurns(allNodes, cutoffIndex, applyTurnLimit = true)

        val assistant = repository.getAssistant(conv.assistantId)
        val moduleMap = repository.getAllPromptModules().associateBy { it.id }
        val convPromptOverride = ConversationPromptOverride.decode(conv.promptOverrideJson)
        val effectivePrompt = PromptAssembler.resolveEffectivePrompt(
            conversationOverride = conv.systemPrompt,
            assistant = assistant,
            moduleMap = moduleMap,
            moduleIds = assistant?.let { repository.decodeModuleIds(it.moduleIdsJson) }.orEmpty(),
            promptOverride = convPromptOverride
        )

        val autoFallbackChain: List<MinThinkingSpec?> = if (s.effectivePolicy.autoMinThinking == true) {
            ThinkingCapabilityRegistry.fallbackChain(providerType, model.baseModelId, provider.id)
        } else {
            listOf(null)
        }

        val initialEffectiveModelId = RequestBuilder.computeEffectiveModelId(
            providerType = providerType,
            baseModelId = model.baseModelId,
            policy = s.effectivePolicy,
            minThinkingOverride = autoFallbackChain.first(),
            providerId = provider.id
        )

        val snapshot = ModelSnapshot(
            providerType = providerType,
            providerName = provider.name,
            baseModelId = model.baseModelId,
            effectiveModelId = initialEffectiveModelId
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
        var lastFinishReason: String? = null
        var lastFinishMessage: String? = null
        var lastBlockReason: String? = null
        var lastBlockMessage: String? = null
        val flaggedSafetyCategories = mutableListOf<String>()
        var lastPromptFeedbackJson: String? = null
        var lastSafetyRatingsJson: String? = null
        var lastGroundingJson: String? = null
        val collectedQueries = linkedSetOf<String>()
        val collectedSources = linkedMapOf<String, CitationSource>()
        var citationEngine = ""
        var researchLogPart: MessagePart.ResearchLog? = null
        var lastUiEmit = 0L

        streamingOverlay.value = StreamingSnapshot(placeholder.id, "", "", streamSeqCounter.incrementAndGet())
        StreamKeepAliveService.start(appContext, model.displayName)

        lateinit var thisJob: Job
        thisJob = appScope.launch {
            var finalStatus = VariantStatus.SUCCESS
            try {
                // Optional M5 / v1.3.0: Built-in Search-before-Generate OR Isolated Deep Research Pipeline
                var requestTurns = turns
                val globalSearchMode = runCatching { WebSearchMode.valueOf(uiPrefs.webSearchMode.value) }
                    .getOrDefault(WebSearchMode.OFF)
                val runDeepResearch = conv.isResearchMode || globalSearchMode == WebSearchMode.DEEP_RESEARCH
                val searchEngine = runCatching { WebSearchEngine.valueOf(uiPrefs.webSearchEngine.value) }
                    .getOrDefault(WebSearchEngine.GOOGLE_GROUNDING)
                val searchConfig = enrichSearchConfigWithProviders(
                    WebSearchConfig(
                        engine = searchEngine,
                        baseUrl = uiPrefs.webSearchBaseUrl.value,
                        apiKey = uiPrefs.webSearchApiKey.value,
                        maxResults = uiPrefs.webSearchMaxResults.value,
                        rewriteQueryWithAux = uiPrefs.webSearchRewriteQuery.value,
                        googleCx = uiPrefs.webSearchGoogleCx.value,
                        mcpUrl = uiPrefs.remoteMcpUrl.value,
                        mcpAuthHeader = uiPrefs.remoteMcpAuthHeader.value,
                        mcpToolName = uiPrefs.remoteMcpToolName.value
                    )
                )

                val lastUserIdx = requestTurns.indexOfLast { it.role == MessageRole.USER }
                val rawUserQuery = if (lastUserIdx >= 0) {
                    requestTurns[lastUserIdx].parts.filterIsInstance<MessagePart.Text>()
                        .joinToString("\n") { it.text }.trim()
                } else ""

                if (runDeepResearch) {
                    if (!searchConfig.isReady()) {
                        statusBanner.value = "研究后端（${searchEngine.label}）尚未配置，本次直接回复"
                    } else if (rawUserQuery.isNotBlank()) {
                        val recentCtx = requestTurns.takeLast(4).joinToString("\n") { t ->
                            val txt = t.parts.filterIsInstance<MessagePart.Text>().joinToString(" ") { it.text }.take(220)
                            "${t.role}: $txt"
                        }
                        val researchSettings = ResearchSettings(
                            maxRounds = uiPrefs.researchMaxRounds.value,
                            fetchWebPages = uiPrefs.researchFetchPages.value,
                            useAuxForPlanning = uiPrefs.researchUseAuxPlanner.value
                        )
                        val outcome = researchPipeline.run(
                            userQuestion = rawUserQuery,
                            recentContextSummary = recentCtx,
                            searchConfig = searchConfig,
                            settings = researchSettings,
                            runPlannerLlm = { prompt, maxTok ->
                                runAuxPrompt(
                                    prompt = prompt,
                                    maxTokens = maxTok,
                                    preferAuxModel = researchSettings.useAuxForPlanning
                                )
                            },
                            onProgress = { prog ->
                                if (activeStreamJob === thisJob) {
                                    streamingOverlay.value = StreamingSnapshot(
                                        variantId = placeholder.id,
                                        reasoning = "",
                                        text = "",
                                        seq = streamSeqCounter.incrementAndGet(),
                                        researchStatus = prog.statusText
                                    )
                                }
                            }
                        )
                        researchLogPart = MessagePart.ResearchLog(
                            rounds = outcome.roundsExecuted,
                            backendLabel = outcome.backendLabel,
                            steps = outcome.steps,
                            totalSources = outcome.sources.size
                        )
                        collectedQueries.addAll(outcome.queries)
                        outcome.sources.forEach { src ->
                            if (!collectedSources.containsKey(src.url)) {
                                collectedSources[src.url] = src
                            }
                        }
                        citationEngine = "深度研究 · ${outcome.backendLabel}"
                        if (outcome.referenceBlock.isNotBlank()) {
                            val targetTurn = requestTurns[lastUserIdx]
                            val augmentedParts = targetTurn.parts + MessagePart.Text("\n\n${outcome.referenceBlock}")
                            requestTurns = requestTurns.toMutableList().apply {
                                this[lastUserIdx] = targetTurn.copy(parts = augmentedParts)
                            }
                        }
                    }
                } else if (globalSearchMode == WebSearchMode.APP_BUILTIN) {
                    if (!searchConfig.isReady()) {
                        statusBanner.value = "内置搜索（${searchEngine.label}）尚未配置，本次跳过检索"
                    } else if (rawUserQuery.isNotBlank()) {
                        var queryToRun = rawUserQuery.take(240)
                        if (searchConfig.rewriteQueryWithAux && uiPrefs.auxModelId.value.isNotBlank()) {
                            val recentContext = requestTurns.takeLast(4).joinToString("\n") { t ->
                                val txt = t.parts.filterIsInstance<MessagePart.Text>().joinToString(" ") { it.text }.take(200)
                                "${t.role}: $txt"
                            }
                            val rewritePrompt = "请根据以下对话，把用户的最新提问提炼为 1 条最适合搜索引擎的简短检索词（不要解释、不要引号、不超过 30 字）：\n\n$recentContext"
                            val rewritten = runAuxPrompt(rewritePrompt, maxTokens = 96).getOrNull()
                                ?.lineSequence()?.firstOrNull()?.trim()?.trim('"', '“', '”', '「', '」')
                            if (!rewritten.isNullOrBlank()) {
                                queryToRun = rewritten.take(120)
                            }
                        }
                        val searchRes = webSearchClient.search(searchConfig, queryToRun)
                        searchRes.onSuccess { sources ->
                            if (sources.isNotEmpty()) {
                                collectedQueries += queryToRun
                                sources.forEach { src ->
                                    if (!collectedSources.containsKey(src.url)) {
                                        collectedSources[src.url] = src
                                    }
                                }
                                citationEngine = searchEngine.label
                                val refBlock = WebSearchClient.formatReferenceBlock(listOf(queryToRun), sources)
                                val targetTurn = requestTurns[lastUserIdx]
                                val augmentedParts = targetTurn.parts + MessagePart.Text("\n\n$refBlock")
                                requestTurns = requestTurns.toMutableList().apply {
                                    this[lastUserIdx] = targetTurn.copy(parts = augmentedParts)
                                }
                            }
                        }.onFailure { err ->
                            statusBanner.value = "内置搜索失败：${err.message?.take(60) ?: "未知错误"}，已直接回复"
                        }
                    }
                }

                for (attemptIdx in autoFallbackChain.indices) {
                    val spec = autoFallbackChain[attemptIdx]
                    val built = RequestBuilder.buildRequest(
                        providerType = providerType,
                        baseUrl = provider.baseUrl,
                        apiKey = provider.apiKey,
                        baseModelId = model.baseModelId,
                        systemPrompt = effectivePrompt,
                        turns = requestTurns,
                        policy = s.effectivePolicy,
                        minThinkingOverride = spec,
                        providerId = provider.id,
                        conversationId = conversationId
                    )

                    var attemptError: String? = null
                    var attemptErrorCode: Int? = null
                    var gotAnyOutput = false

                    val useSmoothTypewriter = uiPrefs.streamingAnimStyle.value ==
                        dev.onlychat.app.data.prefs.StreamingAnimationStyle.TYPEWRITER
                    val bufLock = Any()
                    var displayedTextLen = 0
                    var displayedReasoningLen = 0
                    val typewriterJob: Job? = if (useSmoothTypewriter) {
                        launch {
                            while (true) {
                                kotlinx.coroutines.delay(18L)
                                var nextText: String? = null
                                var nextReason: String? = null
                                synchronized(bufLock) {
                                    val tLen = textBuf.length
                                    val rLen = reasoningBuf.length
                                    var changed = false
                                    if (displayedTextLen < tLen) {
                                        val backlog = tLen - displayedTextLen
                                        val step = ((backlog + 4) / 5).coerceAtLeast(2)
                                        displayedTextLen = (displayedTextLen + step).coerceAtMost(tLen)
                                        changed = true
                                    }
                                    if (displayedReasoningLen < rLen) {
                                        val backlog = rLen - displayedReasoningLen
                                        val step = ((backlog + 3) / 4).coerceAtLeast(3)
                                        displayedReasoningLen = (displayedReasoningLen + step).coerceAtMost(rLen)
                                        changed = true
                                    }
                                    if (changed) {
                                        nextText = textBuf.substring(0, displayedTextLen)
                                        nextReason = reasoningBuf.substring(0, displayedReasoningLen)
                                    }
                                }
                                if (nextText != null && activeStreamJob === thisJob) {
                                    streamingOverlay.value = StreamingSnapshot(
                                        variantId = placeholder.id,
                                        reasoning = nextReason.orEmpty(),
                                        text = nextText!!,
                                        seq = streamSeqCounter.incrementAndGet()
                                    )
                                }
                            }
                        }
                    } else null

                    try {
                    llmClient.stream(providerType, built).collect { ev ->
                        when (ev) {
                            is StreamEvent.WirePrepared -> {
                                wireTrace = ev.wireTrace
                            }
                            is StreamEvent.ReasoningDelta -> {
                                gotAnyOutput = true
                                if (firstTokenMs == null) firstTokenMs = System.currentTimeMillis() - startTime
                                synchronized(bufLock) {
                                    reasoningBuf.append(ev.text)
                                }
                                if (ev.metadataJson != null) lastReasoningMeta = ev.metadataJson
                            }
                            is StreamEvent.TextDelta -> {
                                gotAnyOutput = true
                                if (firstTokenMs == null) firstTokenMs = System.currentTimeMillis() - startTime
                                synchronized(bufLock) {
                                    textBuf.append(ev.text)
                                }
                                if (ev.metadataJson != null) lastTextMeta = ev.metadataJson
                            }
                            is StreamEvent.MetadataUpdate -> {
                                if (ev.usage != null) latestUsage = ev.usage
                                if (!ev.actualProvider.isNullOrBlank()) detectedProvider = ev.actualProvider
                            }
                            is StreamEvent.DiagnosticsUpdate -> {
                                if (!ev.finishReason.isNullOrBlank()) lastFinishReason = ev.finishReason
                                if (!ev.finishMessage.isNullOrBlank()) lastFinishMessage = ev.finishMessage
                                if (!ev.blockReason.isNullOrBlank()) lastBlockReason = ev.blockReason
                                if (!ev.blockReasonMessage.isNullOrBlank()) lastBlockMessage = ev.blockReasonMessage
                                ev.flaggedSafetyCategories.forEach { cat ->
                                    if (cat !in flaggedSafetyCategories) flaggedSafetyCategories += cat
                                }
                                if (!ev.promptFeedbackJson.isNullOrBlank()) lastPromptFeedbackJson = ev.promptFeedbackJson
                                if (!ev.safetyRatingsJson.isNullOrBlank()) lastSafetyRatingsJson = ev.safetyRatingsJson
                                if (!ev.groundingSummaryJson.isNullOrBlank()) lastGroundingJson = ev.groundingSummaryJson
                            }
                            is StreamEvent.CitationsUpdate -> {
                                ev.queries.forEach { q -> if (q.isNotBlank()) collectedQueries += q }
                                ev.sources.forEach { src ->
                                    if (src.url.isNotBlank() && !collectedSources.containsKey(src.url)) {
                                        collectedSources[src.url] = src
                                    }
                                }
                                if (ev.engine.isNotBlank()) citationEngine = ev.engine
                            }
                            is StreamEvent.Completed -> {
                                wireTrace = wireTrace?.copy(
                                    responseStatus = ev.statusCode,
                                    responseHeaders = ev.responseHeaders.takeIf { it.isNotEmpty() },
                                    actualProvider = detectedProvider,
                                    finishReason = lastBlockReason ?: lastFinishReason,
                                    promptFeedbackJson = lastPromptFeedbackJson,
                                    safetyRatingsJson = lastSafetyRatingsJson,
                                    groundingSummaryJson = lastGroundingJson,
                                    rawResponseTail = ev.rawResponseTail
                                )
                            }
                            is StreamEvent.Error -> {
                                attemptError = ev.message
                                attemptErrorCode = ev.statusCode
                                wireTrace = wireTrace?.copy(
                                    responseStatus = ev.statusCode,
                                    responseHeaders = ev.responseHeaders.takeIf { it.isNotEmpty() },
                                    errorMessage = ev.message,
                                    actualProvider = detectedProvider,
                                    finishReason = lastBlockReason ?: lastFinishReason,
                                    promptFeedbackJson = lastPromptFeedbackJson,
                                    safetyRatingsJson = lastSafetyRatingsJson,
                                    groundingSummaryJson = lastGroundingJson,
                                    rawResponseTail = ev.rawResponseTail
                                )
                            }
                        }

                        val now = System.currentTimeMillis()
                        val isContentEvent = ev is StreamEvent.TextDelta || ev is StreamEvent.ReasoningDelta
                        if ((!useSmoothTypewriter && isContentEvent && (lastUiEmit == 0L || now - lastUiEmit >= 32L)) ||
                            ev is StreamEvent.Completed ||
                            ev is StreamEvent.Error
                        ) {
                            lastUiEmit = now
                            if (activeStreamJob === thisJob) {
                                val (snapReason, snapText) = synchronized(bufLock) {
                                    displayedReasoningLen = reasoningBuf.length
                                    displayedTextLen = textBuf.length
                                    reasoningBuf.toString() to textBuf.toString()
                                }
                                streamingOverlay.value = StreamingSnapshot(
                                    variantId = placeholder.id,
                                    reasoning = snapReason,
                                    text = snapText,
                                    seq = streamSeqCounter.incrementAndGet()
                                )
                            }
                        }
                    }
                    } finally {
                        typewriterJob?.cancel()
                    }

                    val canFallback = attemptError != null &&
                        !gotAnyOutput &&
                        spec != null &&
                        attemptIdx < autoFallbackChain.lastIndex &&
                        ThinkingCapabilityRegistry.isThinkingParamError(attemptErrorCode, attemptError)

                    if (canFallback) {
                        // Silently cascade to next thinking level (off -> minimal -> low -> omit)
                        continue
                    }

                    if (attemptError != null) {
                        finalStatus = VariantStatus.ERROR
                        errorMessage = attemptError
                    } else if (spec != null) {
                        // Remember working minimum thinking level for future requests
                        ThinkingCapabilityRegistry.recordWorkingSpec(providerType, model.baseModelId, spec, provider.id)
                        if (attemptIdx > 0) {
                            statusBanner.value = "已自动适配最低思考档位：${spec.shortLabel()}"
                        }
                    }
                    break
                }
            } catch (_: kotlinx.coroutines.CancellationException) {
                finalStatus = VariantStatus.STOPPED
            } finally {
                val totalMs = System.currentTimeMillis() - startTime
                val parts = mutableListOf<MessagePart>()
                researchLogPart?.let { parts += it }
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
                } else {
                    val abnormalReason = resolveAbnormalBlockReason(
                        blockReason = lastBlockReason,
                        finishReason = lastFinishReason,
                        isEmptyOutput = textBuf.isEmpty() && reasoningBuf.isEmpty(),
                        wasCancelled = finalStatus == VariantStatus.STOPPED
                    )
                    if (abnormalReason != null) {
                        val blockStage = when {
                            !lastBlockReason.isNullOrBlank() -> "输入阶段"
                            !lastFinishReason.isNullOrBlank() -> "输出阶段"
                            else -> ""
                        }
                        parts += MessagePart.Blocked(
                            reasonCode = abnormalReason,
                            providerLabel = detectedProvider ?: provider.name,
                            stage = blockStage,
                            detail = lastBlockMessage ?: lastFinishMessage,
                            categories = flaggedSafetyCategories.toList()
                        )
                    }
                }
                if (collectedQueries.isNotEmpty() || collectedSources.isNotEmpty()) {
                    parts += MessagePart.Citations(
                        queries = collectedQueries.toList(),
                        sources = collectedSources.values.toList(),
                        engine = citationEngine.ifBlank { provider.name }
                    )
                }
                val finalUsage = (latestUsage ?: MessageUsage()).copy(
                    ttftMs = firstTokenMs,
                    totalMs = totalMs,
                    actualProvider = detectedProvider ?: latestUsage?.actualProvider
                )
                val finalWireTrace = wireTrace?.copy(usage = finalUsage)
                val updated = placeholder.copy(
                    partsJson = repository.encodeParts(parts),
                    plainText = textBuf.toString(),
                    status = finalStatus,
                    usageJson = repository.json.encodeToString(finalUsage),
                    wireTraceJson = finalWireTrace?.let { repository.json.encodeToString(it) },
                    finishedAt = System.currentTimeMillis()
                )
                try {
                    withContext(NonCancellable) {
                        repository.updateVariant(updated, updatePreview = true)
                    }
                } finally {
                    finalizeStreamingMarkdownIntoCache(placeholder.id, updated.plainText)
                    if (streamingOverlay.value?.variantId == placeholder.id) {
                        streamingOverlay.value = null
                    }
                    clearStreamingMarkdownCache()
                    if (activeStreamJob === thisJob) {
                        activeStreamJob = null
                        StreamKeepAliveService.stop(appContext)
                    }
                }

                if (finalStatus == VariantStatus.SUCCESS && textBuf.isNotBlank()) {
                    val userPromptSnippet = turns.firstOrNull { it.role == MessageRole.USER }
                        ?.parts?.filterIsInstance<MessagePart.Text>()
                        ?.joinToString("\n") { it.text }
                        .orEmpty()
                    maybeAutoGenerateTitle(
                        conversationId = conversationId,
                        userText = userPromptSnippet,
                        assistantText = textBuf.toString(),
                        placeholderTitle = autoTitlePlaceholder
                    )
                }
            }
        }
        activeStreamJob = thisJob
    }

    private fun maybeAutoGenerateTitle(
        conversationId: String,
        userText: String,
        assistantText: String,
        placeholderTitle: String? = null
    ) {
        if (!uiPrefs.autoTitleEnabled.value) return
        viewModelScope.launch {
            val conv = repository.getConversation(conversationId) ?: return@launch
            val canReplace = conv.title.isBlank() ||
                conv.title == "新对话" ||
                conv.title == "新研究" ||
                (placeholderTitle != null && conv.title == placeholderTitle)
            if (!canReplace) return@launch
            val cleaned = generateTitleForContent(userText, assistantText).getOrNull()
            if (!cleaned.isNullOrBlank()) {
                repository.updateConversationTitle(conversationId, cleaned)
            }
        }
    }

    private suspend fun runAuxPrompt(
        prompt: String,
        maxTokens: Int = 1024,
        preferAuxModel: Boolean = true
    ): Result<String> {
        val s = _uiState.value
        val auxId = uiPrefs.auxModelId.value
        val model = (if (preferAuxModel && auxId.isNotBlank()) s.models.firstOrNull { it.id == auxId } else null)
            ?: s.activeModel
            ?: return Result.failure(IllegalStateException("未选择可用模型"))
        val provider = s.providers.firstOrNull { it.id == model.providerId }
            ?: s.activeProvider
            ?: return Result.failure(IllegalStateException("未找到模型对应的服务商"))
        val trimmedKey = provider.apiKey.trim()
        if (trimmedKey.isBlank()) {
            return Result.failure(IllegalStateException("服务商「${provider.name}」未填写 API Key"))
        }

        val providerType = runCatching { ProviderType.valueOf(provider.type) }
            .getOrDefault(ProviderType.OPENAI_COMPAT)

        val baseMergedPolicy = PolicyMerger.merge(
            repository.decodePolicy(provider.defaultPolicyJson),
            repository.decodePolicy(model.defaultPolicyJson)
        )
        val mode = uiPrefs.auxThinkingMode.value
        val reqPolicy: ApiPolicy
        val specs: List<MinThinkingSpec>
        when (mode) {
            AuxThinkingMode.AUTO_MIN -> {
                reqPolicy = baseMergedPolicy.copy(
                    maxTokens = maxTokens,
                    temperature = 0.3,
                    autoMinThinking = true
                )
                specs = ThinkingCapabilityRegistry.fallbackChain(providerType, model.baseModelId, provider.id)
            }
            AuxThinkingMode.OFF -> {
                val offSpec = when (providerType) {
                    ProviderType.GOOGLE_AI_STUDIO -> MinThinkingSpec.GeminiBudget(0)
                    ProviderType.NANOGPT -> MinThinkingSpec.NanoGptEffort("none")
                    ProviderType.OPENROUTER,
                    ProviderType.OPENAI_COMPAT -> MinThinkingSpec.OpenRouterEffort("none")
                }
                reqPolicy = baseMergedPolicy.copy(
                    maxTokens = maxTokens,
                    temperature = 0.3,
                    autoMinThinking = true
                )
                specs = listOf(offSpec, MinThinkingSpec.Omit)
            }
            AuxThinkingMode.LOW -> {
                val lowSpec = when (providerType) {
                    ProviderType.GOOGLE_AI_STUDIO -> MinThinkingSpec.GeminiLevel("low")
                    ProviderType.NANOGPT -> MinThinkingSpec.NanoGptEffort("low")
                    ProviderType.OPENROUTER,
                    ProviderType.OPENAI_COMPAT -> MinThinkingSpec.OpenRouterEffort("low")
                }
                reqPolicy = baseMergedPolicy.copy(
                    maxTokens = maxTokens,
                    temperature = 0.3,
                    autoMinThinking = true
                )
                specs = listOf(lowSpec, MinThinkingSpec.Omit)
            }
            AuxThinkingMode.OMIT -> {
                reqPolicy = baseMergedPolicy.copy(
                    maxTokens = maxTokens,
                    temperature = 0.3,
                    autoMinThinking = false,
                    gemini = baseMergedPolicy.gemini.copy(
                        thinkingMode = GeminiThinkingMode.AUTO
                    ),
                    openRouter = baseMergedPolicy.openRouter.copy(
                        reasoningEffort = null,
                        reasoningMaxTokens = null
                    ),
                    nanoGpt = baseMergedPolicy.nanoGpt.copy(
                        reasoningEffort = null
                    )
                )
                specs = listOf(MinThinkingSpec.Omit)
            }
        }

        val buf = StringBuilder()
        var lastError: String? = null
        var lastCode: Int? = null
        for ((idx, spec) in specs.withIndex()) {
            buf.setLength(0)
            lastError = null
            lastCode = null
            val built = RequestBuilder.buildRequest(
                providerType = providerType,
                baseUrl = provider.baseUrl,
                apiKey = trimmedKey,
                baseModelId = model.baseModelId,
                systemPrompt = "",
                turns = listOf(ChatTurn(role = MessageRole.USER, parts = listOf(MessagePart.Text(prompt)))),
                policy = reqPolicy,
                minThinkingOverride = spec
            )
            val streamResult = runCatching {
                llmClient.stream(providerType, built).collect { ev ->
                    when (ev) {
                        is StreamEvent.TextDelta -> buf.append(ev.text)
                        is StreamEvent.Error -> {
                            lastError = ev.message
                            lastCode = ev.statusCode
                        }
                        else -> Unit
                    }
                }
            }
            streamResult.exceptionOrNull()?.let { lastError = it.message }
            val hasNext = idx < specs.lastIndex
            if (lastError != null && hasNext && ThinkingCapabilityRegistry.isThinkingParamError(lastCode, lastError)) {
                continue
            }
            if (lastError == null && buf.isBlank() && hasNext) {
                continue
            }
            if (lastError == null && buf.isNotBlank() && mode == AuxThinkingMode.AUTO_MIN) {
                ThinkingCapabilityRegistry.recordWorkingSpec(providerType, model.baseModelId, spec, provider.id)
            }
            break
        }
        if (!lastError.isNullOrBlank()) {
            return Result.failure(IllegalStateException(lastError))
        }
        val text = buf.toString().trim()
        return if (text.isNotEmpty()) {
            Result.success(text)
        } else {
            Result.failure(IllegalStateException("模型未返回文本（可尝试切换辅助模型思考档位为「默认不传」或「低思考」）"))
        }
    }

    suspend fun testAuxModel(): Result<String> {
        return runAuxPrompt("请只回复：OK", maxTokens = 256).map { reply ->
            reply.lineSequence().firstOrNull { it.isNotBlank() }?.take(32) ?: "OK"
        }
    }

    suspend fun generateAssistantDescription(name: String, corePrompt: String): Result<String> {
        val snippet = corePrompt.trim().take(2000)
        if (snippet.isBlank()) {
            return Result.failure(IllegalStateException("请先填写核心提示词或挂载提示词模块"))
        }
        val prompt = buildString {
            append("请根据以下角色名称和提示词，用一句话概括这个角色的定位与风格（不超过28个字，不要引号或多余解释）：\n\n")
            if (name.isNotBlank()) append("角色名：").append(name.trim()).append('\n')
            append("提示词：\n").append(snippet)
        }
        return runAuxPrompt(prompt, maxTokens = 512).mapCatching { raw ->
            raw.lineSequence()
                .map { it.trim() }
                .firstOrNull { it.isNotBlank() }
                ?.trim('"', '“', '”', '「', '」', '`', '.', '。')
                ?.take(48)
                ?.trim()
                ?.takeIf { it.isNotBlank() }
                ?: error("未能解析简介文本")
        }
    }

    private suspend fun generateTitleForContent(
        userText: String,
        assistantText: String
    ): Result<String> {
        val prompt = buildString {
            append("请为以下对话生成一个简短、准确、自然的中文标题（不超过12个字），只输出标题本身，不要引号、书名号或句号。\n\n")
            append("用户：").append(userText.take(400)).append('\n')
            append("助手：").append(assistantText.take(400))
        }
        return runAuxPrompt(prompt, maxTokens = 1024).mapCatching { raw ->
            dev.onlychat.app.ui.markdown.TitleMarkdownFormatter.sanitizeTitlePlain(raw)
                .take(24)
                .trim()
                .takeIf { it.isNotBlank() }
                ?: error("模型未返回标题文本（可能思考耗尽输出上限）")
        }
    }

    private suspend fun runContextCompaction(
        conversationId: String,
        compactInstruction: String,
        overrideProviderId: String? = null,
        overrideModelId: String? = null
    ) {
        val s = _uiState.value
        val model = overrideModelId?.let { id -> s.models.firstOrNull { it.id == id } }
            ?: s.activeModel
            ?: run {
                statusBanner.value = "请先选择模型"
                return
            }
        val provider = s.providers.firstOrNull { it.id == (overrideProviderId ?: model.providerId) }
            ?: s.activeProvider
            ?: run {
                statusBanner.value = "请先配置服务商"
                return
            }
        val providerType = runCatching { ProviderType.valueOf(provider.type) }
            .getOrDefault(ProviderType.OPENAI_COMPAT)
        if (provider.apiKey.isBlank()) {
            statusBanner.value = "请先填写 ${provider.name} 的 API Key"
            return
        }

        val allNodes = repository.getMessages(conversationId).sortedBy { it.node.nodeIndex }
        val turns = assembleTurns(allNodes, Int.MAX_VALUE, applyTurnLimit = false) + ChatTurn(
            role = MessageRole.USER,
            parts = listOf(MessagePart.Text(compactInstruction))
        )

        val built = RequestBuilder.buildRequest(
            providerType = providerType,
            baseUrl = provider.baseUrl,
            apiKey = provider.apiKey,
            baseModelId = model.baseModelId,
            systemPrompt = "你是一个专业的对话上下文压缩助手。请严格按用户要求输出高密度、客观、准确的摘要，不要添加多余寒暄。",
            turns = turns,
            policy = s.effectivePolicy
        )
        val snapshot = ModelSnapshot(
            providerType = providerType,
            providerName = provider.name,
            baseModelId = model.baseModelId,
            effectiveModelId = built.effectiveModelId
        )

        val (node, placeholder) = repository.createCompactionPlaceholder(conversationId, snapshot)
        val textBuf = StringBuilder()
        var errorMessage: String? = null
        var lastUiEmit = 0L

        streamingOverlay.value = StreamingSnapshot(placeholder.id, "", "", streamSeqCounter.incrementAndGet())
        StreamKeepAliveService.start(appContext, "正在压缩上下文…")

        lateinit var thisJob: Job
        thisJob = appScope.launch {
            var finalStatus = VariantStatus.SUCCESS
            try {
                llmClient.stream(providerType, built).collect { ev ->
                    when (ev) {
                        is StreamEvent.TextDelta -> textBuf.append(ev.text)
                        is StreamEvent.Error -> {
                            finalStatus = VariantStatus.ERROR
                            errorMessage = ev.message
                        }
                        else -> Unit
                    }
                    val now = System.currentTimeMillis()
                    if ((ev is StreamEvent.TextDelta && (lastUiEmit == 0L || now - lastUiEmit >= 40L)) ||
                        ev is StreamEvent.Completed ||
                        ev is StreamEvent.Error
                    ) {
                        lastUiEmit = now
                        if (activeStreamJob === thisJob) {
                            streamingOverlay.value = StreamingSnapshot(
                                variantId = placeholder.id,
                                reasoning = "",
                                text = textBuf.toString(),
                                seq = streamSeqCounter.incrementAndGet()
                            )
                        }
                    }
                }
            } catch (_: kotlinx.coroutines.CancellationException) {
                finalStatus = VariantStatus.STOPPED
            } finally {
                val finalText = textBuf.toString().trim()
                try {
                    withContext(NonCancellable) {
                        if (finalText.isBlank()) {
                            // Remove empty/failed compaction node so it doesn't break context
                            repository.deleteNode(node.id)
                            statusBanner.value = errorMessage?.let { "压缩失败：$it" } ?: "已取消上下文压缩"
                        } else {
                            val updated = placeholder.copy(
                                partsJson = repository.encodeParts(listOf(MessagePart.Text(finalText))),
                                plainText = finalText,
                                status = finalStatus,
                                finishedAt = System.currentTimeMillis()
                            )
                            repository.updateVariant(updated, updatePreview = false)
                            statusBanner.value = "上下文已压缩，后续对话将从该摘要继续"
                        }
                    }
                } finally {
                    finalizeStreamingMarkdownIntoCache(placeholder.id, finalText)
                    if (streamingOverlay.value?.variantId == placeholder.id) {
                        streamingOverlay.value = null
                    }
                    clearStreamingMarkdownCache()
                    if (activeStreamJob === thisJob) {
                        activeStreamJob = null
                        StreamKeepAliveService.stop(appContext)
                    }
                }
            }
        }
        activeStreamJob = thisJob
    }

    private data class Tuple4<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)
    private data class Tuple5<A, B, C, D, E>(val first: A, val second: B, val third: C, val fourth: D, val fifth: E)

    class Factory(
        private val repository: ChatRepository,
        private val llmClient: LlmStreamingClient,
        private val uiPrefs: UiPrefs,
        private val appContext: Context,
        private val appScope: CoroutineScope
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ChatViewModel(repository, llmClient, uiPrefs, appContext.applicationContext, appScope) as T
        }
    }
}
