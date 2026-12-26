package dev.onlychat.app.ui.chat

import android.content.ClipData
import android.content.Intent
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.onlychat.app.R
import dev.onlychat.app.data.db.ConversationSummary
import dev.onlychat.app.data.db.ModelPresetEntity
import dev.onlychat.app.data.db.ProviderEntity
import dev.onlychat.app.data.model.ApiPolicy
import dev.onlychat.app.data.model.ConversationPromptOverride
import dev.onlychat.app.data.model.GeminiThinkingMode
import dev.onlychat.app.data.model.MessagePart
import dev.onlychat.app.data.model.NanoGptRoutingSuffix
import dev.onlychat.app.data.model.OpenRouterSuffix
import dev.onlychat.app.data.model.ProviderType
import dev.onlychat.app.data.prefs.AttachmentStorage
import dev.onlychat.app.data.prefs.BackgroundStorage
import dev.onlychat.app.data.prefs.ChatBackgroundStyle
import dev.onlychat.app.data.prefs.PostStreamScrollMode
import dev.onlychat.app.data.prefs.StreamingAnimationStyle
import dev.onlychat.app.data.prefs.StreamingIndicatorSkin
import dev.onlychat.app.data.websearch.WebSearchMode
import dev.onlychat.app.ui.common.BrandBadge
import dev.onlychat.app.ui.common.rememberHaptics
import dev.onlychat.app.ui.inspector.WireInspectorSheet
import dev.onlychat.app.ui.markdown.MarkdownBlockView
import dev.onlychat.app.ui.policy.PolicyBottomSheet
import dev.onlychat.app.ui.theme.Motion
import dev.onlychat.app.ui.theme.pressScale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    state: ChatUiState,
    enterToSend: Boolean,
    autoScrollStreaming: Boolean,
    streamingAnimStyle: StreamingAnimationStyle = StreamingAnimationStyle.TYPEWRITER,
    streamingIndicatorSkin: StreamingIndicatorSkin = StreamingIndicatorSkin.BRAND_SPIN,
    postStreamScrollMode: PostStreamScrollMode = PostStreamScrollMode.STAY_BOTTOM,
    showUsageBar: Boolean,
    showDetailedMetrics: Boolean,
    defaultCompactPrompt: String,
    chatBackgroundStyle: ChatBackgroundStyle = ChatBackgroundStyle.FOLLOW_THEME,
    chatBackgroundImagePath: String = "",
    chatBackgroundDim: Float = 0.58f,
    chatBackgroundBlur: Float = 0f,
    appWebSearchMode: WebSearchMode = WebSearchMode.OFF,
    appWebSearchEngineLabel: String = "",
    onSelectAppWebSearchMode: (WebSearchMode) -> Unit = {},
    onOpenWebSearchSettings: () -> Unit = {},
    onSelectConversation: (String) -> Unit,
    onConsumePendingJumpNode: () -> Unit = {},
    onNewConversation: () -> Unit,
    onNewResearchConversation: () -> Unit = {},
    onToggleResearchMode: () -> Unit = {},
    onDeleteConversation: (String) -> Unit,
    onTogglePin: (String, Boolean) -> Unit,
    onRenameConversation: (String, String) -> Unit,
    onRegenerateTitle: (String) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSendMessage: (String, List<MessagePart.Attachment>) -> Unit,
    onStopStreaming: () -> Unit,
    onRegenerateNode: (String) -> Unit,
    onSwitchVariant: (String, Int) -> Unit,
    onEditMessage: (variantId: String, newText: String) -> Unit,
    onEditUserAndResend: (nodeId: String, variantId: String, newText: String) -> Unit,
    onBranchAndEditUser: (nodeId: String, newText: String) -> Unit = { _, _ -> },
    onToggleBookmark: (nodeId: String, currentBookmarked: Boolean) -> Unit,
    onBranchFromNode: (nodeId: String) -> Unit,
    onDeleteNode: (String) -> Unit,
    onCompactContext: (
        prompt: String,
        saveAsDefault: Boolean,
        verbosity: CompactionVerbosity,
        providerId: String?,
        modelId: String?
    ) -> Unit,
    onEditCompaction: (variantId: String, newText: String) -> Unit,
    onSelectModel: (ProviderEntity, ModelPresetEntity) -> Unit,
    onToggleModelFavorite: (String, Boolean) -> Unit,
    onSavePolicy: (ApiPolicy) -> Unit,
    onSaveSystemPrompt: (String) -> Unit,
    onSavePromptConfig: (String, ConversationPromptOverride) -> Unit = { legacy, _ -> onSaveSystemPrompt(legacy) },
    onInspectWire: (String?) -> Unit,
    onCloseWireInspector: () -> Unit,
    onClearBanner: () -> Unit,
    onSelectAssistant: (String) -> Unit,
    onEditAssistant: (String) -> Unit,
    onMoveConversation: (String, String) -> Unit,
    onCopyConversation: (String, String, Boolean) -> Unit = { _, _, _ -> },
    onOpenAssistants: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenHome: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val snackbarHostState = remember { SnackbarHostState() }
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val haptics = rememberHaptics()
    val context = LocalContext.current
    val clipboard = LocalClipboard.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    var showPolicySheet by remember { mutableStateOf(false) }
    var showModelPicker by remember { mutableStateOf(false) }
    var showSystemPromptDialog by remember { mutableStateOf(false) }
    var showTransferSheet by remember { mutableStateOf(false) }
    var showTimelinePanel by remember { mutableStateOf(false) }
    var showCompactionSheet by remember { mutableStateOf(false) }
    var editingCompaction by remember { mutableStateOf<Pair<String, String>?>(null) }
    var actionTarget by remember { mutableStateOf<MessageActionTarget?>(null) }
    var editingTarget by remember { mutableStateOf<MessageActionTarget?>(null) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var wireInspectorInitialTab by remember { mutableStateOf(0) }
    var pendingDeleteIds by remember { mutableStateOf(setOf<String>()) }
    var highlightedNodeId by remember { mutableStateOf<String?>(null) }

    // Dismiss soft keyboard whenever drawer or timeline opens
    LaunchedEffect(drawerState.isOpen, drawerState.targetValue, showTimelinePanel) {
        if (drawerState.isOpen || drawerState.targetValue == DrawerValue.Open || showTimelinePanel) {
            focusManager.clearFocus()
            keyboardController?.hide()
        }
    }

    // Intercept system Back button so open overlays/drawer close cleanly instead of exiting the app
    BackHandler(enabled = drawerState.isOpen) {
        scope.launch { drawerState.close() }
    }
    BackHandler(enabled = showTimelinePanel) {
        showTimelinePanel = false
    }

    val shareText: (String) -> Unit = { content ->
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            action = Intent.ACTION_SEND
            putExtra(Intent.EXTRA_TEXT, content)
            type = "text/plain"
        }
        context.startActivity(Intent.createChooser(sendIntent, "分享消息"))
    }

    // Clear highlight pulse after 1.3s
    LaunchedEffect(highlightedNodeId) {
        if (highlightedNodeId != null) {
            delay(1300)
            highlightedNodeId = null
        }
    }

    // Airtight generation-guarded visual-anchor scroll state machine:
    // - PointerEventPass.Initial pauses bottom-pinning the instant a finger touches the list.
    // - Any upward user drag, DragInteraction.Start, or timeline/top jump increments `userInterruptGen`
    //   and sets `stickToBottom = false` + `userInterruptedCurrentStream = true` so no in-flight
    //   coroutine or transient `!canScrollForward` frame can EVER yank the user back to the bottom.
    // - Re-attaching `stickToBottom = true` ONLY happens on explicit downward user drag reaching
    //   the bottom edge, tapping the scroll-to-bottom FAB, or starting a new turn/conversation.
    val isAtBottom by remember {
        derivedStateOf {
            !listState.canScrollForward
        }
    }
    var stickToBottom by remember(state.activeConversation?.id) { mutableStateOf(true) }
    var userInterruptGen by remember(state.activeConversation?.id) { mutableIntStateOf(0) }
    var userInterruptedCurrentStream by remember(state.activeConversation?.id) { mutableStateOf(false) }
    var isUserPointerDown by remember { mutableStateOf(false) }
    var userDraggedDownRecently by remember { mutableStateOf(false) }

    val interruptAutoScroll: () -> Unit = {
        stickToBottom = false
        userInterruptedCurrentStream = true
        userDraggedDownRecently = false
        userInterruptGen++
    }

    val userScrollMonitor = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput) {
                    if (available.y > 0.5f) {
                        // User scrolling upward (reading earlier messages)
                        interruptAutoScroll()
                    } else if (available.y < -3f) {
                        // User explicitly scrolling downward toward newer messages
                        userDraggedDownRecently = true
                    }
                }
                return Offset.Zero
            }
        }
    }

    LaunchedEffect(listState.interactionSource) {
        listState.interactionSource.interactions.collect { interaction ->
            if (interaction is DragInteraction.Start) {
                stickToBottom = false
                userDraggedDownRecently = false
                userInterruptGen++
            }
        }
    }

    LaunchedEffect(listState) {
        snapshotFlow { Triple(listState.isScrollInProgress, listState.canScrollForward, isUserPointerDown) }
            .collect { (scrolling, canGoForward, pointerDown) ->
                if (!scrolling && !pointerDown) {
                    if (userDraggedDownRecently && !canGoForward) {
                        stickToBottom = true
                    }
                    userDraggedDownRecently = false
                }
            }
    }

    val scrollToBottomExact: suspend (Int) -> Unit = { expectedGen ->
        val info = listState.layoutInfo
        val total = info.totalItemsCount
        if (total > 0 && stickToBottom && !isUserPointerDown && userInterruptGen == expectedGen) {
            val lastIdx = total - 1
            val lastVisible = info.visibleItemsInfo.lastOrNull()
            if (lastVisible != null && lastVisible.index == lastIdx) {
                val delta = (lastVisible.offset + lastVisible.size + info.afterContentPadding) - info.viewportEndOffset
                if (delta > 0 && stickToBottom && !isUserPointerDown && userInterruptGen == expectedGen) {
                    listState.scrollBy(delta.toFloat())
                }
            } else if (stickToBottom && !isUserPointerDown && userInterruptGen == expectedGen) {
                listState.scrollToItem(index = lastIdx)
                val updatedInfo = listState.layoutInfo
                val updatedLast = updatedInfo.visibleItemsInfo.lastOrNull()
                if (updatedLast != null && updatedLast.index == lastIdx &&
                    stickToBottom && !isUserPointerDown && userInterruptGen == expectedGen
                ) {
                    val delta = (updatedLast.offset + updatedLast.size + updatedInfo.afterContentPadding) - updatedInfo.viewportEndOffset
                    if (delta > 0) {
                        listState.scrollBy(delta.toFloat())
                    }
                }
            }
        }
    }

    val currentItemsRef by rememberUpdatedState(state.items)
    // Track streaming completion/error transitions for haptics & configurable post-stream scroll mode
    var wasStreaming by remember { mutableStateOf(false) }
    var hadErrorCount by remember { mutableStateOf(0) }
    val errorCount = state.errorCount
    val activeSysPromptForScroll = state.activeConversation?.systemPrompt.orEmpty()
    val hasSysHeaderForScroll = activeSysPromptForScroll.isNotBlank() || state.activePromptOverride.isCustomized

    LaunchedEffect(state.isStreaming) {
        if (state.isStreaming && !wasStreaming) {
            userInterruptedCurrentStream = false
            if (stickToBottom && autoScrollStreaming && !isUserPointerDown) {
                val gen = userInterruptGen
                withFrameNanos {}
                if (stickToBottom && !isUserPointerDown && userInterruptGen == gen) {
                    scrollToBottomExact(gen)
                }
            }
        }
        if (wasStreaming && !state.isStreaming) {
            if (errorCount > hadErrorCount) haptics.reject() else haptics.tick()
            if (!userInterruptedCurrentStream && !isUserPointerDown) {
                when (postStreamScrollMode) {
                    PostStreamScrollMode.STAY_BOTTOM -> {
                        if (stickToBottom && autoScrollStreaming) {
                            val gen = userInterruptGen
                            withFrameNanos {}
                            if (stickToBottom && !isUserPointerDown && userInterruptGen == gen) {
                                scrollToBottomExact(gen)
                            }
                        }
                    }
                    PostStreamScrollMode.SCROLL_TO_REPLY_TOP -> {
                        val headerIdxInItems = currentItemsRef.indexOfLast { it is ChatListItem.AssistantHeader }
                        if (headerIdxInItems >= 0) {
                            val headerListIndex = headerIdxInItems + if (hasSysHeaderForScroll) 1 else 0
                            stickToBottom = false
                            userInterruptGen++
                            withFrameNanos {}
                            if (!isUserPointerDown) {
                                listState.animateScrollToItem(headerListIndex)
                            }
                        }
                    }
                    PostStreamScrollMode.NO_EXTRA_SCROLL -> Unit
                }
            }
        }
        wasStreaming = state.isStreaming
        hadErrorCount = errorCount
    }

    LaunchedEffect(state.statusBanner) {
        state.statusBanner?.let {
            snackbarHostState.showSnackbar(it)
            onClearBanner()
        }
    }

    // Single bottom-pinning collector during streaming: yields immediately on touch or upward drag
    LaunchedEffect(autoScrollStreaming, state.isStreaming) {
        if (!autoScrollStreaming || !state.isStreaming) return@LaunchedEffect
        snapshotFlow {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()
            val lastBottom = if (last != null) last.offset + last.size else 0
            Triple(info.totalItemsCount, last?.index ?: -1, lastBottom)
        }.collect { (total, _, _) ->
            if (stickToBottom && !isUserPointerDown && !listState.isScrollInProgress && total > 0) {
                val gen = userInterruptGen
                withFrameNanos {}
                if (stickToBottom && !isUserPointerDown && !listState.isScrollInProgress && userInterruptGen == gen) {
                    scrollToBottomExact(gen)
                }
            }
        }
    }

    // When switching conversations, jump cleanly to the bottom unless a search target node jump is pending
    LaunchedEffect(state.activeConversation?.id) {
        if (state.pendingJumpNodeId == null) {
            stickToBottom = true
            userInterruptedCurrentStream = false
            val gen = userInterruptGen
            withFrameNanos {}
            scrollToBottomExact(gen)
        }
    }

    // Jump straight to a specific message node when opened from FTS5 search results
    LaunchedEffect(state.pendingJumpNodeId, state.activeConversation?.id, state.items.size) {
        val targetNodeId = state.pendingJumpNodeId ?: return@LaunchedEffect
        val idxInItems = state.items.indexOfFirst { it.ownerNodeId == targetNodeId }
        if (idxInItems >= 0) {
            val hasHeader = state.activeConversation?.systemPrompt.orEmpty().isNotBlank() ||
                state.activePromptOverride.isCustomized
            val listIndex = idxInItems + if (hasHeader) 1 else 0
            interruptAutoScroll()
            highlightedNodeId = targetNodeId
            withFrameNanos {}
            listState.scrollToItem(listIndex)
            onConsumePendingJumpNode()
        }
    }

    val providerType = remember(state.activeProvider?.type) {
        state.activeProvider?.let {
            runCatching { ProviderType.valueOf(it.type) }.getOrNull()
        } ?: ProviderType.OPENAI_COMPAT
    }
    val policyChips = remember(state.effectivePolicy, providerType) {
        state.effectivePolicy.summaryChips(providerType)
    }

    val visibleSummaries = remember(state.summaries, pendingDeleteIds) {
        if (pendingDeleteIds.isEmpty()) state.summaries
        else state.summaries.filterNot { it.id in pendingDeleteIds }
    }
    val visibleSearchResults = remember(state.searchResults, pendingDeleteIds) {
        if (pendingDeleteIds.isEmpty()) state.searchResults
        else state.searchResults.filterNot { it.id in pendingDeleteIds }
    }

    val latestWireTraceJson = state.latestWireTraceJson

    val handleRequestDelete: (ConversationSummary) -> Unit = { summary ->
        pendingDeleteIds = pendingDeleteIds + summary.id
        scope.launch {
            val result = snackbarHostState.showSnackbar(
                message = "已删除「${summary.title}」",
                actionLabel = "撤销",
                duration = SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed) {
                haptics.tick()
                pendingDeleteIds = pendingDeleteIds - summary.id
            } else {
                onDeleteConversation(summary.id)
                pendingDeleteIds = pendingDeleteIds - summary.id
            }
        }
    }

    val activeSystemPrompt = state.activeConversation?.systemPrompt.orEmpty()
    val hasSysPromptHeader = activeSystemPrompt.isNotBlank() || state.activePromptOverride.isCustomized
    val isResearchConversation = state.activeConversation?.isResearchMode == true
    val convCountByAssistant = remember(state.summaries) {
        state.summaries.groupingBy { it.assistantId }.eachCount()
    }

    val jumpToNode: (String) -> Unit = { targetNodeId ->
        val idxInItems = state.items.indexOfFirst { it.ownerNodeId == targetNodeId }
        if (idxInItems >= 0) {
            val listIndex = idxInItems + if (hasSysPromptHeader) 1 else 0
            interruptAutoScroll()
            highlightedNodeId = targetNodeId
            scope.launch {
                val distance = kotlin.math.abs(listIndex - listState.firstVisibleItemIndex)
                if (distance > 10) {
                    listState.scrollToItem(listIndex)
                } else {
                    listState.animateScrollToItem(listIndex)
                }
            }
        }
    }

    val currentTimelineNodeId = remember(showTimelinePanel, state.items, state.timelineEntries, hasSysPromptHeader) {
        if (!showTimelinePanel || state.timelineEntries.isEmpty() || state.items.isEmpty()) {
            null
        } else {
            val headerOffset = if (hasSysPromptHeader) 1 else 0
            val visible = listState.layoutInfo.visibleItemsInfo
            val anchorItemInfo = if (!listState.canScrollForward) {
                visible.lastOrNull()
            } else {
                val viewportFocusY = (listState.layoutInfo.viewportStartOffset + listState.layoutInfo.viewportEndOffset) / 3
                visible.firstOrNull { it.offset + it.size >= viewportFocusY } ?: visible.firstOrNull()
            }
            val dataIdx = ((anchorItemInfo?.index ?: listState.firstVisibleItemIndex) - headerOffset)
                .coerceIn(0, state.items.lastIndex)
            val ownerId = state.items.getOrNull(dataIdx)?.ownerNodeId
            state.timelineEntries.firstOrNull { entry ->
                entry.nodeId == ownerId || (ownerId != null && entry.assistantNodeId == ownerId)
            }?.nodeId ?: state.timelineEntries.lastOrNull()?.nodeId
        }
    }

    val modelPillInteraction = remember { MutableInteractionSource() }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = !showTimelinePanel,
        drawerContent = {
            ConversationDrawerContent(
                assistants = state.assistants,
                selectedAssistantId = state.selectedAssistantFilterId,
                summaries = visibleSummaries,
                searchQuery = state.searchQuery,
                searchResults = visibleSearchResults,
                activeConversationId = state.activeConversation?.id,
                onSelectAssistant = onSelectAssistant,
                onEditAssistant = { id ->
                    scope.launch { drawerState.close() }
                    onEditAssistant(id)
                },
                onSearchQueryChange = onSearchQueryChange,
                onNewConversation = {
                    onNewConversation()
                    scope.launch { drawerState.close() }
                },
                onNewResearchConversation = {
                    onNewResearchConversation()
                    scope.launch { drawerState.close() }
                },
                onSelectConversation = { id ->
                    onSelectConversation(id)
                    scope.launch { drawerState.close() }
                },
                onTogglePin = onTogglePin,
                onRenameConversation = onRenameConversation,
                onRegenerateTitle = onRegenerateTitle,
                onMoveConversation = onMoveConversation,
                onCopyConversation = onCopyConversation,
                onRequestDelete = handleRequestDelete,
                onOpenAssistants = {
                    scope.launch { drawerState.close() }
                    onOpenAssistants()
                },
                onOpenSearch = {
                    scope.launch { drawerState.close() }
                    onOpenSearch()
                },
                onOpenHome = {
                    scope.launch { drawerState.close() }
                    onOpenHome()
                },
                onOpenSettings = {
                    scope.launch { drawerState.close() }
                    onOpenSettings()
                }
            )
        }
    ) {
        Scaffold(
            modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    scrollBehavior = scrollBehavior,
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer
                    ),
                    navigationIcon = {
                        IconButton(onClick = { scope.launch { drawerState.open() } }) {
                            Icon(
                                painter = painterResource(R.drawable.ic_menu),
                                contentDescription = "打开菜单",
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    },
                    title = {
                        Surface(
                            onClick = {
                                haptics.tick()
                                showModelPicker = true
                            },
                            interactionSource = modelPillInteraction,
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
                            modifier = Modifier.pressScale(modelPillInteraction)
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 10.dp, end = 12.dp, top = 5.dp, bottom = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                BrandBadge(
                                    modelId = state.activeModel?.baseModelId,
                                    providerType = providerType,
                                    providerName = state.activeProvider?.name,
                                    size = 20.dp
                                )
                                Spacer(Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = state.activeModel?.displayName ?: "选择模型",
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = state.activeAssistant?.name ?: state.activeProvider?.name ?: "未配置服务商",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(Modifier.width(4.dp))
                                Icon(
                                    painter = painterResource(R.drawable.ic_expand_more),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = {
                                haptics.tick()
                                showPolicySheet = true
                            }
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_tune),
                                contentDescription = "请求策略",
                                tint = if (policyChips.isNotEmpty()) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Box {
                            IconButton(onClick = { showOverflowMenu = true }) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_more_vert),
                                    contentDescription = "更多选项",
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            DropdownMenu(
                                expanded = showOverflowMenu,
                                onDismissRequest = { showOverflowMenu = false }
                            ) {
                                if (state.timelineEntries.isNotEmpty()) {
                                    DropdownMenuItem(
                                        leadingIcon = {
                                            Icon(
                                                painter = painterResource(R.drawable.ic_toc),
                                                contentDescription = null,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        },
                                        text = { Text("对话时间轴") },
                                        onClick = {
                                            showOverflowMenu = false
                                            haptics.tick()
                                            showTimelinePanel = true
                                        }
                                    )
                                }
                                DropdownMenuItem(
                                    leadingIcon = {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_compress),
                                            contentDescription = null,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    },
                                    enabled = state.activeContextTurnCount > 0 && !state.isStreaming,
                                    text = { Text("压缩上下文") },
                                    onClick = {
                                        showOverflowMenu = false
                                        haptics.tick()
                                        showCompactionSheet = true
                                    }
                                )
                                DropdownMenuItem(
                                    leadingIcon = {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_edit),
                                            contentDescription = null,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    },
                                    text = { Text("本对话提示词与模块") },
                                    onClick = {
                                        showOverflowMenu = false
                                        haptics.tick()
                                        showSystemPromptDialog = true
                                    }
                                )
                                if (state.activeConversation != null) {
                                    DropdownMenuItem(
                                        leadingIcon = {
                                            Icon(
                                                painter = painterResource(R.drawable.ic_folder_open),
                                                contentDescription = null,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        },
                                        text = { Text("转移 / 复制到角色") },
                                        onClick = {
                                            showOverflowMenu = false
                                            haptics.tick()
                                            showTransferSheet = true
                                        }
                                    )
                                }
                                DropdownMenuItem(
                                    leadingIcon = {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_public),
                                            contentDescription = null,
                                            tint = if (isResearchConversation) MaterialTheme.colorScheme.tertiary
                                            else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    },
                                    text = {
                                        Text(
                                            if (isResearchConversation) "退出深度研究模式" else "切换为深度研究模式",
                                            color = if (isResearchConversation) MaterialTheme.colorScheme.tertiary
                                            else MaterialTheme.colorScheme.onSurface
                                        )
                                    },
                                    onClick = {
                                        showOverflowMenu = false
                                        haptics.tick()
                                        onToggleResearchMode()
                                    }
                                )
                                DropdownMenuItem(
                                    leadingIcon = {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_info),
                                            contentDescription = null,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    },
                                    enabled = latestWireTraceJson != null,
                                    text = { Text("查看最近请求") },
                                    onClick = {
                                        showOverflowMenu = false
                                        haptics.tick()
                                        onInspectWire(latestWireTraceJson)
                                    }
                                )
                                DropdownMenuItem(
                                    leadingIcon = {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_edit_square),
                                            contentDescription = null,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    },
                                    text = { Text("新对话") },
                                    onClick = {
                                        showOverflowMenu = false
                                        haptics.confirm()
                                        onNewConversation()
                                    }
                                )
                                DropdownMenuItem(
                                    leadingIcon = {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_home),
                                            contentDescription = null,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    },
                                    text = { Text("返回主页") },
                                    onClick = {
                                        showOverflowMenu = false
                                        haptics.tick()
                                        onOpenHome()
                                    }
                                )
                            }
                        }
                    }
                )
            },
            bottomBar = {
                ChatComposerSection(
                    state = state,
                    providerType = providerType,
                    enterToSend = enterToSend,
                    appWebSearchMode = appWebSearchMode,
                    appWebSearchEngineLabel = appWebSearchEngineLabel,
                    onSelectAppWebSearchMode = onSelectAppWebSearchMode,
                    onOpenWebSearchSettings = onOpenWebSearchSettings,
                    snackbarHostState = snackbarHostState,
                    onSavePolicy = onSavePolicy,
                    onOpenModelPicker = { showModelPicker = true },
                    onOpenPolicy = { showPolicySheet = true },
                    onOpenCompact = { showCompactionSheet = true },
                    onSendMessage = { text, attachments ->
                        stickToBottom = true
                        userInterruptedCurrentStream = false
                        val gen = userInterruptGen
                        onSendMessage(text, attachments)
                        scope.launch {
                            withFrameNanos {}
                            scrollToBottomExact(gen)
                        }
                    },
                    onStop = onStopStreaming
                )
            }
        ) { innerPadding ->
            val swipeThresholdPx = with(LocalDensity.current) { 72.dp.toPx() }
            val slopPx = with(LocalDensity.current) { 12.dp.toPx() }
            val baseColorScheme = MaterialTheme.colorScheme
            val chatColorScheme = remember(chatBackgroundStyle, baseColorScheme) {
                resolveChatBackgroundColorScheme(chatBackgroundStyle, baseColorScheme)
            }
            val bgImage = if (chatBackgroundStyle == ChatBackgroundStyle.CUSTOM_IMAGE && chatBackgroundImagePath.isNotBlank()) {
                val cached = remember(chatBackgroundImagePath) { BackgroundStorage.getCached(chatBackgroundImagePath) }
                cached ?: produceState<ImageBitmap?>(null, chatBackgroundImagePath) {
                    value = BackgroundStorage.load(chatBackgroundImagePath)
                }.value
            } else null

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .background(
                        if (chatBackgroundStyle == ChatBackgroundStyle.CUSTOM_IMAGE) Color.Black
                        else chatColorScheme.background
                    )
                    .pointerInput(state.timelineEntries.isNotEmpty(), showTimelinePanel) {
                        if (state.timelineEntries.isEmpty() || showTimelinePanel) return@pointerInput
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            var totalDx = 0f
                            var totalDy = 0f
                            var decidedLeft = false
                            var triggered = false
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) break
                                val delta = change.positionChange()
                                totalDx += delta.x
                                totalDy += delta.y

                                if (!decidedLeft) {
                                    // Abort immediately on right swipe (let ModalNavigationDrawer open!)
                                    // or vertical scroll (let LazyColumn scroll!)
                                    if (totalDx > slopPx) return@awaitEachGesture
                                    if (kotlin.math.abs(totalDy) > slopPx && kotlin.math.abs(totalDy) > kotlin.math.abs(totalDx)) {
                                        return@awaitEachGesture
                                    }
                                    if (totalDx < -slopPx && kotlin.math.abs(totalDx) > kotlin.math.abs(totalDy) * 1.25f) {
                                        decidedLeft = true
                                    }
                                }

                                if (decidedLeft) {
                                    change.consume()
                                    if (!triggered && totalDx <= -swipeThresholdPx) {
                                        triggered = true
                                        haptics.tick()
                                        showTimelinePanel = true
                                        return@awaitEachGesture
                                    }
                                }
                            }
                        }
                    }
            ) {
                if (bgImage != null) {
                    val imgMod = if (chatBackgroundBlur > 0f && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        Modifier.fillMaxSize().blur(chatBackgroundBlur.dp)
                    } else {
                        Modifier.fillMaxSize()
                    }
                    Image(
                        bitmap = bgImage,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = imgMod
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = chatBackgroundDim.coerceIn(0.15f, 0.85f)))
                    )
                }
                MaterialTheme(colorScheme = chatColorScheme) {
                Column(modifier = Modifier.fillMaxSize()) {
                    if (isResearchConversation) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f),
                                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_public),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "深度研究 · ${appWebSearchEngineLabel.ifBlank { "内置检索" }}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Surface(
                                        onClick = {
                                            haptics.tick()
                                            onOpenWebSearchSettings()
                                        },
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                                    ) {
                                        Text(
                                            text = "配置",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            haptics.tick()
                                            onToggleResearchMode()
                                        },
                                        modifier = Modifier.size(22.dp)
                                    ) {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_close),
                                            contentDescription = "退出深度研究模式",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                if (state.items.isEmpty()) {
                    EmptyChatState(
                        modifier = Modifier.fillMaxSize(),
                        assistantName = state.activeAssistant?.name ?: "默认助手",
                        assistantDescription = state.activeAssistant?.description.orEmpty(),
                        assistantAvatarPath = state.activeAssistant?.avatarPath,
                        modelName = state.activeModel?.displayName ?: "选择模型",
                        modelId = state.activeModel?.baseModelId,
                        providerType = providerType,
                        providerName = state.activeProvider?.name ?: "未配置服务商",
                        policyChips = policyChips,
                        hasApiKey = state.activeProvider?.apiKey?.isNotBlank() == true,
                        onOpenModelPicker = { showModelPicker = true },
                        onOpenSettings = onOpenSettings,
                        onOpenPolicy = { showPolicySheet = true }
                    )
                } else {
                    val lastUserNodeId = remember(state.items) {
                        state.items.lastOrNull { it is ChatListItem.UserBubble }?.ownerNodeId
                    }
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .widthIn(max = 680.dp)
                            .fillMaxSize()
                            .align(Alignment.TopCenter)
                            .pointerInput(Unit) {
                                awaitPointerEventScope {
                                    while (true) {
                                        val event = awaitPointerEvent(PointerEventPass.Initial)
                                        isUserPointerDown = event.changes.any { it.pressed }
                                    }
                                }
                            }
                            .nestedScroll(userScrollMonitor),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (hasSysPromptHeader) {
                            item(key = "sys_prompt_chip", contentType = "sys_prompt") {
                                val badge = state.activePromptOverride.summaryBadge()
                                val chipLabel = when {
                                    badge != null && activeSystemPrompt.isBlank() -> "本对话提示词 · $badge"
                                    badge != null -> "$badge · ${activeSystemPrompt.lineSequence().firstOrNull().orEmpty()}"
                                    else -> activeSystemPrompt.lineSequence().firstOrNull().orEmpty()
                                }
                                AssistChip(
                                    onClick = {
                                        haptics.tick()
                                        showSystemPromptDialog = true
                                    },
                                    leadingIcon = {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_edit),
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = chipLabel,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    modifier = Modifier.animateItem(
                                        fadeInSpec = Motion.effectsDefault(),
                                        placementSpec = Motion.spatialDefault(),
                                        fadeOutSpec = Motion.effectsFast()
                                    )
                                )
                            }
                        }

                        items(
                            items = state.items,
                            key = { it.stableKey },
                            contentType = { it.contentType }
                        ) { item ->
                            // Avoid animateItem placement animations so reading scroll anchors never drift
                            val itemMod = Modifier
                            val isHighlighted = highlightedNodeId != null && item.ownerNodeId == highlightedNodeId
                            when (item) {
                                is ChatListItem.UserBubble -> UserBubbleView(
                                    text = item.text,
                                    attachments = item.attachments,
                                    isBookmarked = item.isBookmarked,
                                    highlighted = isHighlighted,
                                    showQuickEdit = item.nodeId == lastUserNodeId && !state.isStreaming,
                                    onQuickEdit = {
                                        editingTarget = MessageActionTarget(
                                            nodeId = item.nodeId,
                                            variantId = item.variantId,
                                            isUser = true,
                                            text = item.text,
                                            isBookmarked = item.isBookmarked,
                                            attachmentCount = item.attachments.size
                                        )
                                    },
                                    onLongClick = {
                                        actionTarget = MessageActionTarget(
                                            nodeId = item.nodeId,
                                            variantId = item.variantId,
                                            isUser = true,
                                            text = item.text,
                                            isBookmarked = item.isBookmarked,
                                            attachmentCount = item.attachments.size
                                        )
                                    },
                                    modifier = itemMod
                                )
                                is ChatListItem.CompactionBlock -> CompactionCardView(
                                    text = item.text,
                                    isStreaming = item.isStreaming,
                                    highlighted = isHighlighted,
                                    onEdit = { editingCompaction = item.variantId to item.text },
                                    onDelete = { onDeleteNode(item.nodeId) },
                                    modifier = itemMod
                                )
                                is ChatListItem.AssistantHeader -> AssistantHeaderView(
                                    modelLabel = item.modelLabel,
                                    isStreaming = item.isStreaming,
                                    isBookmarked = item.isBookmarked,
                                    providerType = item.providerType,
                                    providerName = item.providerName,
                                    indicatorSkin = streamingIndicatorSkin,
                                    onLongClick = {
                                        val footer = currentItemsRef.filterIsInstance<ChatListItem.AssistantFooter>()
                                            .firstOrNull { it.nodeId == item.nodeId }
                                        actionTarget = MessageActionTarget(
                                            nodeId = item.nodeId,
                                            variantId = item.variantId,
                                            isUser = false,
                                            text = footer?.plainText.orEmpty(),
                                            isBookmarked = item.isBookmarked,
                                            wireTraceJson = footer?.wireTraceJson
                                        )
                                    },
                                    modifier = itemMod
                                )
                                is ChatListItem.ThinkingBlock -> ThinkingCardView(
                                    text = item.text,
                                    isStreaming = item.isStreaming,
                                    modelId = item.modelId,
                                    providerType = item.providerType,
                                    providerName = item.providerName,
                                    indicatorSkin = streamingIndicatorSkin,
                                    modifier = itemMod
                                )
                                is ChatListItem.MarkdownBlockItem -> {
                                    val blockMod = if (item.isStreamingTail && streamingAnimStyle == StreamingAnimationStyle.SOFT_FADE) {
                                        val tailAlpha = remember(item.stableKey) { Animatable(0.55f) }
                                        LaunchedEffect(item.block) {
                                            tailAlpha.snapTo(0.68f)
                                            tailAlpha.animateTo(1f, animationSpec = tween(durationMillis = 180))
                                        }
                                        itemMod.graphicsLayer { alpha = tailAlpha.value }
                                    } else {
                                        itemMod
                                    }
                                    Column(modifier = blockMod) {
                                        MarkdownBlockView(block = item.block)
                                        if (item.isStreamingTail && streamingIndicatorSkin != StreamingIndicatorSkin.NONE) {
                                            StreamingLiveFrontierRow(
                                                skin = streamingIndicatorSkin,
                                                modelId = state.activeModel?.baseModelId,
                                                providerType = providerType,
                                                providerName = state.activeProvider?.name,
                                                label = "正在输出"
                                            )
                                        }
                                    }
                                }
                                is ChatListItem.ErrorBlock -> ErrorBannerView(
                                    message = item.message,
                                    isAnyStreaming = state.isStreaming,
                                    onRetry = { onRegenerateNode(item.nodeId) },
                                    modifier = itemMod
                                )
                                is ChatListItem.BlockedNotice -> BlockedNoticeCardView(
                                    reasonCode = item.reasonCode,
                                    providerLabel = item.providerLabel,
                                    stage = item.stage,
                                    detail = item.detail,
                                    categories = item.categories,
                                    hasWireTrace = !item.wireTraceJson.isNullOrBlank(),
                                    isAnyStreaming = state.isStreaming,
                                    onInspectResponse = {
                                        wireInspectorInitialTab = 1
                                        onInspectWire(item.wireTraceJson)
                                    },
                                    onRetry = { onRegenerateNode(item.nodeId) },
                                    modifier = itemMod
                                )
                                is ChatListItem.ResearchLogCard -> ResearchLogCardView(
                                    rounds = item.rounds,
                                    backendLabel = item.backendLabel,
                                    steps = item.steps,
                                    totalSources = item.totalSources,
                                    liveStatus = item.liveStatus,
                                    modifier = itemMod
                                )
                                is ChatListItem.CitationsCard -> CitationsCardView(
                                    queries = item.queries,
                                    sources = item.sources,
                                    engine = item.engine,
                                    modifier = itemMod
                                )
                                is ChatListItem.AssistantFooter -> AssistantFooterView(
                                    item = item,
                                    isAnyStreaming = state.isStreaming,
                                    showUsageBar = showUsageBar,
                                    showDetailedMetrics = showDetailedMetrics,
                                    onRegenerate = { onRegenerateNode(item.nodeId) },
                                    onSwitchVariant = { idx -> onSwitchVariant(item.nodeId, idx) },
                                    onToggleBookmark = { onToggleBookmark(item.nodeId, item.isBookmarked) },
                                    onOpenActions = {
                                        actionTarget = MessageActionTarget(
                                            nodeId = item.nodeId,
                                            variantId = item.variantId,
                                            isUser = false,
                                            text = item.plainText,
                                            isBookmarked = item.isBookmarked,
                                            wireTraceJson = item.wireTraceJson
                                        )
                                    },
                                    onInspectWire = { onInspectWire(item.wireTraceJson) },
                                    modifier = itemMod
                                )
                            }
                        }
                    }

                    // Scroll-to-bottom FAB when user scrolls up
                    androidx.compose.animation.AnimatedVisibility(
                        visible = !isAtBottom,
                        enter = scaleIn(Motion.expressiveFast()) + fadeIn(Motion.effectsFast()),
                        exit = scaleOut(Motion.expressiveFast()) + fadeOut(Motion.effectsFast()),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 16.dp, bottom = 12.dp)
                    ) {
                        SmallFloatingActionButton(
                            onClick = {
                                haptics.tick()
                                stickToBottom = true
                                userInterruptedCurrentStream = false
                                val gen = userInterruptGen
                                scope.launch {
                                    scrollToBottomExact(gen)
                                }
                            },
                            shape = CircleShape,
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            elevation = FloatingActionButtonDefaults.elevation(
                                defaultElevation = 2.dp,
                                pressedElevation = 1.dp
                            ),
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_keyboard_arrow_down),
                                contentDescription = "回到底部",
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
                }
                }
                }
            }
        }
    }

    if (showModelPicker) {
        ModelPickerSheet(
            providers = state.providers,
            models = state.models,
            activeProvider = state.activeProvider,
            activeModel = state.activeModel,
            onSelectModel = onSelectModel,
            onToggleFavorite = onToggleModelFavorite,
            onManageProviders = onOpenSettings,
            onDismiss = { showModelPicker = false }
        )
    }

    if (showPolicySheet) {
        PolicyBottomSheet(
            activeProvider = state.activeProvider,
            activeModel = state.activeModel,
            currentPolicy = state.sessionPolicyOverride,
            onSavePolicy = onSavePolicy,
            onDismiss = { showPolicySheet = false }
        )
    }

    if (showSystemPromptDialog) {
        SystemPromptDialog(
            initialPrompt = state.activeConversation?.systemPrompt.orEmpty(),
            initialOverride = state.activePromptOverride,
            assistant = state.activeAssistant,
            allModules = state.promptModules,
            assistantModuleIds = state.activeAssistantModuleIds,
            onSave = onSavePromptConfig,
            onDismiss = { showSystemPromptDialog = false }
        )
    }

    if (showTransferSheet && state.activeConversation != null) {
        val conv = state.activeConversation
        TransferConversationSheet(
            conversationTitle = conv.title,
            currentAssistantId = conv.assistantId,
            assistants = state.assistants,
            convCountByAssistant = convCountByAssistant,
            onConfirmMove = { targetAssistantId ->
                onMoveConversation(conv.id, targetAssistantId)
            },
            onConfirmCopy = { targetAssistantId, keepOverride ->
                onCopyConversation(conv.id, targetAssistantId, keepOverride)
            },
            onDismiss = { showTransferSheet = false }
        )
    }

    RightTimelineOverlay(
        visible = showTimelinePanel,
        entries = state.timelineEntries,
        currentEntryNodeId = currentTimelineNodeId,
        onJumpToNode = jumpToNode,
        onJumpTop = {
            interruptAutoScroll()
            scope.launch { listState.animateScrollToItem(0) }
        },
        onJumpBottom = {
            stickToBottom = true
            userInterruptedCurrentStream = false
            val gen = userInterruptGen
            scope.launch {
                scrollToBottomExact(gen)
            }
        },
        onDismiss = { showTimelinePanel = false }
    )

    actionTarget?.let { target ->
        MessageActionsSheet(
            target = target,
            isAnyStreaming = state.isStreaming,
            onEdit = { editingTarget = target },
            onRegenerate = if (!target.isUser) ({ onRegenerateNode(target.nodeId) }) else null,
            onBranch = { onBranchFromNode(target.nodeId) },
            onToggleBookmark = { onToggleBookmark(target.nodeId, target.isBookmarked) },
            onCopy = {
                scope.launch {
                    clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("OnlyChat", target.text)))
                }
            },
            onShare = { shareText(target.text) },
            onInspectWire = if (!target.wireTraceJson.isNullOrBlank()) {
                { onInspectWire(target.wireTraceJson) }
            } else null,
            onDelete = { onDeleteNode(target.nodeId) },
            onDismiss = { actionTarget = null }
        )
    }

    editingTarget?.let { target ->
        EditMessageDialog(
            target = target,
            isAnyStreaming = state.isStreaming,
            onSaveOnly = { updated -> onEditMessage(target.variantId, updated) },
            onSaveAndResend = { updated -> onEditUserAndResend(target.nodeId, target.variantId, updated) },
            onBranchAndResend = { updated -> onBranchAndEditUser(target.nodeId, updated) },
            onDismiss = { editingTarget = null }
        )
    }

    if (showCompactionSheet) {
        CompactionSheet(
            defaultPrompt = defaultCompactPrompt,
            activeTurnsCount = state.activeContextTurnCount,
            providers = state.providers,
            models = state.models,
            initialProvider = state.activeProvider,
            initialModel = state.activeModel,
            onStartCompact = onCompactContext,
            onDismiss = { showCompactionSheet = false }
        )
    }

    editingCompaction?.let { (variantId, text) ->
        EditCompactionDialog(
            initialText = text,
            onSave = { updated -> onEditCompaction(variantId, updated) },
            onDismiss = { editingCompaction = null }
        )
    }

    state.inspectingWireTrace?.let { trace ->
        WireInspectorSheet(
            trace = trace,
            initialTab = wireInspectorInitialTab,
            onDismiss = {
                wireInspectorInitialTab = 0
                onCloseWireInspector()
            }
        )
    }
}

