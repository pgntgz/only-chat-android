package dev.onlychat.app.ui.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.onlychat.app.R
import dev.onlychat.app.data.db.ModelPresetEntity
import dev.onlychat.app.data.db.ProviderEntity
import dev.onlychat.app.data.model.PolicyMerger
import dev.onlychat.app.data.model.ProviderType
import dev.onlychat.app.ui.common.BrandBadge
import dev.onlychat.app.ui.common.rememberHaptics
import dev.onlychat.app.ui.theme.rememberCodeTextStyle
import dev.onlychat.app.ui.theme.Motion
import dev.onlychat.app.ui.theme.pressScale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProvidersScreen(
    providers: List<ProviderEntity>,
    models: List<ModelPresetEntity>,
    onOpenProvider: (String) -> Unit,
    onAddProvider: () -> Unit,
    onBack: () -> Unit
) {
    val haptics = rememberHaptics()
    var query by remember { mutableStateOf("") }
    var onlyConfigured by remember { mutableStateOf(false) }

    val modelCountMap = remember(models) {
        models.groupingBy { it.providerId }.eachCount()
    }

    val filtered = remember(providers, query, onlyConfigured) {
        val q = query.trim().lowercase()
        providers
            .filter { p ->
                (!onlyConfigured || p.apiKey.isNotBlank()) &&
                    (q.isBlank() || p.name.lowercase().contains(q) || p.baseUrl.lowercase().contains(q))
            }
            .sortedWith(
                compareByDescending<ProviderEntity> { it.apiKey.isNotBlank() }
                    .thenBy { it.sortOrder }
                    .thenBy { it.name.lowercase() }
            )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            painter = painterResource(R.drawable.ic_arrow_back),
                            contentDescription = "返回",
                            modifier = Modifier.size(24.dp)
                        )
                    }
                },
                title = { Text("服务商与模型 (${providers.size})") }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    haptics.tick()
                    onAddProvider()
                },
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_add),
                    contentDescription = "添加服务商",
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("搜索服务商名称或地址…") },
                    leadingIcon = {
                        Icon(
                            painter = painterResource(R.drawable.ic_search),
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    trailingIcon = {
                        AnimatedVisibility(
                            visible = query.isNotEmpty(),
                            enter = fadeIn(Motion.effectsFast()),
                            exit = fadeOut(Motion.effectsFast())
                        ) {
                            IconButton(onClick = { query = "" }) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_close),
                                    contentDescription = "清除",
                                    modifier = Modifier.size(20.dp)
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
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val configuredCount = remember(providers) { providers.count { it.apiKey.isNotBlank() } }
                    FilterChip(
                        selected = !onlyConfigured,
                        onClick = {
                            haptics.tick()
                            onlyConfigured = false
                        },
                        label = { Text("全部 (${providers.size})") }
                    )
                    FilterChip(
                        selected = onlyConfigured,
                        onClick = {
                            haptics.tick()
                            onlyConfigured = true
                        },
                        label = { Text("已配置 Key ($configuredCount)") }
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 88.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (filtered.isEmpty()) {
                    item {
                        Text(
                            text = "没有匹配的服务商",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
                items(filtered, key = { it.id }, contentType = { "provider" }) { provider ->
                    val count = modelCountMap[provider.id] ?: 0
                    val type = runCatching { ProviderType.valueOf(provider.type) }
                        .getOrDefault(ProviderType.OPENAI_COMPAT)
                    val interaction = remember { MutableInteractionSource() }

                    Surface(
                        onClick = {
                            haptics.tick()
                            onOpenProvider(provider.id)
                        },
                        interactionSource = interaction,
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateItem(
                                fadeInSpec = Motion.effectsDefault(),
                                placementSpec = Motion.spatialDefault(),
                                fadeOutSpec = Motion.effectsFast()
                            )
                            .pressScale(interaction, targetScale = 0.98f)
                    ) {
                        ListItem(
                            leadingContent = {
                                BrandBadge(
                                    modelId = null,
                                    providerType = type,
                                    providerName = provider.name,
                                    size = 26.dp
                                )
                            },
                            headlineContent = {
                                Text(
                                    text = provider.name,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            supportingContent = {
                                Text(
                                    text = "${type.label} · $count 个模型",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            trailingContent = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (provider.apiKey.isBlank()) {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = MaterialTheme.colorScheme.errorContainer
                                        ) {
                                            Text(
                                                text = "未填 Key",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onErrorContainer,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                    } else {
                                        val compactKey = if (provider.apiKey.length > 4) {
                                            "••${provider.apiKey.takeLast(4)}"
                                        } else "已配置"
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = MaterialTheme.colorScheme.surfaceContainerHighest
                                        ) {
                                            Text(
                                                text = compactKey,
                                                style = rememberCodeTextStyle(),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                    Icon(
                                        painter = painterResource(R.drawable.ic_chevron_right),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                        )
                    }
                }
                item { Spacer(Modifier.height(16.dp)) }
            }
        }
    }
}
