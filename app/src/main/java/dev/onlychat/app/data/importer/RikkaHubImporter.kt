package dev.onlychat.app.data.importer

import android.database.sqlite.SQLiteDatabase
import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import dev.onlychat.app.data.db.AssistantEntity
import dev.onlychat.app.data.db.ConversationEntity
import dev.onlychat.app.data.db.MessageNodeEntity
import dev.onlychat.app.data.db.MessageVariantEntity
import dev.onlychat.app.data.db.OnlyChatDatabase
import dev.onlychat.app.data.search.SearchIndexManager
import dev.onlychat.app.data.model.MessagePart
import dev.onlychat.app.data.model.MessageRole
import dev.onlychat.app.data.model.MessageUsage
import dev.onlychat.app.data.model.ModelSnapshot
import dev.onlychat.app.data.model.ProviderType
import dev.onlychat.app.data.model.VariantStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.io.File
import java.io.FileInputStream
import java.util.UUID
import java.util.zip.ZipInputStream

internal data class ParsedRikkaVariant(
    val variantIndex: Int,
    val role: String,
    val parts: List<MessagePart>,
    val plainText: String,
    val modelSnapshotJson: String?,
    val usageJson: String?,
    val isContextCheckpoint: Boolean,
    val createdAt: Long,
    val finishedAt: Long?
)