private fun resolveChatBackgroundColorScheme(
    style: ChatBackgroundStyle,
    base: androidx.compose.material3.ColorScheme
): androidx.compose.material3.ColorScheme {
    return when (style) {
        ChatBackgroundStyle.FOLLOW_THEME -> base
        ChatBackgroundStyle.PURE_BLACK -> base.copy(
            background = Color.Black,
            surface = Color.Black,
            onSurface = Color(0xFFF2F2F5),
            onSurfaceVariant = Color(0xFFA8ABB3),
            surfaceContainerLowest = Color.Black,
            surfaceContainerLow = Color(0xFF0D0D10),
            surfaceContainer = Color(0xFF141418),
            surfaceContainerHigh = Color(0xFF1C1C22),
            surfaceContainerHighest = Color(0xFF25252C),
            outlineVariant = Color(0xFF34343E)
        )
        ChatBackgroundStyle.HIGH_CONTRAST_DARK -> base.copy(
            background = Color(0xFF101114),
            surface = Color(0xFF101114),
            onSurface = Color(0xFFF4F5F7),
            onSurfaceVariant = Color(0xFFAEB3BC),
            surfaceContainerLowest = Color(0xFF0B0C0E),
            surfaceContainerLow = Color(0xFF15171C),
            surfaceContainer = Color(0xFF1A1C22),
            surfaceContainerHigh = Color(0xFF22252C),
            surfaceContainerHighest = Color(0xFF2B2F38),
            outlineVariant = Color(0xFF3A3F4B)
        )
        ChatBackgroundStyle.HIGH_CONTRAST_LIGHT -> base.copy(
            background = Color(0xFFFAF7F0),
            surface = Color(0xFFFAF7F0),
            onSurface = Color(0xFF141414),
            onSurfaceVariant = Color(0xFF4E4C47),
            surfaceContainerLowest = Color(0xFFFFFFFF),
            surfaceContainerLow = Color(0xFFF4EFE4),
            surfaceContainer = Color(0xFFECE7DC),
            surfaceContainerHigh = Color(0xFFE3DDD0),
            surfaceContainerHighest = Color(0xFFDAD3C5),
            outlineVariant = Color(0xFFC4BCAE)
        )
        ChatBackgroundStyle.SLATE_READER -> base.copy(
            background = Color(0xFF171B20),
            surface = Color(0xFF171B20),
            onSurface = Color(0xFFEAEFF2),
            onSurfaceVariant = Color(0xFFA2AEB8),
            surfaceContainerLowest = Color(0xFF111519),
            surfaceContainerLow = Color(0xFF1C2127),
            surfaceContainer = Color(0xFF21272E),
            surfaceContainerHigh = Color(0xFF282F38),
            surfaceContainerHighest = Color(0xFF313944),
            outlineVariant = Color(0xFF3E4856)
        )
        ChatBackgroundStyle.CUSTOM_IMAGE -> base.copy(
            background = Color.Transparent,
            surface = Color.Transparent,
            onSurface = Color(0xFFF4F5F7),
            onSurfaceVariant = Color(0xFFC8CCD4),
            surfaceContainerLowest = Color(0xD90E1015),
            surfaceContainerLow = Color(0xD9151820),
            surfaceContainer = Color(0xD91A1E27),
            surfaceContainerHigh = Color(0xD9202530),
            surfaceContainerHighest = Color(0xDC1F222A),
            outlineVariant = Color(0x66FFFFFF)
        )
    }
}

