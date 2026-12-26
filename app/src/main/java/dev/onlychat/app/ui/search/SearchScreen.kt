package dev.onlychat.app.ui.search

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.onlychat.app.R
import dev.onlychat.app.data.db.AssistantEntity
import dev.onlychat.app.data.db.ConversationSummary
import dev.onlychat.app.data.repository.SearchQueryParser
import dev.onlychat.app.data.search.SearchIndexState
import dev.onlychat.app.data.search.SearchMatchTier
import dev.onlychat.app.ui.chat.SearchUiResult
import dev.onlychat.app.ui.common.RoleAvatar
import dev.onlychat.app.ui.common.rememberHaptics
import dev.onlychat.app.ui.markdown.TitleMarkdownFormatter
import dev.onlychat.app.ui.theme.Motion
import dev.onlychat.app.ui.theme.pressScale
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SearchScreen(
    assistants: List<AssistantEntity>,
    selectedAssistantId: String,
    allSummaries: List<ConversationSummary>,
    searchQuery: String,
    searchUiResults: List<SearchUiResult>,
    isSearching: Boolean,
    searchError: String?,
    searchIndexState: SearchIndexState = SearchIndexState(isReady = true),
    searchHistory: List<String> = emptyList(),
    onAddHistory: (String) -> Unit = {},
    onRemoveHistory: (String) -> Unit = {},
    onClearHistory: () -> Unit = {},
    onSearch: (query: String, assistantId: String?) -> Unit,
    onSelectConversation: (conversationId: String, targetNodeId: String?) -> Unit,
    onBack: () -> Unit
) {
    val haptics = rememberHaptics()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }
    var searchAllRoles by remember { mutableStateOf(true) }
    var localQuery by remember { mutableStateOf(searchQuery) }
    val dateFmt = remember { SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()) }

    val assistantById = remember(assistants) { assistants.associateBy { it.id } }
    val activeRoleName = assistantById[selectedAssistantId]?.name ?: "当前角色"
    val targetAssistantFilter = if (searchAllRoles) null else selectedAssistantId

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    LaunchedEffect(localQuery, targetAssistantFilter) {
        val trimmed = localQuery.trim()
        if (trimmed.isEmpty()) {
            onSearch("", targetAssistantFilter)
        } else {
            delay(180)
            onSearch(trimmed, targetAssistantFilter)
        }
    }

    val trimmedQuery = localQuery.trim()
    val queryTerms = remember(trimmedQuery) { SearchQueryParser.tokenize(trimmedQuery) }
    val querySynced = searchQuery == trimmedQuery

    val instantFallbackItems = remember(allSummaries, queryTerms, searchAllRoles, selectedAssistantId) {
        if (queryTerms.isEmpty()) {
            allSummaries
                .let { list -> if (searchAllRoles) list else list.filter { it.assistantId == selectedAssistantId } }
                .map { SearchUiResult(it, snippet = null) }
        } else {
            val lowerTerms = queryTerms.map { it.lowercase() }
            allSummaries
                .filter { (searchAllRoles || it.assistantId == selectedAssistantId) }
                .filter { s ->
                    val t = s.title.lowercase()
                    val p = s.preview.lowercase()
                    lowerTerms.all { term -> t.contains(term) || p.contains(term) }
                }
                .take(80)
                .map { SearchUiResult(it, snippet = null) }
        }
    }

    val showLoading = queryTerms.isNotEmpty() && (isSearching || !querySynced)
    val displayItems = if (queryTerms.isEmpty()) {
        instantFallbackItems
    } else if (querySynced && !isSearching) {
        searchUiResults
    } else {
        // Show instant title/preview hits while deep body search executes (never flash "0 条")
        instantFallbackItems
    }

    val highlightBg = MaterialTheme.colorScheme.primaryContainer
    val highlightFg = MaterialTheme.colorScheme.onPrimaryContainer

    Surface(
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        focusManager.clearFocus()
                        keyboardController?.hide()
                        onBack()
                    }
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_arrow_back),
                        contentDescription = "返回",
                        modifier = Modifier.size(24.dp)
                    )
                }

                TextField(
                    value = localQuery,
                    onValueChange = { localQuery = it },
                    placeholder = {
                        Text(
                            text = "搜索对话（空格分隔多关键词）…",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = {
                        Icon(
                            painter = painterResource(R.drawable.ic_search),
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    trailingIcon = {
                        AnimatedVisibility(
                            visible = localQuery.isNotEmpty(),
                            enter = fadeIn(Motion.effectsFast()),
                            exit = fadeOut(Motion.effectsFast())
                        ) {
                            IconButton(
                                onClick = {
                                    haptics.tick()
                                    localQuery = ""
                                }
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_close),
                                    contentDescription = "清除",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = {
                            if (trimmedQuery.isNotEmpty()) {
                                onAddHistory(trimmedQuery)
                                onSearch(trimmedQuery, targetAssistantFilter)
                            }
                            focusManager.clearFocus()
                            keyboardController?.hide()
                        }
                    ),
                    shape = CircleShape,
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                        .focusRequester(focusRequester)
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = searchAllRoles,
                    onClick = {
                        haptics.tick()
                        searchAllRoles = true
                    },
                    label = { Text("全部角色") }
                )
                FilterChip(
                    selected = !searchAllRoles,
                    onClick = {
                        haptics.tick()
                        searchAllRoles = false
                    },
                    label = {
                        Text(
                            text = activeRoleName,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = if (showLoading) "搜索中…" else "${displayItems.size} 条",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Recent search history chips (shown when query is empty)
            AnimatedVisibility(
                visible = queryTerms.isEmpty() && searchHistory.isNotEmpty(),
                enter = expandVertically(Motion.spatialFast()) + fadeIn(Motion.effectsFast()),
                exit = shrinkVertically(Motion.spatialFast()) + fadeOut(Motion.effectsFast())
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, bottom = 2.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_history),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.size(6.dp))
                        Text(
                            text = "最近搜索",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = {
                                haptics.tick()
                                onClearHistory()
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "清空",
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        searchHistory.forEach { term ->
                            InputChip(
                                selected = false,
                                onClick = {
                                    haptics.tick()
                                    localQuery = term
                                    onAddHistory(term)
                                },
                                label = {
                                    Text(
                                        text = term,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                trailingIcon = {
                                    IconButton(
                                        onClick = {
                                            haptics.tick()
                                            onRemoveHistory(term)
                                        },
                                        modifier = Modifier.size(18.dp)
                                    ) {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_close),
                                            contentDescription = "删除历史",
                                            modifier = Modifier.size(13.dp)
                                        )
                                    }
                                }
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(4.dp))
            Box(modifier = Modifier.fillMaxWidth().height(2.dp)) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f))
                androidx.compose.animation.AnimatedVisibility(
                    visible = showLoading,
                    enter = fadeIn(Motion.effectsFast()),
                    exit = fadeOut(Motion.effectsFast())
                ) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                    )
                }
            }

            if (searchIndexState.isIndexing) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val progress = if (searchIndexState.totalCount > 0) {
                            (searchIndexState.indexedCount.toFloat() / searchIndexState.totalCount.toFloat()).coerceIn(0f, 1f)
                        } else 0f
                        Text(
                            text = "正在建立 FTS5 搜索索引（${searchIndexState.indexedCount} / ${searchIndexState.totalCount}）…",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier.fillMaxWidth().height(3.dp)
                        )
                    }
                }
            }

            if (!searchError.isNullOrBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = "搜索出错：$searchError",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (displayItems.isEmpty() && !showLoading) {
                    item(key = "empty", contentType = "empty") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 56.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_search),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                                    modifier = Modifier.size(36.dp)
                                )
                                Text(
                                    text = if (queryTerms.isEmpty()) "暂无对话记录" else "没有找到同时包含「${queryTerms.joinToString("」「")}」的对话",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                val exactItems = displayItems.filter { it.matchTier == SearchMatchTier.EXACT }
                val fuzzyItems = displayItems.filter { it.matchTier == SearchMatchTier.FUZZY }
                val showTierHeaders = queryTerms.isNotEmpty() && fuzzyItems.isNotEmpty()

                if (showTierHeaders && exactItems.isNotEmpty()) {
                    item(key = "header_exact", contentType = "header") {
                        Text(
                            text = "精准匹配（${exactItems.size}）",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 4.dp, top = 2.dp, bottom = 2.dp)
                        )
                    }
                }

                items(
                    items = if (showTierHeaders) exactItems else displayItems,
                    key = { it.summary.id },
                    contentType = { "result" }
                ) { item ->
                    SearchResultCard(
                        item = item,
                        role = assistantById[item.summary.assistantId],
                        queryTerms = queryTerms,
                        dateFmt = dateFmt,
                        highlightBg = highlightBg,
                        highlightFg = highlightFg,
                        onClick = {
                            haptics.tick()
                            if (trimmedQuery.isNotEmpty()) {
                                onAddHistory(trimmedQuery)
                            }
                            focusManager.clearFocus()
                            keyboardController?.hide()
                            onSelectConversation(item.summary.id, item.targetNodeId)
                        }
                    )
                }

                if (showTierHeaders) {
                    item(key = "header_fuzzy", contentType = "header") {
                        Text(
                            text = "模糊相关（${fuzzyItems.size}）· 基于 2-gram 重叠召回",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 4.dp, top = 12.dp, bottom = 2.dp)
                        )
                    }
                    items(
                        items = fuzzyItems,
                        key = { "fz_${it.summary.id}" },
                        contentType = { "result" }
                    ) { item ->
                        SearchResultCard(
                            item = item,
                            role = assistantById[item.summary.assistantId],
                            queryTerms = item.matchedTerms.ifEmpty { queryTerms },
                            dateFmt = dateFmt,
                            highlightBg = MaterialTheme.colorScheme.secondaryContainer,
                            highlightFg = MaterialTheme.colorScheme.onSecondaryContainer,
                            onClick = {
                                haptics.tick()
                                if (trimmedQuery.isNotEmpty()) {
                                    onAddHistory(trimmedQuery)
                                }
                                focusManager.clearFocus()
                                keyboardController?.hide()
                                onSelectConversation(item.summary.id, item.targetNodeId)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchResultCard(
    item: SearchUiResult,
    role: AssistantEntity?,
    queryTerms: List<String>,
    dateFmt: SimpleDateFormat,
    highlightBg: Color,
    highlightFg: Color,
    onClick: () -> Unit
) {
    val summary = item.summary
    val roleName = role?.name
    val effectiveTerms = item.matchedTerms.ifEmpty { queryTerms }
    val timeText = remember(summary.updatedAt) {
        if (summary.updatedAt > 0L) dateFmt.format(Date(summary.updatedAt)) else "更早"
    }
    val cleanTitle = remember(summary.title) {
        TitleMarkdownFormatter.sanitizeTitlePlain(summary.title).ifBlank { "新对话" }
    }
    val titleAnnotated = remember(cleanTitle, effectiveTerms, highlightBg, highlightFg) {
        highlightText(cleanTitle, effectiveTerms, highlightBg, highlightFg)
    }
    val snippetRaw = item.snippet?.takeIf { it.isNotBlank() } ?: summary.preview
    val snippetAnnotated = remember(snippetRaw, effectiveTerms, highlightBg, highlightFg) {
        highlightText(snippetRaw, effectiveTerms, highlightBg, highlightFg)
    }
    val interaction = remember { MutableInteractionSource() }

    Surface(
        onClick = onClick,
        interactionSource = interaction,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.26f)),
        modifier = Modifier
            .fillMaxWidth()
            .pressScale(interaction, targetScale = 0.98f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = titleAnnotated,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = timeText,
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                )
            }
            if (snippetRaw.isNotBlank()) {
                Text(
                    text = snippetAnnotated,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (!roleName.isNullOrBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        RoleAvatar(
                            name = roleName,
                            avatarPath = role?.avatarPath,
                            size = 16.dp
                        )
                        Text(
                            text = roleName,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                if (item.isCrossMessage) {
                    Surface(
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = "跨轮次命中",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                        )
                    }
                } else if (item.matchTier == SearchMatchTier.FUZZY) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = "模糊相关",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                        )
                    }
                } else if (item.targetNodeId != null) {
                    Text(
                        text = "直达消息",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)
                    )
                }
            }
        }
    }
}

private fun highlightText(
    text: String,
    terms: List<String>,
    bg: Color,
    fg: Color
): AnnotatedString {
    if (terms.isEmpty() || text.isBlank()) return AnnotatedString(text)
    val ranges = SearchQueryParser.findHighlightRanges(text, terms)
    if (ranges.isEmpty()) return AnnotatedString(text)
    return buildAnnotatedString {
        append(text)
        for (range in ranges) {
            addStyle(
                style = SpanStyle(
                    background = bg,
                    color = fg,
                    fontWeight = FontWeight.SemiBold
                ),
                start = range.first,
                end = (range.last + 1).coerceAtMost(text.length)
            )
        }
    }
}