class RikkaHubImporter(
    private val db: OnlyChatDatabase,
    private val cacheDir: File,
    private val searchIndexManager: SearchIndexManager? = null
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true; encodeDefaults = false }

    suspend fun scan(
        sourceFile: File,
        displayName: String,
        displaySizeBytes: Long
    ): ImportScanResult = withContext(Dispatchers.IO) {
        val tempFiles = mutableListOf<File>()
        try {
            val (rhDbFile, settingsFile) = extractRikkaFiles(sourceFile, cacheDir, tempFiles)
            val settingsText = settingsFile?.readText()
            val assistantCount = settingsText?.let { parseSettingsAssistants(it).size } ?: 0
            val providerCount = settingsText?.let { parseSettingsProviders(it).size } ?: 0
            val existingIds = db.conversationDao()
                .getAllExternalIds(BackupSource.RIKKAHUB.wireName)
                .toHashSet()

            var convCount = 0
            var conflictCount = 0
            var nodeCount = 0
            var variantCount = 0

            SQLiteDatabase.openDatabase(rhDbFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY).use { rhDb ->
                rhDb.rawQuery("SELECT id FROM ConversationEntity", null).use { c ->
                    while (c.moveToNext()) {
                        convCount++
                        if (c.getString(0) in existingIds) conflictCount++
                    }
                }
                rhDb.rawQuery("SELECT messages FROM message_node", null).use { c ->
                    while (c.moveToNext()) {
                        nodeCount++
                        val raw = c.getString(0)
                        if (!raw.isNullOrBlank()) {
                            variantCount += runCatching {
                                json.parseToJsonElement(raw).jsonArray.size
                            }.getOrDefault(0)
                        }
                    }
                }
            }

            ImportScanResult(
                source = BackupSource.RIKKAHUB,
                fileName = displayName,
                fileSizeBytes = displaySizeBytes,
                providerCount = providerCount,
                assistantCount = assistantCount,
                conversationCount = convCount,
                nodeCount = nodeCount,
                variantCount = variantCount,
                conflictCount = conflictCount
            )
        } finally {
            tempFiles.forEach { runCatching { it.delete() } }
        }
    }

    suspend fun import(
        sourceFile: File,
        strategy: ConflictStrategy,
        restoreProviders: Boolean = true,
        onProgress: (ImportProgress) -> Unit
    ): ImportSummary = withContext(Dispatchers.IO) {
        val startMs = System.currentTimeMillis()
        val tempFiles = mutableListOf<File>()
        try {
            onProgress(ImportProgress("正在解包", 0, 1, "提取 rikka_hub.db…"))
            val (rhDbFile, settingsFile) = extractRikkaFiles(sourceFile, cacheDir, tempFiles)

            val settingsText = settingsFile?.readText()
            var importedProviders = 0
            var importedModels = 0
            if (restoreProviders && !settingsText.isNullOrBlank()) {
                val restorable = parseSettingsProviders(settingsText)
                if (restorable.isNotEmpty()) {
                    onProgress(ImportProgress("还原服务商", 0, 1, "正在合并 API Key 与模型…"))
                    val (pc, mc) = ProviderRestoreHelper.restoreIntoDatabase(db, restorable)
                    importedProviders = pc
                    importedModels = mc
                }
            }
            val parsedAssistants = settingsText?.let { parseSettingsAssistants(it) }.orEmpty()
            val existingAstByExt = mutableMapOf<String, String>()
            for (a in db.assistantDao().getAll()) {
                if (a.sourceApp == BackupSource.RIKKAHUB.wireName && a.externalId != null) {
                    existingAstByExt[a.externalId] = a.id
                }
            }
            val remappedAssistants = parsedAssistants.map { a ->
                val existingId = a.externalId?.let { existingAstByExt[it] }
                if (existingId != null) a.copy(id = existingId) else a
            }
            if (remappedAssistants.isNotEmpty()) {
                db.assistantDao().upsertAll(remappedAssistants)
            }
            val extToLocalAst = remappedAssistants
                .filter { it.externalId != null }
                .associate { it.externalId!! to it.id }

            val fallbackAstId = "rh-assistant-default"
            var usedFallback = false

            var importedConvs = 0
            var skippedConvs = 0
            var overwrittenConvs = 0
            var importedNodes = 0
            var importedVariants = 0

            SQLiteDatabase.openDatabase(rhDbFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY).use { rhDb ->
                val totalConvs = rhDb.rawQuery("SELECT COUNT(*) FROM ConversationEntity", null).use {
                    if (it.moveToFirst()) it.getInt(0) else 0
                }

                var offset = 0
                val pageSize = 50
                while (offset < totalConvs) {
                    val convBatch = mutableListOf<ConversationEntity>()
                    val nodeBatch = mutableListOf<MessageNodeEntity>()
                    val variantBatch = mutableListOf<MessageVariantEntity>()
                    val overwriteConvIds = mutableListOf<String>()

                    val sql = """
                        SELECT id, assistant_id, title, create_at, update_at, is_pinned, custom_system_prompt, preview
                        FROM ConversationEntity
                        ORDER BY update_at DESC
                        LIMIT $pageSize OFFSET $offset
                    """.trimIndent()

                    rhDb.rawQuery(sql, null).use { c ->
                        while (c.moveToNext()) {
                            val extConvId = c.getString(0) ?: continue
                            val extAstId = if (c.isNull(1)) null else c.getString(1)
                            val title = (if (c.isNull(2)) null else c.getString(2))?.takeIf { it.isNotBlank() } ?: "未命名会话"
                            val rawCreatedAt = if (c.isNull(3)) null else normalizeEpochMillis(c.getLong(3))
                            val rawUpdatedAt = if (c.isNull(4)) null else normalizeEpochMillis(c.getLong(4))
                            val isPinned = !c.isNull(5) && c.getInt(5) != 0
                            val customSysPrompt = if (c.isNull(6)) "" else c.getString(6).orEmpty()
                            val preview = if (c.isNull(7)) "" else c.getString(7).orEmpty()

                            val existingConv = db.conversationDao()
                                .findByExternalId(BackupSource.RIKKAHUB.wireName, extConvId)

                            val convId = when {
                                existingConv == null -> UUID.randomUUID().toString()
                                strategy == ConflictStrategy.SKIP -> {
                                    skippedConvs++
                                    continue
                                }
                                strategy == ConflictStrategy.OVERWRITE -> {
                                    overwrittenConvs++
                                    overwriteConvIds.add(existingConv.id)
                                    existingConv.id
                                }
                                else -> UUID.randomUUID().toString()
                            }

                            val targetAstId = if (extAstId != null && extAstId in extToLocalAst) {
                                extToLocalAst[extAstId]!!
                            } else {
                                usedFallback = true
                                fallbackAstId
                            }

                            val hashParts = mutableListOf(title)
                            var convPreview = preview
                            var minNodeTime: Long? = null
                            var maxNodeTime: Long? = null

                            rhDb.rawQuery(
                                "SELECT node_index, messages, select_index FROM message_node WHERE conversation_id = ? ORDER BY node_index ASC",
                                arrayOf(extConvId)
                            ).use { nc ->
                                while (nc.moveToNext()) {
                                    val nodeIndex = nc.getInt(0)
                                    val rawMessages = if (nc.isNull(1)) "" else nc.getString(1).orEmpty()
                                    val selectIndex = if (nc.isNull(2)) 0 else nc.getInt(2)
                                    val variants = parseRikkaHubNodeMessages(rawMessages, json)
                                    if (variants.isEmpty()) continue

                                    for (v in variants) {
                                        val t = normalizeEpochMillis(v.createdAt)
                                        if (t != null) {
                                            if (minNodeTime == null || t < minNodeTime!!) minNodeTime = t
                                            if (maxNodeTime == null || t > maxNodeTime!!) maxNodeTime = t
                                        }
                                    }

                                    val clampedSelect = selectIndex.coerceIn(0, variants.lastIndex)
                                    val nodeId = UUID.randomUUID().toString()
                                    nodeBatch.add(
                                        MessageNodeEntity(
                                            id = nodeId,
                                            conversationId = convId,
                                            nodeIndex = nodeIndex,
                                            selectedVariantIndex = clampedSelect,
                                            createdAt = variants.first().createdAt
                                        )
                                    )
                                    importedNodes++

                                    for (v in variants) {
                                        variantBatch.add(
                                            MessageVariantEntity(
                                                id = UUID.randomUUID().toString(),
                                                nodeId = nodeId,
                                                conversationId = convId,
                                                variantIndex = v.variantIndex,
                                                role = v.role,
                                                partsJson = json.encodeToString(v.parts),
                                                plainText = v.plainText,
                                                status = VariantStatus.SUCCESS,
                                                modelSnapshotJson = v.modelSnapshotJson,
                                                usageJson = v.usageJson,
                                                isContextCheckpoint = v.isContextCheckpoint,
                                                createdAt = v.createdAt,
                                                finishedAt = v.finishedAt
                                            )
                                        )
                                        importedVariants++
                                    }

                                    val selectedText = variants[clampedSelect].plainText
                                    if (selectedText.isNotBlank()) {
                                        if (convPreview.isBlank()) convPreview = selectedText.replace('\n', ' ').take(100)
                                        if (hashParts.size < 4) hashParts.add(selectedText.take(200))
                                    }
                                }
                            }

                            val finalCreatedAt = rawCreatedAt ?: minNodeTime ?: 0L
                            val finalUpdatedAt = rawUpdatedAt ?: maxNodeTime ?: finalCreatedAt
                            convBatch.add(
                                ConversationEntity(
                                    id = convId,
                                    title = title,
                                    assistantId = targetAstId,
                                    systemPrompt = customSysPrompt,
                                    preview = convPreview,
                                    isPinned = isPinned,
                                    sourceApp = BackupSource.RIKKAHUB.wireName,
                                    externalId = if (existingConv != null && strategy == ConflictStrategy.IMPORT_AS_COPY) null else extConvId,
                                    contentHash = ContentHasher.sha256(hashParts),
                                    createdAt = finalCreatedAt,
                                    updatedAt = finalUpdatedAt
                                )
                            )
                            importedConvs++
                        }
                    }

                    if (convBatch.isNotEmpty() || overwriteConvIds.isNotEmpty()) {
                        db.useWriterConnection { transactor ->
                            transactor.immediateTransaction {
                                for (cid in overwriteConvIds) {
                                    db.messageDao().deleteAllNodesForConversation(cid)
                                }
                                for (conv in convBatch) {
                                    db.conversationDao().upsert(conv)
                                }
                                if (nodeBatch.isNotEmpty()) db.messageDao().insertNodes(nodeBatch)
                                if (variantBatch.isNotEmpty()) db.messageDao().insertVariants(variantBatch)
                            }
                        }
                        searchIndexManager?.let { indexer ->
                            for (cid in overwriteConvIds) indexer.deleteConversation(cid)
                            val assistantMap = convBatch.associate { it.id to it.assistantId }
                            indexer.indexImportBatch(convBatch.toList(), variantBatch.toList(), assistantMap)
                        }
                    }

                    offset += pageSize
                    onProgress(
                        ImportProgress(
                            phase = "导入对话与多版本节点",
                            current = minOf(offset, totalConvs),
                            total = totalConvs,
                            detail = "已导入 $importedConvs 段对话（$importedVariants 条变体）"
                        )
                    )
                }
            }

            if (usedFallback) {
                val now = System.currentTimeMillis()
                db.assistantDao().upsert(
                    AssistantEntity(
                        id = fallbackAstId,
                        name = "RikkaHub（默认）",
                        description = "未匹配到具体角色的历史对话",
                        sourceApp = BackupSource.RIKKAHUB.wireName,
                        externalId = "default",
                        createdAt = now,
                        updatedAt = now
                    )
                )
            }

            ImportSummary(
                source = BackupSource.RIKKAHUB,
                providersImported = importedProviders,
                modelsImported = importedModels,
                assistantsImported = remappedAssistants.size + if (usedFallback) 1 else 0,
                conversationsImported = importedConvs,
                conversationsSkipped = skippedConvs,
                conversationsOverwritten = overwrittenConvs,
                nodesImported = importedNodes,
                variantsImported = importedVariants,
                elapsedMs = System.currentTimeMillis() - startMs
            )
        } finally {
            tempFiles.forEach { runCatching { it.delete() } }
        }
    }

    private fun extractRikkaFiles(
        sourceFile: File,
        cacheDir: File,
        tempFiles: MutableList<File>
    ): Pair<File, File?> {
        if (!sourceFile.name.endsWith(".zip", ignoreCase = true) && !isZipHeader(sourceFile)) {
            return sourceFile to null
        }
        var dbOut: File? = null
        var settingsOut: File? = null
        ZipInputStream(FileInputStream(sourceFile).buffered()).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                if (entry.isDirectory) continue
                when {
                    entry.name.endsWith("rikka_hub.db", ignoreCase = true) || entry.name.endsWith(".db", ignoreCase = true) -> {
                        val out = File(cacheDir, "rh_${UUID.randomUUID()}.db")
                        tempFiles.add(out)
                        out.outputStream().buffered().use { zis.copyTo(it) }
                        dbOut = out
                    }
                    entry.name.endsWith("settings.json", ignoreCase = true) -> {
                        val out = File(cacheDir, "rh_settings_${UUID.randomUUID()}.json")
                        tempFiles.add(out)
                        out.outputStream().buffered().use { zis.copyTo(it) }
                        settingsOut = out
                    }
                }
            }
        }
        return (dbOut ?: error("压缩包内未找到 rikka_hub.db")) to settingsOut
    }

    private fun isZipHeader(file: File): Boolean = runCatching {
        FileInputStream(file).use { fis ->
            val b = ByteArray(2)
            fis.read(b) == 2 && b[0] == 0x50.toByte() && b[1] == 0x4B.toByte()
        }
    }.getOrDefault(false)

    companion object {
        internal fun parseSettingsProviders(
            rawSettingsJson: String,
            json: Json = Json { ignoreUnknownKeys = true; isLenient = true }
        ): List<RestorableProvider> {
            val root = runCatching { json.parseToJsonElement(rawSettingsJson).jsonObject }.getOrNull()
                ?: return emptyList()
            val arr = root["providers"]?.let { runCatching { it.jsonArray }.getOrNull() } ?: return emptyList()
            return arr.mapNotNull { el ->
                val obj = runCatching { el.jsonObject }.getOrNull() ?: return@mapNotNull null
                val apiKey = obj["apiKey"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
                val enabled = obj["enabled"]?.jsonPrimitive?.booleanOrNull == true
                val models = obj["models"]?.let { runCatching { it.jsonArray }.getOrNull() }.orEmpty().mapNotNull { mEl ->
                    val mObj = runCatching { mEl.jsonObject }.getOrNull() ?: return@mapNotNull null
                    val modelId = mObj["modelId"]?.jsonPrimitive?.contentOrNull?.trim() ?: return@mapNotNull null
                    if (modelId.isEmpty()) return@mapNotNull null
                    val displayName = mObj["displayName"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                    val ctxLen = mObj["contextLength"]?.jsonPrimitive?.intOrNull
                    RestorableModel(
                        baseModelId = modelId,
                        displayName = displayName.ifBlank { modelId.substringAfterLast('/') },
                        contextLength = ctxLen
                    )
                }
                if (apiKey.isBlank() && !(enabled && models.isNotEmpty())) return@mapNotNull null
                val rawType = obj["type"]?.jsonPrimitive?.contentOrNull
                val baseUrl = obj["baseUrl"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
                val type = ProviderRestoreHelper.inferProviderType(rawType, baseUrl)
                val name = obj["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty().ifBlank { type.label }
                RestorableProvider(
                    name = name,
                    type = type,
                    baseUrl = baseUrl.ifBlank { type.defaultBaseUrl },
                    apiKey = apiKey,
                    enabled = enabled,
                    models = models
                )
            }
        }

        internal fun parseSettingsAssistants(
            rawSettingsJson: String,
            json: Json = Json { ignoreUnknownKeys = true; isLenient = true }
        ): List<AssistantEntity> {
            val root = runCatching { json.parseToJsonElement(rawSettingsJson).jsonObject }.getOrNull()
                ?: return emptyList()
            val arr = root["assistants"]?.let { runCatching { it.jsonArray }.getOrNull() } ?: return emptyList()
            val now = System.currentTimeMillis()
            return arr.mapIndexedNotNull { idx, el ->
                val obj = runCatching { el.jsonObject }.getOrNull() ?: return@mapIndexedNotNull null
                val extId = obj["id"]?.jsonPrimitive?.contentOrNull ?: return@mapIndexedNotNull null
                val name = obj["name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: "未命名助手"
                val prompt = obj["systemPrompt"]?.jsonPrimitive?.contentOrNull.orEmpty()
                AssistantEntity(
                    id = "rh-ast-${UUID.randomUUID()}",
                    name = name,
                    description = "从 RikkaHub 导入",
                    corePrompt = prompt,
                    moduleIdsJson = "[]",
                    sourceApp = BackupSource.RIKKAHUB.wireName,
                    externalId = extId,
                    sortOrder = idx + 50,
                    createdAt = now,
                    updatedAt = now
                )
            }
        }

        internal fun parseRikkaHubNodeMessages(
            rawMessagesJson: String,
            json: Json = Json { ignoreUnknownKeys = true; isLenient = true; encodeDefaults = false }
        ): List<ParsedRikkaVariant> {
            if (rawMessagesJson.isBlank()) return emptyList()
            val arr = runCatching { json.parseToJsonElement(rawMessagesJson).jsonArray }.getOrNull()
                ?: return emptyList()

            val result = mutableListOf<ParsedRikkaVariant>()
            arr.forEachIndexed { idx, el ->
                val obj = runCatching { el.jsonObject }.getOrNull() ?: return@forEachIndexed
                val roleRaw = obj["role"]?.jsonPrimitive?.contentOrNull?.lowercase() ?: "user"
                val role = when (roleRaw) {
                    "assistant", "model" -> MessageRole.ASSISTANT
                    "system" -> MessageRole.SYSTEM
                    else -> MessageRole.USER
                }
                val createdAt = obj["createdAt"]?.jsonPrimitive?.longOrNull
                    ?: obj["createdAt"]?.jsonPrimitive?.contentOrNull?.let { CherryStudioImporter.parseIsoOrLong(it) }
                    ?: System.currentTimeMillis()
                val finishedAt = obj["finishedAt"]?.jsonPrimitive?.longOrNull
                    ?: obj["finishedAt"]?.jsonPrimitive?.contentOrNull?.let { CherryStudioImporter.parseIsoOrLong(it) }
                val isCheckpoint = obj["isContextCheckpoint"]?.jsonPrimitive?.booleanOrNull == true
                val generationTimeMs = obj["generationTimeMs"]?.jsonPrimitive?.longOrNull

                val parts = mutableListOf<MessagePart>()
                obj["parts"]?.let { runCatching { it.jsonArray }.getOrNull() }?.forEach { pEl ->
                    val pObj = runCatching { pEl.jsonObject }.getOrNull() ?: return@forEach
                    val pType = pObj["type"]?.jsonPrimitive?.contentOrNull
                    val metaJson = pObj["metadata"]?.let { meta ->
                        val str = meta.toString()
                        if (str == "null" || str == "{}") null else str
                    }
                    when (pType) {
                        "reasoning" -> {
                            val rText = pObj["reasoning"]?.jsonPrimitive?.contentOrNull
                                ?: pObj["text"]?.jsonPrimitive?.contentOrNull
                                ?: ""
                            if (rText.isNotEmpty() || metaJson != null) {
                                parts.add(MessagePart.Reasoning(text = rText, metadataJson = metaJson))
                            }
                        }
                        "text" -> {
                            val tText = pObj["text"]?.jsonPrimitive?.contentOrNull ?: ""
                            if (tText.isNotEmpty() || metaJson != null) {
                                parts.add(MessagePart.Text(text = tText, metadataJson = metaJson))
                            }
                        }
                    }
                }

                val plainText = parts.filterIsInstance<MessagePart.Text>().joinToString("") { it.text }

                val snapshotJson = obj["modelSnapshot"]?.let { msEl ->
                    runCatching {
                        val msObj = msEl.jsonObject
                        val modelId = msObj["modelId"]?.jsonPrimitive?.contentOrNull
                            ?: obj["modelId"]?.jsonPrimitive?.contentOrNull
                            ?: return@runCatching null
                        val displayName = msObj["displayName"]?.jsonPrimitive?.contentOrNull ?: "RikkaHub"
                        json.encodeToString(
                            ModelSnapshot(
                                providerType = ProviderType.OPENAI_COMPAT,
                                providerName = displayName,
                                baseModelId = modelId,
                                effectiveModelId = modelId
                            )
                        )
                    }.getOrNull()
                } ?: obj["modelId"]?.jsonPrimitive?.contentOrNull?.let { modelId ->
                    json.encodeToString(
                        ModelSnapshot(
                            providerType = ProviderType.OPENAI_COMPAT,
                            providerName = "RikkaHub",
                            baseModelId = modelId,
                            effectiveModelId = modelId
                        )
                    )
                }

                val usageJson = obj["usage"]?.let { uEl ->
                    runCatching {
                        val uo = uEl.jsonObject
                        val pTok = uo["promptTokens"]?.jsonPrimitive?.intOrNull
                        val cTok = uo["completionTokens"]?.jsonPrimitive?.intOrNull
                        val tTok = uo["totalTokens"]?.jsonPrimitive?.intOrNull
                        if (pTok != null || cTok != null || tTok != null || generationTimeMs != null) {
                            json.encodeToString(
                                MessageUsage(
                                    promptTokens = pTok,
                                    completionTokens = cTok,
                                    totalTokens = tTok,
                                    totalMs = generationTimeMs
                                )
                            )
                        } else null
                    }.getOrNull()
                }

                result.add(
                    ParsedRikkaVariant(
                        variantIndex = idx,
                        role = role,
                        parts = parts,
                        plainText = plainText,
                        modelSnapshotJson = snapshotJson,
                        usageJson = usageJson,
                        isContextCheckpoint = isCheckpoint,
                        createdAt = createdAt,
                        finishedAt = finishedAt
                    )
                )
            }
            return result
        }
    }
}