/**
 * Isolated composer wrapper so typing into the TextField and managing pending
 * attachments ONLY recomposes the composer, never the message LazyColumn or TopAppBar.
 */
@Composable
private fun ChatComposerSection(
    state: ChatUiState,
    providerType: ProviderType,
    enterToSend: Boolean,
    appWebSearchMode: WebSearchMode,
    appWebSearchEngineLabel: String,
    onSelectAppWebSearchMode: (WebSearchMode) -> Unit,
    onOpenWebSearchSettings: () -> Unit,
    snackbarHostState: SnackbarHostState,
    onSavePolicy: (ApiPolicy) -> Unit,
    onOpenModelPicker: () -> Unit,
    onOpenPolicy: () -> Unit,
    onOpenCompact: () -> Unit,
    onSendMessage: (String, List<MessagePart.Attachment>) -> Unit,
    onStop: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    var inputText by rememberSaveable { mutableStateOf("") }
    var pendingAttachments by remember { mutableStateOf<List<MessagePart.Attachment>>(emptyList()) }

    val importPickedUris: (List<android.net.Uri>) -> Unit = { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                val added = mutableListOf<MessagePart.Attachment>()
                var failed = 0
                for (uri in uris) {
                    AttachmentStorage.importFromUri(context, uri)
                        .onSuccess { added += it }
                        .onFailure { failed++ }
                }
                if (added.isNotEmpty()) {
                    pendingAttachments = pendingAttachments + added
                    haptics.confirm()
                }
                if (failed > 0) {
                    snackbarHostState.showSnackbar("有 $failed 个附件导入失败")
                }
            }
        }
    }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris -> importPickedUris(uris) }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris -> importPickedUris(uris) }

    val p = state.sessionPolicyOverride
    val eff = state.effectivePolicy
    val thinkingLevel = remember(eff, providerType) {
        ThinkingSliderLevel.fromPolicy(eff, providerType)
    }
    val nativeWebActive = when (providerType) {
        ProviderType.OPENROUTER -> eff.openRouter.webSearch
        ProviderType.NANOGPT -> eff.nanoGpt.online
        ProviderType.GOOGLE_AI_STUDIO -> eff.gemini.googleSearch
        ProviderType.OPENAI_COMPAT -> false
    }
    val effectiveWebMode = when {
        state.activeConversation?.isResearchMode == true -> WebSearchMode.DEEP_RESEARCH
        appWebSearchMode == WebSearchMode.DEEP_RESEARCH -> WebSearchMode.DEEP_RESEARCH
        appWebSearchMode == WebSearchMode.APP_BUILTIN -> WebSearchMode.APP_BUILTIN
        nativeWebActive -> WebSearchMode.PROVIDER_NATIVE
        else -> WebSearchMode.OFF
    }
    val webActive = effectiveWebMode != WebSearchMode.OFF
    val routingLabel = when (providerType) {
        ProviderType.OPENROUTER -> when (eff.openRouter.suffix) {
            OpenRouterSuffix.NONE -> "路由"
            OpenRouterSuffix.FLOOR -> "便宜 :floor"
            OpenRouterSuffix.NITRO -> "极速 :nitro"
            OpenRouterSuffix.EXACTO -> "质量 :exacto"
        }
        ProviderType.NANOGPT -> when (eff.nanoGpt.routingSuffix) {
            NanoGptRoutingSuffix.NONE -> "路由"
            NanoGptRoutingSuffix.FLOOR -> "便宜 :floor"
            NanoGptRoutingSuffix.FAST -> "快 :fast"
            else -> eff.nanoGpt.routingSuffix.label
        }
        else -> null
    }
    val routingActive = when (providerType) {
        ProviderType.OPENROUTER -> eff.openRouter.suffix != OpenRouterSuffix.NONE
        ProviderType.NANOGPT -> eff.nanoGpt.routingSuffix != NanoGptRoutingSuffix.NONE
        else -> false
    }

    ChatComposer(
        inputText = inputText,
        onInputChange = { inputText = it },
        isStreaming = state.isStreaming,
        enterToSend = enterToSend,
        modelName = state.activeModel?.displayName ?: "选择模型",
        modelId = state.activeModel?.baseModelId,
        providerType = providerType,
        providerName = state.activeProvider?.name,
        thinkingLevel = thinkingLevel,
        onSelectThinkingLevel = { nextLevel ->
            onSavePolicy(ThinkingSliderLevel.applyToPolicy(p, nextLevel, providerType))
        },
        onApplyCustomThinking = { raw ->
            val v = raw.trim()
            val updated = when (providerType) {
                ProviderType.GOOGLE_AI_STUDIO -> {
                    val budget = v.toIntOrNull()
                    if (budget != null) {
                        p.copy(
                            autoMinThinking = false,
                            gemini = p.gemini.copy(
                                thinkingMode = GeminiThinkingMode.BUDGET,
                                thinkingBudget = budget
                            )
                        )
                    } else {
                        p.copy(
                            autoMinThinking = false,
                            gemini = p.gemini.copy(
                                thinkingMode = GeminiThinkingMode.LEVEL,
                                thinkingLevel = v.lowercase()
                            )
                        )
                    }
                }
                ProviderType.NANOGPT -> p.copy(
                    autoMinThinking = false,
                    nanoGpt = p.nanoGpt.copy(reasoningEffort = v)
                )
                ProviderType.OPENROUTER,
                ProviderType.OPENAI_COMPAT -> p.copy(
                    autoMinThinking = false,
                    openRouter = p.openRouter.copy(reasoningEffort = v)
                )
            }
            onSavePolicy(updated)
        },
        webSearchActive = webActive,
        webSearchMode = effectiveWebMode,
        webSearchEngineLabel = appWebSearchEngineLabel,
        onSelectWebSearchMode = { targetMode ->
            when (targetMode) {
                WebSearchMode.OFF -> {
                    onSelectAppWebSearchMode(WebSearchMode.OFF)
                    if (nativeWebActive) {
                        val cleared = when (providerType) {
                            ProviderType.OPENROUTER -> p.copy(openRouter = p.openRouter.copy(webSearch = false))
                            ProviderType.NANOGPT -> p.copy(nanoGpt = p.nanoGpt.copy(online = false))
                            ProviderType.GOOGLE_AI_STUDIO -> p.copy(gemini = p.gemini.copy(googleSearch = false))
                            ProviderType.OPENAI_COMPAT -> p
                        }
                        onSavePolicy(cleared)
                    }
                }
                WebSearchMode.PROVIDER_NATIVE -> {
                    onSelectAppWebSearchMode(WebSearchMode.PROVIDER_NATIVE)
                    val enabled = when (providerType) {
                        ProviderType.OPENROUTER -> p.copy(openRouter = p.openRouter.copy(webSearch = true))
                        ProviderType.NANOGPT -> p.copy(nanoGpt = p.nanoGpt.copy(online = true))
                        ProviderType.GOOGLE_AI_STUDIO -> p.copy(gemini = p.gemini.copy(googleSearch = true))
                        ProviderType.OPENAI_COMPAT -> p
                    }
                    onSavePolicy(enabled)
                }
                WebSearchMode.APP_BUILTIN,
                WebSearchMode.DEEP_RESEARCH -> {
                    onSelectAppWebSearchMode(targetMode)
                    if (nativeWebActive) {
                        val cleared = when (providerType) {
                            ProviderType.OPENROUTER -> p.copy(openRouter = p.openRouter.copy(webSearch = false))
                            ProviderType.NANOGPT -> p.copy(nanoGpt = p.nanoGpt.copy(online = false))
                            ProviderType.GOOGLE_AI_STUDIO -> p.copy(gemini = p.gemini.copy(googleSearch = false))
                            ProviderType.OPENAI_COMPAT -> p
                        }
                        onSavePolicy(cleared)
                    }
                }
            }
        },
        onOpenWebSearchSettings = onOpenWebSearchSettings,
        onToggleWebSearch = {
            val next = when (providerType) {
                ProviderType.OPENROUTER -> p.copy(openRouter = p.openRouter.copy(webSearch = !nativeWebActive))
                ProviderType.NANOGPT -> p.copy(nanoGpt = p.nanoGpt.copy(online = !nativeWebActive))
                ProviderType.GOOGLE_AI_STUDIO -> p.copy(gemini = p.gemini.copy(googleSearch = !nativeWebActive))
                ProviderType.OPENAI_COMPAT -> p
            }
            onSavePolicy(next)
        },
        routingLabel = routingLabel,
        routingActive = routingActive,
        onCycleRouting = if (routingLabel != null) {
            {
                val next = when (providerType) {
                    ProviderType.OPENROUTER -> {
                        val s = when (eff.openRouter.suffix) {
                            OpenRouterSuffix.NONE -> OpenRouterSuffix.FLOOR
                            OpenRouterSuffix.FLOOR -> OpenRouterSuffix.NITRO
                            else -> OpenRouterSuffix.NONE
                        }
                        p.copy(openRouter = p.openRouter.copy(suffix = s))
                    }
                    ProviderType.NANOGPT -> {
                        val s = when (eff.nanoGpt.routingSuffix) {
                            NanoGptRoutingSuffix.NONE -> NanoGptRoutingSuffix.FLOOR
                            NanoGptRoutingSuffix.FLOOR -> NanoGptRoutingSuffix.FAST
                            else -> NanoGptRoutingSuffix.NONE
                        }
                        p.copy(nanoGpt = p.nanoGpt.copy(routingSuffix = s))
                    }
                    else -> p
                }
                onSavePolicy(next)
            }
        } else null,
        canCompact = state.activeContextTurnCount > 0 && !state.isStreaming,
        pendingAttachments = pendingAttachments,
        onPickImages = { imagePickerLauncher.launch(arrayOf("image/*")) },
        onPickFiles = { filePickerLauncher.launch(arrayOf("*/*")) },
        onRemoveAttachment = { target ->
            pendingAttachments = pendingAttachments.filterNot { it.uriPath == target.uriPath }
            AttachmentStorage.deleteFile(target.uriPath)
        },
        onOpenModelPicker = onOpenModelPicker,
        onOpenPolicy = onOpenPolicy,
        onOpenCompact = onOpenCompact,
        onSend = {
            val toSend = inputText
            val toAttach = pendingAttachments
            inputText = ""
            pendingAttachments = emptyList()
            onSendMessage(toSend, toAttach)
        },
        onStop = onStop
    )
}
