package dev.onlychat.app.data.importer

import android.content.ContentValues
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
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.io.Closeable
import java.io.File
import java.io.FileInputStream
import java.io.InputStreamReader
import java.util.UUID
import java.util.zip.ZipInputStream

internal data class CsBlock(val id: String, val type: String, val content: String)

internal data class CsTopicMeta(
    val topicId: String,
    val assistantId: String,
    val title: String,
    val createdAt: Long,
    val updatedAt: Long
)

internal data class CsPersistData(
    val assistants: List<AssistantEntity>,
    val topicMetaById: Map<String, CsTopicMeta>,
    val providers: List<RestorableProvider> = emptyList()
)

internal interface BlockStore : Closeable {
    fun putBatch(blocks: List<CsBlock>)
    fun get(id: String): CsBlock?
}

internal class InMemoryBlockStore : BlockStore {
    private val map = HashMap<String, CsBlock>()
    override fun putBatch(blocks: List<CsBlock>) {
        for (b in blocks) map[b.id] = b
    }
    override fun get(id: String): CsBlock? = map[id]
    override fun close() { map.clear() }
}

private class SqliteBlockStore(private val dbFile: File) : BlockStore {
    private val db: SQLiteDatabase = SQLiteDatabase.openOrCreateDatabase(dbFile, null).apply {
        execSQL("CREATE TABLE IF NOT EXISTS cs_blocks (id TEXT PRIMARY KEY, type TEXT NOT NULL, content TEXT NOT NULL)")
    }

