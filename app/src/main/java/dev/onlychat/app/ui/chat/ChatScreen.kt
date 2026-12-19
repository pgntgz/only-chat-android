package dev.onlychat.app.ui.chat

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.onlychat.app.R
import dev.onlychat.app.data.model.ProviderType
import dev.onlychat.app.ui.inspector.WireInspectorSheet
import dev.onlychat.app.ui.markdown.MarkdownBlockView
import dev.onlychat.app.ui.policy.PolicyBottomSheet
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    state: ChatUiState,
    onSelectConversation: (String) -> Unit,
    onNewConversation: () -> Unit,
    onDeleteConversation: (String) -> Unit,
    onTogglePin: (String, Boolean) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSendMessage: (String) -> Unit,
    onStopStreaming: () -> Unit,
    onRegenerateNode: (String) -> Unit,
    onSwitchVariant: (String, Int) -> Unit,
    onSelectModel: (dev.onlychat.app.data.db.ProviderEntity, dev.onlychat.app.data.db.ModelPresetEntity) -> Unit,
    onSavePolicy: (dev.onlychat.app.data.model.ApiPolicy) -> Unit,
    onSaveSystemPrompt: (String) -> Unit,
    onInspectWire: (String?) -> Unit,
    onCloseWireInspector: () -> Unit,
    onClearBanner: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val snackbarHostState = remember { SnackbarHostState() }

    var inputText by rememberSaveable { mutableStateOf("") }
    var showPolicySheet by remember { mutableStateOf(false) }

    LaunchedEffect(state.statusBanner) {
        state.statusBanner?.let {
            snackbarHostState.showSnackbar(it)
            onClearBanner()
        }
    }

    // Smoothly scroll to bottom when new items arrive during streaming
    LaunchedEffect(state.items.size, state.isStreaming) {
        if (state.isStreaming && state.items.isNotEmpty()) {
            listState.animateScrollToItem(state.items.lastIndex)
        }
    }

    val providerType = state.activeProvider?.let {
        runCatching { ProviderType.valueOf(it.type) }.getOrNull()
    } ?: ProviderType.OPENAI_COMPAT

    val policyChips = remember(state.effectivePolicy, providerType) {
        state.effectivePolicy.summaryChips(providerType)
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(modifier = Modifier.width(300.dp)) {
                Column(modifier = Modifier.fillMaxHeight()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "OnlyChat",
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.weight(1f)
                        )
                        FilledIconButton(
                            onClick = {
                                onNewConversation()
                                scope.launch { drawerState.close() }
                            },
                            modifier = Modifier.size(38.dp)
                        ) {
                            Icon(painterResource(R.drawable.ic_add), contentDescription = "新对话", modifier = Modifier.size(20.dp))
                        }
                    }

                    OutlinedTextField(
                        value = state.searchQuery,
                        onValueChange = onSearchQueryChange,
                        placeholder = { Text("搜索会话或全文...") },
                        leadingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null, modifier = Modifier.size(20.dp)) },
                        trailingIcon = {
                            if (state.searchQuery.isNotEmpty()) {
                                IconButton(onClick = { onSearchQueryChange("") }) {
                                    Icon(painterResource(R.drawable.ic_close), contentDescription = "清除", modifier = Modifier.size(18.dp))
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                    )

                    Spacer(Modifier.height(10.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    val listToShow = if (state.searchQuery.isBlank()) state.summaries else state.searchResults
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        if (listToShow.isEmpty()) {
                            item {
                                Text(
                                    text = if (state.searchQuery.isBlank()) "暂无会话" else "没有匹配的记录",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        }
                        items(listToShow, key = { it.id }) { summary ->
                            NavigationDrawerItem(
                                selected = state.activeConversation?.id == summary.id,
                                onClick = {
                                    onSelectConversation(summary.id)
                                    scope.launch { drawerState.close() }
                                },
                                label = {
                                    Column {
                                        Text(
                                            text = summary.title,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                        if (summary.preview.isNotBlank()) {
                                            Text(
                                                text = summary.preview,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                },
                                icon = if (summary.isPinned) {
                                    { Icon(painterResource(R.drawable.ic_push_pin), contentDescription = null, modifier = Modifier.size(16.dp)) }
                                } else null,
                                badge = {
                                    Row {
                                        IconButton(
                                            onClick = { onTogglePin(summary.id, summary.isPinned) },
                                            modifier = Modifier.size(30.dp)
                                        ) {
                                            Icon(
                                                painterResource(R.drawable.ic_push_pin),
                                                contentDescription = "置顶",
                                                tint = if (summary.isPinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }
                                        IconButton(
                                            onClick = { onDeleteConversation(summary.id) },
                                            modifier = Modifier.size(30.dp)
                                        ) {
                                            Icon(
                                                painterResource(R.drawable.ic_delete),
                                                contentDescription = "删除",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }
                                    }
                                }
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    NavigationDrawerItem(
                        selected = false,
                        onClick = {
                            scope.launch { drawerState.close() }
                            onOpenSettings()
                        },
                        icon = { Icon(painterResource(R.drawable.ic_settings), contentDescription = null) },
                        label = { Text("服务商与设置") },
                        modifier = Modifier.padding(8.dp)
                    )
                }
            }
        }
    ) {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    navigationIcon = {
                        IconButton(onClick = { scope.launch { drawerState.open() } }) {
                            Icon(painterResource(R.drawable.ic_menu), contentDescription = "打开菜单")
                        }
                    },
                    title = {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.clickable { showPolicySheet = true }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = state.activeModel?.displayName ?: "选择模型",
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = state.activeProvider?.name ?: "未配置服务商",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                                Spacer(Modifier.width(4.dp))
                                Icon(
                                    painterResource(R.drawable.ic_expand_more),
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    },
                    actions = {
                        IconButton(onClick = { showPolicySheet = true }) {
                            Icon(painterResource(R.drawable.ic_tune), contentDescription = "API 策略")
                        }
                        IconButton(onClick = onNewConversation) {
                            Icon(painterResource(R.drawable.ic_add), contentDescription = "新对话")
                        }
                    }
                )
            },
            bottomBar = {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    tonalElevation = 2.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .imePadding()
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        // Active policy chips row (quick API-policy visibility)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AssistChip(
                                onClick = { showPolicySheet = true },
                                leadingIcon = {
                                    Icon(
                                        painterResource(R.drawable.ic_tune),
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = { Text("策略", style = MaterialTheme.typography.labelSmall) }
                            )
                            policyChips.forEach { chipText ->
                                AssistChip(
                                    onClick = { showPolicySheet = true },
                                    label = { Text(chipText, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }

                        Spacer(Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = inputText,
                                onValueChange = { inputText = it },
                                placeholder = { Text("输入消息…") },
                                maxLines = 6,
                                shape = RoundedCornerShape(24.dp),
                                modifier = Modifier.weight(1f)
                            )
                            if (state.isStreaming) {
                                FilledIconButton(
                                    onClick = onStopStreaming,
                                    shape = CircleShape,
                                    colors = IconButtonDefaults.filledIconButtonColors(
                                        containerColor = MaterialTheme.colorScheme.errorContainer,
                                        contentColor = MaterialTheme.colorScheme.onErrorContainer
                                    ),
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(painterResource(R.drawable.ic_stop), contentDescription = "停止生成")
                                }
                            } else {
                                FilledIconButton(
                                    onClick = {
                                        if (inputText.isNotBlank()) {
                                            val toSend = inputText
                                            inputText = ""
                                            onSendMessage(toSend)
                                        }
                                    },
                                    enabled = inputText.isNotBlank(),
                                    shape = CircleShape,
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(painterResource(R.drawable.ic_send), contentDescription = "发送")
                                }
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            if (state.items.isEmpty()) {
                EmptyChatState(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    hasApiKey = state.activeProvider?.apiKey?.isNotBlank() == true,
                    onOpenSettings = onOpenSettings,
                    onOpenPolicy = { showPolicySheet = true }
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(
                        items = state.items,
                        key = { it.stableKey },
                        contentType = { it.contentType }
                    ) { item ->
                        when (item) {
                            is ChatListItem.UserBubble -> UserBubbleView(item.text)
                            is ChatListItem.AssistantHeader -> AssistantHeaderView(item.modelLabel, item.isStreaming)
                            is ChatListItem.ThinkingBlock -> ThinkingCardView(item.text, item.isStreaming)
                            is ChatListItem.MarkdownBlockItem -> MarkdownBlockView(item.block)
                            is ChatListItem.ErrorBlock -> ErrorBannerView(item.message)
                            is ChatListItem.AssistantFooter -> AssistantFooterView(
                                item = item,
                                isAnyStreaming = state.isStreaming,
                                onRegenerate = { onRegenerateNode(item.nodeId) },
                                onSwitchVariant = { idx -> onSwitchVariant(item.nodeId, idx) },
                                onInspectWire = { onInspectWire(item.wireTraceJson) }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showPolicySheet) {
        PolicyBottomSheet(
            providers = state.providers,
            models = state.models,
            activeProvider = state.activeProvider,
            activeModel = state.activeModel,
            currentPolicy = state.sessionPolicyOverride,
            systemPrompt = state.activeConversation?.systemPrompt.orEmpty(),
            onSelectModel = onSelectModel,
            onSavePolicy = onSavePolicy,
            onSaveSystemPrompt = onSaveSystemPrompt,
            onDismiss = { showPolicySheet = false }
        )
    }

    state.inspectingWireTrace?.let { trace ->
        WireInspectorSheet(
            trace = trace,
            onDismiss = onCloseWireInspector
        )
    }
}

@Composable
private fun EmptyChatState(
    modifier: Modifier,
    hasApiKey: Boolean,
    onOpenSettings: () -> Unit,
    onOpenPolicy: () -> Unit
) {
    Column(
        modifier = modifier.padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text("OnlyChat", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(6.dp))
        Text(
            text = "极简纯聊天 · API 策略优先 · 无 Agent 干扰",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(20.dp))
        if (!hasApiKey) {
            TextButton(onClick = onOpenSettings) {
                Icon(painterResource(R.drawable.ic_key), contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("前往配置 API Key")
            }
        }
        TextButton(onClick = onOpenPolicy) {
            Icon(painterResource(R.drawable.ic_tune), contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("预设路由后缀与请求策略")
        }
    }
}

@Composable
private fun UserBubbleView(text: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.End
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp, 18.dp, 4.dp, 18.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.widthIn(max = 310.dp)
        ) {
            SelectionContainer {
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                )
            }
        }
    }
}

@Composable
private fun AssistantHeaderView(modelLabel: String, isStreaming: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = modelLabel,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
        if (isStreaming) {
            LinearProgressIndicator(
                modifier = Modifier
                    .width(42.dp)
                    .height(3.dp)
            )
        }
    }
}

@Composable
private fun ThinkingCardView(text: String, isStreaming: Boolean) {
    var expanded by rememberSaveable(text.hashCode()) { mutableStateOf(isStreaming) }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    painterResource(R.drawable.ic_psychology),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (isStreaming) "正在思考…" else "思考过程（点击${if (expanded) "收起" else "展开"}）",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    painterResource(if (expanded) R.drawable.ic_expand_less else R.drawable.ic_expand_more),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
            AnimatedVisibility(visible = expanded) {
                SelectionContainer {
                    Text(
                        text = text,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 10.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ErrorBannerView(message: String) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        SelectionContainer {
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.padding(12.dp)
            )
        }
    }
}

@Composable
private fun AssistantFooterView(
    item: ChatListItem.AssistantFooter,
    isAnyStreaming: Boolean,
    onRegenerate: () -> Unit,
    onSwitchVariant: (Int) -> Unit,
    onInspectWire: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    Column(modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (item.variantCount > 1) {
                IconButton(
                    onClick = { onSwitchVariant((item.variantIndex - 1).coerceAtLeast(0)) },
                    enabled = item.variantIndex > 0,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(painterResource(R.drawable.ic_chevron_left), contentDescription = "上一版本", modifier = Modifier.size(18.dp))
                }
                Text(
                    text = "${item.variantIndex + 1}/${item.variantCount}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                IconButton(
                    onClick = { onSwitchVariant((item.variantIndex + 1).coerceAtMost(item.variantCount - 1)) },
                    enabled = item.variantIndex < item.variantCount - 1,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = "下一版本", modifier = Modifier.size(18.dp))
                }
            }

            IconButton(
                onClick = { clipboard.setText(AnnotatedString(item.plainText)) },
                modifier = Modifier.size(34.dp)
            ) {
                Icon(
                    painterResource(R.drawable.ic_copy),
                    contentDescription = "复制",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(17.dp)
                )
            }
            IconButton(
                onClick = onRegenerate,
                enabled = !isAnyStreaming,
                modifier = Modifier.size(34.dp)
            ) {
                Icon(
                    painterResource(R.drawable.ic_refresh),
                    contentDescription = "重新生成",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(17.dp)
                )
            }
            if (!item.wireTraceJson.isNullOrBlank()) {
                IconButton(
                    onClick = onInspectWire,
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        painterResource(R.drawable.ic_info),
                        contentDescription = "查看实际请求",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }

            item.usageSummary?.let { usage ->
                Spacer(Modifier.width(4.dp))
                Text(
                    text = usage,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}
