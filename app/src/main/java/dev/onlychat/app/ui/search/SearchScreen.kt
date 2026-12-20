package dev.onlychat.app.ui.search

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.onlychat.app.R
import dev.onlychat.app.data.db.AssistantEntity
import dev.onlychat.app.data.db.ConversationSummary
import dev.onlychat.app.ui.chat.SearchUiResult
import dev.onlychat.app.ui.common.RoleAvatar
import dev.onlychat.app.ui.common.rememberHaptics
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
    onSearch: (query: String, assistantId: String?) -> Unit,
    onSelectConversation: (String) -> Unit,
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
    val querySynced = searchQuery == trimmedQuery

    val instantFallbackItems = remember(allSummaries, trimmedQuery, searchAllRoles, selectedAssistantId) {
        if (trimmedQuery.isEmpty()) {
            allSummaries
                .let { list -> if (searchAllRoles) list else list.filter { it.assistantId == selectedAssistantId } }
                .map { SearchUiResult(it, snippet = null) }
        } else {
            val q = trimmedQuery.lowercase()
            allSummaries
                .filter { (searchAllRoles || it.assistantId == selectedAssistantId) }
                .filter { it.title.lowercase().contains(q) || it.preview.lowercase().contains(q) }
                .take(80)
                .map { SearchUiResult(it, snippet = null) }
        }
    }

    val showLoading = trimmedQuery.isNotEmpty() && (isSearching || !querySynced)
    val displayItems = if (trimmedQuery.isEmpty()) {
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
                            text = "搜索对话标题或正文…",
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
                        if (localQuery.isNotEmpty()) {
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

            Spacer(Modifier.height(4.dp))
            if (showLoading) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                )
            } else {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f))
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
                    item(key = "empty") {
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
                                    text = if (trimmedQuery.isEmpty()) "暂无对话记录" else "没有找到匹配「$trimmedQuery」的对话",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                items(
                    items = displayItems,
                    key = { it.summary.id },
                    contentType = { "result" }
                ) { item ->
                    val summary = item.summary
                    val role = assistantById[summary.assistantId]
                    val roleName = role?.name
                    val timeText = remember(summary.updatedAt) {
                        if (summary.updatedAt > 0L) dateFmt.format(Date(summary.updatedAt)) else "更早"
                    }
                    val titleAnnotated = remember(summary.title, trimmedQuery, highlightBg, highlightFg) {
                        highlightText(summary.title.ifBlank { "新对话" }, trimmedQuery, highlightBg, highlightFg)
                    }
                    val snippetRaw = item.snippet?.takeIf { it.isNotBlank() } ?: summary.preview
                    val snippetAnnotated = remember(snippetRaw, trimmedQuery, highlightBg, highlightFg) {
                        highlightText(snippetRaw, trimmedQuery, highlightBg, highlightFg)
                    }

                    Surface(
                        onClick = {
                            haptics.tick()
                            focusManager.clearFocus()
                            keyboardController?.hide()
                            onSelectConversation(summary.id)
                        },
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.26f)),
                        modifier = Modifier.fillMaxWidth()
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
                                    style = MaterialTheme.typography.labelSmall,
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
                        }
                    }
                }
            }
        }
    }
}

private fun highlightText(
    text: String,
    query: String,
    bg: Color,
    fg: Color
): AnnotatedString {
    if (query.isBlank() || text.isBlank()) return AnnotatedString(text)
    val lowerText = text.lowercase()
    val lowerQuery = query.lowercase()
    var idx = lowerText.indexOf(lowerQuery)
    if (idx < 0) return AnnotatedString(text)
    return buildAnnotatedString {
        append(text)
        while (idx >= 0) {
            addStyle(
                style = SpanStyle(
                    background = bg,
                    color = fg,
                    fontWeight = FontWeight.SemiBold
                ),
                start = idx,
                end = (idx + lowerQuery.length).coerceAtMost(text.length)
            )
            idx = lowerText.indexOf(lowerQuery, idx + lowerQuery.length)
        }
    }
}