    override fun putBatch(blocks: List<CsBlock>) {
        if (blocks.isEmpty()) return
        db.beginTransaction()
        try {
            val cv = ContentValues()
            for (b in blocks) {
                cv.clear()
                cv.put("id", b.id)
                cv.put("type", b.type)
                cv.put("content", b.content)
                db.insertWithOnConflict("cs_blocks", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    override fun get(id: String): CsBlock? {
        db.rawQuery("SELECT type, content FROM cs_blocks WHERE id = ? LIMIT 1", arrayOf(id)).use { c ->
            return if (c.moveToFirst()) CsBlock(id, c.getString(0), c.getString(1)) else null
        }
    }

    override fun close() {
        runCatching { db.close() }
        runCatching { dbFile.delete() }
    }
}

class CherryStudioImporter(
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
            val jsonFile = extractDataJsonIfZip(sourceFile, cacheDir, tempFiles)
            val existingExternalIds = db.conversationDao()
                .getAllExternalIds(BackupSource.CHERRY_STUDIO.wireName)
                .toHashSet()
            scanCherryStudioFile(jsonFile, displayName, displaySizeBytes, existingExternalIds)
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
        val blockDbFile = File(cacheDir, "cs_blocks_${UUID.randomUUID()}.db")
        tempFiles.add(blockDbFile)

        try {
            onProgress(ImportProgress("正在解包", 0, 1, "准备读取 data.json…"))
            val jsonFile = extractDataJsonIfZip(sourceFile, cacheDir, tempFiles)

            // Pass 1: parse persist:cherry-studio (assistants & topic titles)
            onProgress(ImportProgress("解析角色与索引", 0, 1, "读取 localStorage…"))
            val persistData = parsePersistFromFile(jsonFile)
            val orphanAssistantId = "cs-assistant-orphan"

            // Pass 2: stream message_blocks into temporary SQLite store
            onProgress(ImportProgress("索引消息块", 0, 1, "流式写入临时缓存…"))
            val blockStore = SqliteBlockStore(blockDbFile)
            var blocksCount = 0
            try {
                streamMessageBlocksIntoStore(jsonFile, blockStore) { count ->
                    blocksCount = count
                    if (count % 1000 == 0) {
                        onProgress(ImportProgress("索引消息块", count, count, "已索引 $count 个内容块"))
                    }
                }

                // Import assistants
                val assistantsToInsert = persistData.assistants.toMutableList()
                val existingAssistantMap = mutableMapOf<String, String>()
                for (a in db.assistantDao().getAll()) {
                    if (a.sourceApp == BackupSource.CHERRY_STUDIO.wireName && a.externalId != null) {
                        existingAssistantMap[a.externalId] = a.id
                    }
                }
                val remappedAssistants = assistantsToInsert.map { a ->
                    val existingId = a.externalId?.let { existingAssistantMap[it] }
                    if (existingId != null) a.copy(id = existingId) else a
                }
                db.assistantDao().upsertAll(remappedAssistants)
                val extToLocalAssistant = remappedAssistants
                    .filter { it.externalId != null }
                    .associate { it.externalId!! to it.id }

                var hasOrphans = false
                var importedProviders = 0
                var importedModels = 0
                if (restoreProviders && persistData.providers.isNotEmpty()) {
                    onProgress(ImportProgress("还原服务商", 0, 1, "正在合并 API Key 与模型…"))
                    val (pc, mc) = ProviderRestoreHelper.restoreIntoDatabase(db, persistData.providers)
                    importedProviders = pc
                    importedModels = mc
                }
                var importedConvs = 0
                var skippedConvs = 0
                var overwrittenConvs = 0
                var importedNodes = 0
                var importedVariants = 0
                var processedTopics = 0

                val convBatch = mutableListOf<ConversationEntity>()
                val nodeBatch = mutableListOf<MessageNodeEntity>()
                val variantBatch = mutableListOf<MessageVariantEntity>()
                val overwriteConvIds = mutableListOf<String>()

                suspend fun flushBatch() {
                    if (convBatch.isEmpty() && overwriteConvIds.isEmpty()) return
                    db.useWriterConnection { transactor ->
                        transactor.immediateTransaction {
                            for (cid in overwriteConvIds) {
                                db.messageDao().deleteAllNodesForConversation(cid)
                            }
                            for (c in convBatch) {
                                db.conversationDao().upsert(c)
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
                    convBatch.clear()
                    nodeBatch.clear()
                    variantBatch.clear()
                    overwriteConvIds.clear()
                }

                // Pass 3: stream topics and flush in batches of 50 conversations
                streamTopics(jsonFile) { topicId, rawMessages ->
                    processedTopics++
                    val meta = persistData.topicMetaById[topicId]
                    val targetAssistantId = if (meta != null) {
                        extToLocalAssistant[meta.assistantId] ?: orphanAssistantId
                    } else {
                        hasOrphans = true
                        orphanAssistantId
                    }
                    if (targetAssistantId == orphanAssistantId) hasOrphans = true

                    val existingConv = db.conversationDao()
                        .findByExternalId(BackupSource.CHERRY_STUDIO.wireName, topicId)

                    val convId = when {
                        existingConv == null -> UUID.randomUUID().toString()
                        strategy == ConflictStrategy.SKIP -> {
                            skippedConvs++
                            return@streamTopics
                        }
                        strategy == ConflictStrategy.OVERWRITE -> {
                            overwrittenConvs++
                            overwriteConvIds.add(existingConv.id)
                            existingConv.id
                        }
                        else -> UUID.randomUUID().toString()
                    }

                    val title = meta?.title?.takeIf { it.isNotBlank() } ?: "未命名会话"
                    val msgTimes = rawMessages.mapNotNull { m ->
                        normalizeEpochMillis(parseIsoOrLong(m["createdAt"]?.jsonPrimitive?.contentOrNull))
                    }
                    val minMsgTime = msgTimes.minOrNull()
                    val maxMsgTime = msgTimes.maxOrNull()
                    val convCreatedAt = minMsgTime ?: normalizeEpochMillis(meta?.createdAt) ?: 0L
                    val convUpdatedAt = maxMsgTime ?: normalizeEpochMillis(meta?.updatedAt) ?: convCreatedAt

                    var nodeIndex = 0
                    val hashParts = mutableListOf(title)
                    var lastPreview = ""

                    for (rawMsg in rawMessages) {
                        val roleRaw = rawMsg["role"]?.jsonPrimitive?.contentOrNull ?: "user"
                        val role = if (roleRaw == "assistant") MessageRole.ASSISTANT else MessageRole.USER
                        val createdAt = normalizeEpochMillis(parseIsoOrLong(rawMsg["createdAt"]?.jsonPrimitive?.contentOrNull)) ?: convCreatedAt
                        val finishedAt = normalizeEpochMillis(parseIsoOrLong(rawMsg["updatedAt"]?.jsonPrimitive?.contentOrNull))

                        val parts = mutableListOf<MessagePart>()
                        val blockIds = rawMsg["blocks"]?.let { el ->
                            runCatching { el.jsonArray.mapNotNull { it.jsonPrimitive.contentOrNull } }.getOrDefault(emptyList())
                        }.orEmpty()

                        for (bid in blockIds) {
                            val block = blockStore.get(bid) ?: continue
                            when (block.type) {
                                "thinking" -> if (block.content.isNotBlank()) parts.add(MessagePart.Reasoning(block.content))
                                "error" -> if (block.content.isNotBlank()) parts.add(MessagePart.Error(block.content))
                                else -> if (block.content.isNotBlank()) parts.add(MessagePart.Text(block.content))
                            }
                        }
                        if (parts.isEmpty()) continue

                        val plainText = parts.filterIsInstance<MessagePart.Text>().joinToString("\n") { it.text }
                            .ifEmpty { parts.filterIsInstance<MessagePart.Error>().joinToString("\n") { it.message } }
                        if (plainText.isNotBlank()) {
                            lastPreview = plainText.replace('\n', ' ').take(100)
                            if (hashParts.size < 4) hashParts.add(plainText.take(200))
                        }

                        val modelId = rawMsg["modelId"]?.jsonPrimitive?.contentOrNull
                            ?: rawMsg["model"]?.let { el ->
                                runCatching { el.jsonObject["id"]?.jsonPrimitive?.contentOrNull }.getOrNull()
                            }
                        val snapshotJson = if (role == MessageRole.ASSISTANT && !modelId.isNullOrBlank()) {
                            json.encodeToString(
                                ModelSnapshot(
                                    providerType = ProviderType.OPENAI_COMPAT,
                                    providerName = "Cherry Studio",
                                    baseModelId = modelId,
                                    effectiveModelId = modelId
                                )
                            )
                        } else null

                        val usageJson = rawMsg["usage"]?.let { el ->
                            runCatching {
                                val uo = el.jsonObject
                                val promptTok = uo["prompt_tokens"]?.jsonPrimitive?.intOrNull
                                val compTok = uo["completion_tokens"]?.jsonPrimitive?.intOrNull
                                val totalTok = uo["total_tokens"]?.jsonPrimitive?.intOrNull
                                if (promptTok != null || compTok != null || totalTok != null) {
                                    json.encodeToString(MessageUsage(promptTok, compTok, totalTok))
                                } else null
                            }.getOrNull()
                        }

                        val nodeId = UUID.randomUUID().toString()
                        nodeBatch.add(
                            MessageNodeEntity(
                                id = nodeId,
                                conversationId = convId,
                                nodeIndex = nodeIndex++,
                                selectedVariantIndex = 0,
                                createdAt = createdAt
                            )
                        )
                        variantBatch.add(
                            MessageVariantEntity(
                                id = UUID.randomUUID().toString(),
                                nodeId = nodeId,
                                conversationId = convId,
                                variantIndex = 0,
                                role = role,
                                partsJson = json.encodeToString(parts),
                                plainText = plainText,
                                status = if (parts.any { it is MessagePart.Error }) VariantStatus.ERROR else VariantStatus.SUCCESS,
                                modelSnapshotJson = snapshotJson,
                                usageJson = usageJson,
                                createdAt = createdAt,
                                finishedAt = finishedAt
                            )
                        )
                        importedNodes++
                        importedVariants++
                    }

                    if (nodeIndex == 0) return@streamTopics

                    convBatch.add(
                        ConversationEntity(
                            id = convId,
                            title = title,
                            assistantId = targetAssistantId,
                            preview = lastPreview,
                            sourceApp = BackupSource.CHERRY_STUDIO.wireName,
                            externalId = if (existingConv != null && strategy == ConflictStrategy.IMPORT_AS_COPY) null else topicId,
                            contentHash = ContentHasher.sha256(hashParts),
                            createdAt = convCreatedAt,
                            updatedAt = convUpdatedAt
                        )
                    )
                    importedConvs++

                    if (convBatch.size >= 50) {
                        flushBatch()
                        onProgress(
                            ImportProgress(
                                phase = "导入对话",
                                current = processedTopics,
                                total = processedTopics,
                                detail = "已导入 $importedConvs 段对话（$importedNodes 条消息）"
                            )
                        )
                    }
                }

                if (hasOrphans) {
                    val now = System.currentTimeMillis()
                    db.assistantDao().upsert(
                        AssistantEntity(
                            id = orphanAssistantId,
                            name = "Cherry Studio（未分类）",
                            description = "未归属特定助手的历史 Topic",
                            sourceApp = BackupSource.CHERRY_STUDIO.wireName,
                            externalId = "orphan",
                            createdAt = now,
                            updatedAt = now
                        )
                    )
                }

                flushBatch()

                ImportSummary(
                    source = BackupSource.CHERRY_STUDIO,
                    providersImported = importedProviders,
                    modelsImported = importedModels,
                    assistantsImported = remappedAssistants.size + if (hasOrphans) 1 else 0,
                    conversationsImported = importedConvs,
                    conversationsSkipped = skippedConvs,
                    conversationsOverwritten = overwrittenConvs,
                    nodesImported = importedNodes,
                    variantsImported = importedVariants,
                    elapsedMs = System.currentTimeMillis() - startMs,
                    warnings = if (blocksCount == 0) listOf("未在备份中找到 message_blocks") else emptyList()
                )
            } finally {
                blockStore.close()
            }
        } finally {
            tempFiles.forEach { runCatching { it.delete() } }
        }
    }

    private fun extractDataJsonIfZip(
        sourceFile: File,
        cacheDir: File,
        tempFiles: MutableList<File>
    ): File {
        if (!sourceFile.name.endsWith(".zip", ignoreCase = true) && !isZipHeader(sourceFile)) {
            return sourceFile
        }
        val outFile = File(cacheDir, "cs_data_${UUID.randomUUID()}.json")
        tempFiles.add(outFile)
        ZipInputStream(FileInputStream(sourceFile).buffered()).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                if (!entry.isDirectory && entry.name.endsWith("data.json", ignoreCase = true)) {
                    outFile.outputStream().buffered().use { out ->
                        zis.copyTo(out)
                    }
                    return outFile
                }
            }
        }
        error("压缩包内未找到 data.json")
    }

    private fun isZipHeader(file: File): Boolean = runCatching {
        FileInputStream(file).use { fis ->
            val b = ByteArray(2)
            fis.read(b) == 2 && b[0] == 0x50.toByte() && b[1] == 0x4B.toByte()
        }
    }.getOrDefault(false)

    companion object {
        internal fun parsePersistJson(rawPersistString: String, json: Json = Json { ignoreUnknownKeys = true; isLenient = true }): CsPersistData {
            val root = runCatching { json.parseToJsonElement(rawPersistString).jsonObject }.getOrNull()
                ?: return CsPersistData(emptyList(), emptyMap(), emptyList())

            val providers = parsePersistProviders(root, json)

            val assistantsStr = root["assistants"]?.jsonPrimitive?.contentOrNull
                ?: return CsPersistData(emptyList(), emptyMap(), providers)
            val assistantsObj = runCatching { json.parseToJsonElement(assistantsStr).jsonObject }.getOrNull()
                ?: return CsPersistData(emptyList(), emptyMap(), providers)
            val listEl = assistantsObj["assistants"] ?: return CsPersistData(emptyList(), emptyMap(), providers)
            val now = System.currentTimeMillis()
            val assistants = mutableListOf<AssistantEntity>()
            val topicMeta = mutableMapOf<String, CsTopicMeta>()

            listEl.jsonArray.forEachIndexed { idx, item ->
                val obj = runCatching { item.jsonObject }.getOrNull() ?: return@forEachIndexed
                val extId = obj["id"]?.jsonPrimitive?.contentOrNull ?: return@forEachIndexed
                val name = obj["name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: "未命名助手"
                val desc = obj["description"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val prompt = obj["prompt"]?.jsonPrimitive?.contentOrNull.orEmpty()
                assistants.add(
                    AssistantEntity(
                        id = "cs-ast-${UUID.randomUUID()}",
                        name = name,
                        description = desc,
                        corePrompt = prompt,
                        moduleIdsJson = "[]",
                        sourceApp = BackupSource.CHERRY_STUDIO.wireName,
                        externalId = extId,
                        sortOrder = idx + 10,
                        createdAt = now,
                        updatedAt = now
                    )
                )
                obj["topics"]?.let { topicsEl ->
                    runCatching { topicsEl.jsonArray }.getOrNull()?.forEach { tEl ->
                        val tObj = runCatching { tEl.jsonObject }.getOrNull() ?: return@forEach
                        val tid = tObj["id"]?.jsonPrimitive?.contentOrNull ?: return@forEach
                        val tName = tObj["name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: "未命名会话"
                        val created = normalizeEpochMillis(parseIsoOrLong(tObj["createdAt"]?.jsonPrimitive?.contentOrNull)) ?: 0L
                        val updated = normalizeEpochMillis(parseIsoOrLong(tObj["updatedAt"]?.jsonPrimitive?.contentOrNull)) ?: created
                        topicMeta[tid] = CsTopicMeta(tid, extId, tName, created, updated)
                    }
                }
            }
            return CsPersistData(assistants, topicMeta, providers)
        }

        private fun parsePersistProviders(root: JsonObject, json: Json): List<RestorableProvider> {
            val llmStr = root["llm"]?.jsonPrimitive?.contentOrNull ?: return emptyList()
            val llmObj = runCatching { json.parseToJsonElement(llmStr).jsonObject }.getOrNull() ?: return emptyList()
            val provArr = llmObj["providers"]?.let { runCatching { it.jsonArray }.getOrNull() } ?: return emptyList()
            return provArr.mapNotNull { el ->
                val obj = runCatching { el.jsonObject }.getOrNull() ?: return@mapNotNull null
                val apiKey = obj["apiKey"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
                val enabled = obj["enabled"]?.jsonPrimitive?.contentOrNull?.toBooleanStrictOrNull() == true
                val models = obj["models"]?.let { runCatching { it.jsonArray }.getOrNull() }.orEmpty().mapNotNull { mEl ->
                    val mObj = runCatching { mEl.jsonObject }.getOrNull() ?: return@mapNotNull null
                    val id = mObj["id"]?.jsonPrimitive?.contentOrNull?.trim() ?: return@mapNotNull null
                    if (id.isEmpty()) return@mapNotNull null
                    val name = mObj["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                    RestorableModel(baseModelId = id, displayName = name.ifBlank { id.substringAfterLast('/') })
                }
                if (apiKey.isBlank() && !(enabled && models.isNotEmpty())) return@mapNotNull null
                val rawType = obj["type"]?.jsonPrimitive?.contentOrNull
                val apiHost = obj["apiHost"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
                val type = ProviderRestoreHelper.inferProviderType(rawType, apiHost)
                val name = obj["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty().ifBlank { type.label }
                RestorableProvider(
                    name = name,
                    type = type,
                    baseUrl = apiHost.ifBlank { type.defaultBaseUrl },
                    apiKey = apiKey,
                    enabled = enabled,
                    models = models
                )
            }
        }

        internal fun parseIsoOrLong(raw: String?): Long? {
            if (raw.isNullOrBlank()) return null
            raw.toLongOrNull()?.let { return it }
            return runCatching {
                java.time.Instant.parse(raw).toEpochMilli()
            }.getOrNull()
        }

        internal fun scanCherryStudioFile(
            jsonFile: File,
            displayName: String,
            displaySizeBytes: Long,
            existingExternalIds: Set<String>
        ): ImportScanResult {
            var providerCount = 0
            var assistantCount = 0
            val indexedTopicIds = mutableSetOf<String>()
            var nodeCount = 0
            var conflictCount = 0
            val topicIdsInIdb = mutableListOf<String>()

            StreamingJsonReader(InputStreamReader(FileInputStream(jsonFile).buffered(), Charsets.UTF_8)).use { r ->
                r.beginObject()
                while (r.hasNext()) {
                    when (r.nextName()) {
                        "localStorage" -> {
                            if (r.peek() == JsonToken.BEGIN_OBJECT) {
                                r.beginObject()
                                while (r.hasNext()) {
                                    if (r.nextName() == "persist:cherry-studio" && r.peek() == JsonToken.STRING) {
                                        val persist = parsePersistJson(r.nextString())
                                        providerCount = persist.providers.size
                                        assistantCount = persist.assistants.size
                                        indexedTopicIds.addAll(persist.topicMetaById.keys)
                                    } else {
                                        r.skipValue()
                                    }
                                }
                                r.endObject()
                            } else r.skipValue()
                        }
                        "indexedDB" -> {
                            if (r.peek() == JsonToken.BEGIN_OBJECT) {
                                r.beginObject()
                                while (r.hasNext()) {
                                    if (r.nextName() == "topics" && r.peek() == JsonToken.BEGIN_ARRAY) {
                                        r.beginArray()
                                        while (r.hasNext()) {
                                            if (r.peek() == JsonToken.BEGIN_OBJECT) {
                                                var tid = ""
                                                var msgs = 0
                                                r.beginObject()
                                                while (r.hasNext()) {
                                                    when (r.nextName()) {
                                                        "id" -> tid = if (r.peek() == JsonToken.STRING) r.nextString() else { r.skipValue(); "" }
                                                        "messages" -> {
                                                            if (r.peek() == JsonToken.BEGIN_ARRAY) {
                                                                r.beginArray()
                                                                while (r.hasNext()) {
                                                                    r.skipValue()
                                                                    msgs++
                                                                }
                                                                r.endArray()
                                                            } else r.skipValue()
                                                        }
                                                        else -> r.skipValue()
                                                    }
                                                }
                                                r.endObject()
                                                if (tid.isNotEmpty()) {
                                                    topicIdsInIdb.add(tid)
                                                    if (tid in existingExternalIds) conflictCount++
                                                }
                                                nodeCount += msgs
                                            } else r.skipValue()
                                        }
                                        r.endArray()
                                    } else {
                                        r.skipValue()
                                    }
                                }
                                r.endObject()
                            } else r.skipValue()
                        }
                        else -> r.skipValue()
                    }
                }
                r.endObject()
            }

            val orphanCount = topicIdsInIdb.count { it !in indexedTopicIds }
            return ImportScanResult(
                source = BackupSource.CHERRY_STUDIO,
                fileName = displayName,
                fileSizeBytes = displaySizeBytes,
                providerCount = providerCount,
                assistantCount = assistantCount,
                conversationCount = topicIdsInIdb.size,
                nodeCount = nodeCount,
                variantCount = nodeCount,
                orphanTopicCount = orphanCount,
                conflictCount = conflictCount
            )
        }

        internal fun parsePersistFromFile(jsonFile: File): CsPersistData {
            StreamingJsonReader(InputStreamReader(FileInputStream(jsonFile).buffered(), Charsets.UTF_8)).use { r ->
                r.beginObject()
                while (r.hasNext()) {
                    if (r.nextName() == "localStorage" && r.peek() == JsonToken.BEGIN_OBJECT) {
                        r.beginObject()
                        while (r.hasNext()) {
                            if (r.nextName() == "persist:cherry-studio" && r.peek() == JsonToken.STRING) {
                                return parsePersistJson(r.nextString())
                            } else {
                                r.skipValue()
                            }
                        }
                        r.endObject()
                    } else {
                        r.skipValue()
                    }
                }
                r.endObject()
            }
            return CsPersistData(emptyList(), emptyMap())
        }

        internal fun streamMessageBlocksIntoStore(
            jsonFile: File,
            store: BlockStore,
            onCount: (Int) -> Unit
        ) {
            val batch = ArrayList<CsBlock>(500)
            var total = 0
            StreamingJsonReader(InputStreamReader(FileInputStream(jsonFile).buffered(), Charsets.UTF_8)).use { r ->
                r.beginObject()
                while (r.hasNext()) {
                    if (r.nextName() == "indexedDB" && r.peek() == JsonToken.BEGIN_OBJECT) {
                        r.beginObject()
                        while (r.hasNext()) {
                            if (r.nextName() == "message_blocks" && r.peek() == JsonToken.BEGIN_ARRAY) {
                                r.beginArray()
                                while (r.hasNext()) {
                                    if (r.peek() == JsonToken.BEGIN_OBJECT) {
                                        var id = ""
                                        var type = "main_text"
                                        var content = ""
                                        r.beginObject()
                                        while (r.hasNext()) {
                                            when (r.nextName()) {
                                                "id" -> id = if (r.peek() == JsonToken.STRING) r.nextString() else { r.skipValue(); "" }
                                                "type" -> type = if (r.peek() == JsonToken.STRING) r.nextString() else { r.skipValue(); "main_text" }
                                                "content" -> content = if (r.peek() == JsonToken.STRING) r.nextString() else { r.skipValue(); "" }
                                                else -> r.skipValue()
                                            }
                                        }
                                        r.endObject()
                                        if (id.isNotEmpty()) {
                                            batch.add(CsBlock(id, type, content))
                                            total++
                                            if (batch.size >= 500) {
                                                store.putBatch(batch)
                                                batch.clear()
                                                onCount(total)
                                            }
                                        }
                                    } else r.skipValue()
                                }
                                r.endArray()
                            } else r.skipValue()
                        }
                        r.endObject()
                    } else r.skipValue()
                }
                r.endObject()
            }
            if (batch.isNotEmpty()) {
                store.putBatch(batch)
                onCount(total)
            }
        }

        internal suspend fun streamTopics(
            jsonFile: File,
            onTopic: suspend (topicId: String, messages: List<JsonObject>) -> Unit
        ) {
            val json = Json { ignoreUnknownKeys = true; isLenient = true }
            StreamingJsonReader(InputStreamReader(FileInputStream(jsonFile).buffered(), Charsets.UTF_8)).use { r ->
                r.beginObject()
                while (r.hasNext()) {
                    if (r.nextName() == "indexedDB" && r.peek() == JsonToken.BEGIN_OBJECT) {
                        r.beginObject()
                        while (r.hasNext()) {
                            if (r.nextName() == "topics" && r.peek() == JsonToken.BEGIN_ARRAY) {
                                r.beginArray()
                                while (r.hasNext()) {
                                    if (r.peek() == JsonToken.BEGIN_OBJECT) {
                                        var tid = ""
                                        val messages = mutableListOf<JsonObject>()
                                        r.beginObject()
                                        while (r.hasNext()) {
                                            when (r.nextName()) {
                                                "id" -> tid = if (r.peek() == JsonToken.STRING) r.nextString() else { r.skipValue(); "" }
                                                "messages" -> {
                                                    if (r.peek() == JsonToken.BEGIN_ARRAY) {
                                                        r.beginArray()
                                                        while (r.hasNext()) {
                                                            val raw = r.readRawJson()
                                                            runCatching { json.parseToJsonElement(raw).jsonObject }
                                                                .getOrNull()?.let { messages.add(it) }
                                                        }
                                                        r.endArray()
                                                    } else r.skipValue()
                                                }
                                                else -> r.skipValue()
                                            }
                                        }
                                        r.endObject()
                                        if (tid.isNotEmpty()) onTopic(tid, messages)
                                    } else r.skipValue()
                                }
                                r.endArray()
                            } else r.skipValue()
                        }
                        r.endObject()
                    } else r.skipValue()
                }
                r.endObject()
            }
        }
    }
}
