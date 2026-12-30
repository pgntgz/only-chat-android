package dev.onlychat.app.ui.chat

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.rememberModalBottomSheetState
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
import dev.onlychat.app.data.model.ProviderType
import dev.onlychat.app.ui.common.BrandBadge
import dev.onlychat.app.ui.common.groupItemShape
import dev.onlychat.app.ui.common.rememberHaptics
import dev.onlychat.app.ui.theme.rememberCodeTextStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModelPickerSheet(
    providers: List<ProviderEntity>,
    models: List<ModelPresetEntity>,
    activeProvider: ProviderEntity?,
    activeModel: ModelPresetEntity?,
    onSelectModel: (ProviderEntity, ModelPresetEntity) -> Unit,
    onToggleFavorite: (String, Boolean) -> Unit,
    onManageProviders: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val haptics = rememberHaptics()
    var query by remember { mutableStateOf("") }
    var favoritesOnly by remember { mutableStateOf(false) }

    val providerById = remember(providers) { providers.associateBy { it.id } }

    val favoriteModels = remember(providers, models, query) {
        val q = query.trim().lowercase()
        val enabledIds = providers.filter { it.enabled }.map { it.id }.toSet()
        models.filter { m ->
            m.isFavorite && m.providerId in enabledIds && (
                q.isEmpty() ||
                    m.displayName.lowercase().contains(q) ||
                    m.baseModelId.lowercase().contains(q) ||
                    (providerById[m.providerId]?.name?.lowercase()?.contains(q) == true)
                )
        }
    }

    val grouped = remember(providers, models, query) {
        val q = query.trim().lowercase()
        providers.filter { it.enabled }.mapNotNull { prov ->
            val list = models.filter { m ->
                m.providerId == prov.id && (
                    q.isEmpty() ||
                        m.displayName.lowercase().contains(q) ||
                        m.baseModelId.lowercase().contains(q) ||
                        prov.name.lowercase().contains(q)
                    )
            }
            if (list.isEmpty()) null else prov to list
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 620.dp)
                .padding(bottom = 16.dp)
        ) {
            Text(
                text = "选择模型",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
            )
            Spacer(Modifier.height(10.dp))

            TextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("搜索模型或服务商…") },
                leadingIcon = {
                    Icon(
                        painter = painterResource(R.drawable.ic_search),
                        contentDescription = null,
                        modifier = Modifier.size(24.dp)
                    )
                },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(
                                painter = painterResource(R.drawable.ic_close),
                                contentDescription = "清除",
                                modifier = Modifier.size(24.dp)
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
                    unfocusedIndicatorColor = Color.Transparent,
                    disabledIndicatorColor = Color.Transparent
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            )

            Spacer(Modifier.height(8.dp))

            if (favoriteModels.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)
                ) {
                    ToggleButton(
                        checked = !favoritesOnly,
                        onCheckedChange = { checked ->
                            if (checked && favoritesOnly) {
                                haptics.tick()
                                favoritesOnly = false
                            }
                        },
                        shapes = ButtonGroupDefaults.connectedLeadingButtonShapes(),
                        colors = ToggleButtonDefaults.colors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            checkedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            checkedContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = "全部 (${grouped.sumOf { it.second.size }})",
                            style = if (!favoritesOnly) MaterialTheme.typography.labelLargeEmphasized
                            else MaterialTheme.typography.labelLarge,
                            maxLines = 1
                        )
                    }
                    ToggleButton(
                        checked = favoritesOnly,
                        onCheckedChange = { checked ->
                            if (checked && !favoritesOnly) {
                                haptics.tick()
                                favoritesOnly = true
                            }
                        },
                        shapes = ButtonGroupDefaults.connectedTrailingButtonShapes(),
                        colors = ToggleButtonDefaults.colors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            checkedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            checkedContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = "已收藏 (${favoriteModels.size})",
                            style = if (favoritesOnly) MaterialTheme.typography.labelLargeEmphasized
                            else MaterialTheme.typography.labelLarge,
                            maxLines = 1
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)
            ) {
                if (grouped.isEmpty() && favoriteModels.isEmpty()) {
                    item {
                        Text(
                            text = if (query.isBlank()) "暂无可用模型，请先添加服务商" else "没有匹配的模型",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 24.dp, horizontal = 8.dp)
                        )
                    }
                }
                if (favoriteModels.isNotEmpty()) {
                    item(key = "hdr:favorites") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_star_filled),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "已收藏 (${favoriteModels.size})",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    itemsIndexed(
                        items = favoriteModels,
                        key = { _, m -> "fav:${m.id}" }
                    ) { index, model ->
                        val prov = providerById[model.providerId] ?: return@itemsIndexed
                        val selected = activeProvider?.id == prov.id && activeModel?.id == model.id
                        val shape = groupItemShape(index, favoriteModels.size)
                        Surface(
                            shape = shape,
                            color = if (selected) {
                                MaterialTheme.colorScheme.surfaceContainerHighest
                            } else {
                                MaterialTheme.colorScheme.surfaceContainer
                            },
                            border = if (selected) {
                                BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
                            } else null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = if (index < favoriteModels.lastIndex) 2.dp else 0.dp)
                                .clickable {
                                    haptics.tick()
                                    onSelectModel(prov, model)
                                    onDismiss()
                                }
                        ) {
                            ListItem(
                                leadingContent = {
                                    BrandBadge(
                                        modelId = model.baseModelId,
                                        providerType = runCatching { ProviderType.valueOf(prov.type) }.getOrNull(),
                                        providerName = prov.name,
                                        size = 24.dp
                                    )
                                },
                                headlineContent = {
                                    Text(
                                        text = model.displayName,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                },
                                supportingContent = {
                                    Text(
                                        text = "${prov.name} · ${model.baseModelId}",
                                        style = rememberCodeTextStyle(),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                },
                                trailingContent = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (selected) {
                                            Icon(
                                                painter = painterResource(R.drawable.ic_check_circle_filled),
                                                contentDescription = "已选中",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                haptics.tick()
                                                onToggleFavorite(model.id, !model.isFavorite)
                                            }
                                        ) {
                                            Icon(
                                                painter = painterResource(
                                                    if (model.isFavorite) R.drawable.ic_star_filled else R.drawable.ic_star
                                                ),
                                                contentDescription = if (model.isFavorite) "取消收藏" else "收藏模型",
                                                tint = if (model.isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                },
                                colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                            )
                        }
                    }
                }
                if (!favoritesOnly) grouped.forEach { (prov, provModels) ->
                    item(key = "hdr:${prov.id}") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 8.dp, end = 8.dp, top = 16.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = prov.name,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (prov.apiKey.isBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.errorContainer
                                ) {
                                    Text(
                                        text = "未填 Key",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }

                    itemsIndexed(
                        items = provModels,
                        key = { _, m -> m.id }
                    ) { index, model ->
                        val selected = activeProvider?.id == prov.id && activeModel?.id == model.id
                        val shape = groupItemShape(index, provModels.size)
                        val showSubtitle = model.baseModelId.trim() != model.displayName.trim()
                        Surface(
                            shape = shape,
                            color = if (selected) {
                                MaterialTheme.colorScheme.surfaceContainerHighest
                            } else {
                                MaterialTheme.colorScheme.surfaceContainer
                            },
                            border = if (selected) {
                                BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
                            } else null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = if (index < provModels.lastIndex) 2.dp else 0.dp)
                                .clickable {
                                    haptics.tick()
                                    onSelectModel(prov, model)
                                    onDismiss()
                                }
                        ) {
                            ListItem(
                                leadingContent = {
                                    BrandBadge(
                                        modelId = model.baseModelId,
                                        providerType = runCatching { ProviderType.valueOf(prov.type) }.getOrNull(),
                                        providerName = prov.name,
                                        size = 24.dp
                                    )
                                },
                                headlineContent = {
                                    Text(
                                        text = model.displayName,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                },
                                supportingContent = if (showSubtitle) {
                                    {
                                        Text(
                                            text = model.baseModelId,
                                            style = rememberCodeTextStyle(),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                } else null,
                                trailingContent = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (selected) {
                                            Icon(
                                                painter = painterResource(R.drawable.ic_check_circle_filled),
                                                contentDescription = "已选中",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                haptics.tick()
                                                onToggleFavorite(model.id, !model.isFavorite)
                                            }
                                        ) {
                                            Icon(
                                                painter = painterResource(
                                                    if (model.isFavorite) R.drawable.ic_star_filled else R.drawable.ic_star
                                                ),
                                                contentDescription = if (model.isFavorite) "取消收藏" else "收藏模型",
                                                tint = if (model.isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                },
                                colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.Center
            ) {
                TextButton(
                    onClick = {
                        onDismiss()
                        onManageProviders()
                    }
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_settings),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("管理服务商与模型")
                }
            }
        }
    }
}
