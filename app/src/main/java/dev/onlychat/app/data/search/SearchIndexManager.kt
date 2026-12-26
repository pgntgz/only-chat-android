package dev.onlychat.app.data.search

import androidx.room.execSQL
import androidx.room.immediateTransaction
import androidx.room.useReaderConnection
import androidx.room.useWriterConnection
import dev.onlychat.app.data.db.ConversationEntity
import dev.onlychat.app.data.db.ConversationSummary
import dev.onlychat.app.data.db.MessageVariantEntity
import dev.onlychat.app.data.db.OnlyChatDatabase
import dev.onlychat.app.data.prefs.UiPrefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield

enum class SearchMatchTier {
    EXACT,
    FUZZY
}

data class FtsSearchHit(
    val summary: ConversationSummary,
    val targetNodeId: String?,
    val snippet: String?,
    val matchTier: SearchMatchTier,
    val isCrossMessage: Boolean = false,
    val matchedTerms: List<String> = emptyList(),
    val score: Double = 0.0
)

data class SearchIndexState(
    val indexedCount: Int = 0,
    val totalCount: Int = 0,
    val isIndexing: Boolean = false,
    val isReady: Boolean = false,
    val lastError: String? = null
)

/**
 * Manages the standalone raw-SQL SQLite FTS5 virtual table `message_search_fts`
 * without any Room `@Fts4` / `@Fts5` entity annotation traps.
 *
 * Uses Room 2.7 `PooledConnection.usePrepared` / `androidx.room.execSQL` under `BundledSQLiteDriver`.
 */
class SearchIndexManager(
    private val db: OnlyChatDatabase,
    private val uiPrefs: UiPrefs? = null
) {
    private val indexMutex = Mutex()
    private val _indexState = MutableStateFlow(SearchIndexState())
    val indexState: StateFlow<SearchIndexState> = _indexState.asStateFlow()

    companion object {
        const val CURRENT_FTS_INDEX_VERSION = 1
        private const val INDEX_BATCH_SIZE = 500
        private const val MAX_EXACT_RESULTS = 120
        private const val MAX_FUZZY_RESULTS = 40
        private const val FUZZY_TRIGGER_THRESHOLD = 5
        private const val TITLE_ROW_PREFIX = "title:"
        private const val FTS_TABLE = OnlyChatDatabase.FTS_TABLE_NAME
        private const val FTS_MAP_TABLE = OnlyChatDatabase.FTS_MAP_TABLE_NAME

        fun titleRowId(conversationId: String): String = "$TITLE_ROW_PREFIX$conversationId"
    }

    // -------------------------------------------------------------------------
    // Transactional write / sync hooks (O(log M) via fts_doc_map B-tree rowid!)
    // -------------------------------------------------------------------------

    private suspend fun androidx.room.TransactionScope<*>.deleteByDocKeyFast(docKey: String) {
        var existingRowId: Long? = null
        usePrepared("SELECT `ftsRowId` FROM `$FTS_MAP_TABLE` WHERE `docKey` = ?") { q ->
            q.bindText(1, docKey)
            if (q.step()) existingRowId = q.getLong(0)
        }
        val rowId = existingRowId ?: return
        usePrepared("DELETE FROM `$FTS_TABLE` WHERE `rowid` = ?") { del ->
            del.bindLong(1, rowId)
            del.step()
        }
        usePrepared("DELETE FROM `$FTS_MAP_TABLE` WHERE `docKey` = ?") { del ->
            del.bindText(1, docKey)
            del.step()
        }
    }

    private suspend fun androidx.room.TransactionScope<*>.lastInsertRowId(): Long {
        return usePrepared("SELECT last_insert_rowid()") { q ->
            if (q.step()) q.getLong(0) else -1L
        }
    }

    suspend fun upsertConversationTitle(
        conversationId: String,
        assistantId: String,
        title: String
    ) = withContext(Dispatchers.IO) {
        val docKey = titleRowId(conversationId)
        val tokens = CjkSearchNormalizer.normalizeForIndex(title)
        db.useWriterConnection { transactor ->
            transactor.immediateTransaction {
                deleteByDocKeyFast(docKey)
                if (tokens.isNotEmpty()) {
                    usePrepared(
                        "INSERT INTO `$FTS_TABLE` (variantId, nodeId, conversationId, assistantId, titleTokens, contentTokens) VALUES (?, '', ?, ?, ?, '')"
                    ) { ins ->
                        ins.bindText(1, docKey)
                        ins.bindText(2, conversationId)
                        ins.bindText(3, assistantId)
                        ins.bindText(4, tokens)
                        ins.step()
                    }
                    val ftsRowId = lastInsertRowId()
                    if (ftsRowId > 0L) {
                        usePrepared(
                            "INSERT OR REPLACE INTO `$FTS_MAP_TABLE` (`docKey`, `ftsRowId`, `nodeId`, `conversationId`, `assistantId`) VALUES (?, ?, '', ?, ?)"
                        ) { ins ->
                            ins.bindText(1, docKey)
                            ins.bindLong(2, ftsRowId)
                            ins.bindText(3, conversationId)
                            ins.bindText(4, assistantId)
                            ins.step()
                        }
                    }
                }
            }
        }
    }

    suspend fun upsertVariant(
        variant: MessageVariantEntity,
        assistantId: String
    ) = withContext(Dispatchers.IO) {
        val tokens = CjkSearchNormalizer.normalizeForIndex(variant.plainText)
        db.useWriterConnection { transactor ->
            transactor.immediateTransaction {
                deleteByDocKeyFast(variant.id)
                if (tokens.isNotEmpty()) {
                    usePrepared(
                        "INSERT INTO `$FTS_TABLE` (variantId, nodeId, conversationId, assistantId, titleTokens, contentTokens) VALUES (?, ?, ?, ?, '', ?)"
                    ) { ins ->
                        ins.bindText(1, variant.id)
                        ins.bindText(2, variant.nodeId)
                        ins.bindText(3, variant.conversationId)
                        ins.bindText(4, assistantId)
                        ins.bindText(5, tokens)
                        ins.step()
                    }
                    val ftsRowId = lastInsertRowId()
                    if (ftsRowId > 0L) {
                        usePrepared(
                            "INSERT OR REPLACE INTO `$FTS_MAP_TABLE` (`docKey`, `ftsRowId`, `nodeId`, `conversationId`, `assistantId`) VALUES (?, ?, ?, ?, ?)"
                        ) { ins ->
                            ins.bindText(1, variant.id)
                            ins.bindLong(2, ftsRowId)
                            ins.bindText(3, variant.nodeId)
                            ins.bindText(4, variant.conversationId)
                            ins.bindText(5, assistantId)
                            ins.step()
                        }
                    }
                }
            }
        }
    }

    /**
     * Pure append-only batch indexer for freshly minted UUIDs (e.g. branch / copy conversation).
     * Skips all DELETE probes completely, avoiding any lock contention or O(N*M) scans.
     */
    suspend fun indexNewBatch(
        conversations: List<ConversationEntity>,
        variants: List<MessageVariantEntity>,
        assistantIdByConv: Map<String, String>
    ) = withContext(Dispatchers.IO) {
        if (conversations.isEmpty() && variants.isEmpty()) return@withContext
        // Pre-tokenize outside the SQLite write lock so DB stays responsive
        val preparedConvs = conversations.mapNotNull { c ->
            val tokens = CjkSearchNormalizer.normalizeForIndex(c.title)
            if (tokens.isEmpty()) null else Triple(c, titleRowId(c.id), tokens)
        }
        val preparedVars = variants.mapNotNull { v ->
            val tokens = CjkSearchNormalizer.normalizeForIndex(v.plainText)
            if (tokens.isEmpty()) null else Triple(v, assistantIdByConv[v.conversationId].orEmpty(), tokens)
        }
        if (preparedConvs.isEmpty() && preparedVars.isEmpty()) return@withContext

        db.useWriterConnection { transactor ->
            transactor.immediateTransaction {
                if (preparedConvs.isNotEmpty()) {
                    for ((c, docKey, tokens) in preparedConvs) {
                        usePrepared(
                            "INSERT INTO `$FTS_TABLE` (variantId, nodeId, conversationId, assistantId, titleTokens, contentTokens) VALUES (?, '', ?, ?, ?, '')"
                        ) { ins ->
                            ins.bindText(1, docKey)
                            ins.bindText(2, c.id)
                            ins.bindText(3, c.assistantId)
                            ins.bindText(4, tokens)
                            ins.step()
                        }
                        val ftsRowId = lastInsertRowId()
                        if (ftsRowId > 0L) {
                            usePrepared(
                                "INSERT OR REPLACE INTO `$FTS_MAP_TABLE` (`docKey`, `ftsRowId`, `nodeId`, `conversationId`, `assistantId`) VALUES (?, ?, '', ?, ?)"
                            ) { mIns ->
                                mIns.bindText(1, docKey)
                                mIns.bindLong(2, ftsRowId)
                                mIns.bindText(3, c.id)
                                mIns.bindText(4, c.assistantId)
                                mIns.step()
                            }
                        }
                    }
                }
                if (preparedVars.isNotEmpty()) {
                    for ((v, assistantId, tokens) in preparedVars) {
                        usePrepared(
                            "INSERT INTO `$FTS_TABLE` (variantId, nodeId, conversationId, assistantId, titleTokens, contentTokens) VALUES (?, ?, ?, ?, '', ?)"
                        ) { ins ->
                            ins.bindText(1, v.id)
                            ins.bindText(2, v.nodeId)
                            ins.bindText(3, v.conversationId)
                            ins.bindText(4, assistantId)
                            ins.bindText(5, tokens)
                            ins.step()
                        }
                        val ftsRowId = lastInsertRowId()
                        if (ftsRowId > 0L) {
                            usePrepared(
                                "INSERT OR REPLACE INTO `$FTS_MAP_TABLE` (`docKey`, `ftsRowId`, `nodeId`, `conversationId`, `assistantId`) VALUES (?, ?, ?, ?, ?)"
                            ) { mIns ->
                                mIns.bindText(1, v.id)
                                mIns.bindLong(2, ftsRowId)
                                mIns.bindText(3, v.nodeId)
                                mIns.bindText(4, v.conversationId)
                                mIns.bindText(5, assistantId)
                                mIns.step()
                            }
                        }
                    }
                }
            }
        }
    }

    suspend fun indexImportBatch(
        conversations: List<ConversationEntity>,
        variants: List<MessageVariantEntity>,
        assistantIdByConv: Map<String, String>
    ) = withContext(Dispatchers.IO) {
        if (conversations.isEmpty() && variants.isEmpty()) return@withContext
        val preparedConvs = conversations.map { c ->
            Triple(c, titleRowId(c.id), CjkSearchNormalizer.normalizeForIndex(c.title))
        }
        val preparedVars = variants.map { v ->
            Triple(v, assistantIdByConv[v.conversationId].orEmpty(), CjkSearchNormalizer.normalizeForIndex(v.plainText))
        }
        db.useWriterConnection { transactor ->
            transactor.immediateTransaction {
                for ((c, docKey, tokens) in preparedConvs) {
                    deleteByDocKeyFast(docKey)
                    if (tokens.isNotEmpty()) {
                        usePrepared(
                            "INSERT INTO `$FTS_TABLE` (variantId, nodeId, conversationId, assistantId, titleTokens, contentTokens) VALUES (?, '', ?, ?, ?, '')"
                        ) { ins ->
                            ins.bindText(1, docKey)
                            ins.bindText(2, c.id)
                            ins.bindText(3, c.assistantId)
                            ins.bindText(4, tokens)
                            ins.step()
                        }
                        val ftsRowId = lastInsertRowId()
                        if (ftsRowId > 0L) {
                            usePrepared(
                                "INSERT OR REPLACE INTO `$FTS_MAP_TABLE` (`docKey`, `ftsRowId`, `nodeId`, `conversationId`, `assistantId`) VALUES (?, ?, '', ?, ?)"
                            ) { mIns ->
                                mIns.bindText(1, docKey)
                                mIns.bindLong(2, ftsRowId)
                                mIns.bindText(3, c.id)
                                mIns.bindText(4, c.assistantId)
                                mIns.step()
                            }
                        }
                    }
                }
                for ((v, assistantId, tokens) in preparedVars) {
                    deleteByDocKeyFast(v.id)
                    if (tokens.isNotEmpty()) {
                        usePrepared(
                            "INSERT INTO `$FTS_TABLE` (variantId, nodeId, conversationId, assistantId, titleTokens, contentTokens) VALUES (?, ?, ?, ?, '', ?)"
                        ) { ins ->
                            ins.bindText(1, v.id)
                            ins.bindText(2, v.nodeId)
                            ins.bindText(3, v.conversationId)
                            ins.bindText(4, assistantId)
                            ins.bindText(5, tokens)
                            ins.step()
                        }
                        val ftsRowId = lastInsertRowId()
                        if (ftsRowId > 0L) {
                            usePrepared(
                                "INSERT OR REPLACE INTO `$FTS_MAP_TABLE` (`docKey`, `ftsRowId`, `nodeId`, `conversationId`, `assistantId`) VALUES (?, ?, ?, ?, ?)"
                            ) { mIns ->
                                mIns.bindText(1, v.id)
                                mIns.bindLong(2, ftsRowId)
                                mIns.bindText(3, v.nodeId)
                                mIns.bindText(4, v.conversationId)
                                mIns.bindText(5, assistantId)
                                mIns.step()
                            }
                        }
                    }
                }
            }
        }
    }

    suspend fun deleteConversation(conversationId: String) = withContext(Dispatchers.IO) {
        db.useWriterConnection { transactor ->
            transactor.immediateTransaction {
                val rowIds = usePrepared("SELECT `ftsRowId` FROM `$FTS_MAP_TABLE` WHERE `conversationId` = ?") { q ->
                    q.bindText(1, conversationId)
                    buildList { while (q.step()) add(q.getLong(0)) }
                }
                if (rowIds.isNotEmpty()) {
                    usePrepared("DELETE FROM `$FTS_TABLE` WHERE `rowid` = ?") { del ->
                        for (rid in rowIds) {
                            del.reset()
                            del.bindLong(1, rid)
                            del.step()
                        }
                    }
                    usePrepared("DELETE FROM `$FTS_MAP_TABLE` WHERE `conversationId` = ?") { del ->
                        del.bindText(1, conversationId)
                        del.step()
                    }
                }
            }
        }
    }

    suspend fun deleteNode(nodeId: String) = deleteNodes(listOf(nodeId))

    suspend fun deleteNodes(nodeIds: List<String>) = withContext(Dispatchers.IO) {
        if (nodeIds.isEmpty()) return@withContext
        db.useWriterConnection { transactor ->
            transactor.immediateTransaction {
                val rowIds = mutableListOf<Long>()
                usePrepared("SELECT `ftsRowId` FROM `$FTS_MAP_TABLE` WHERE `nodeId` = ?") { q ->
                    for (nodeId in nodeIds) {
                        q.reset()
                        q.bindText(1, nodeId)
                        while (q.step()) rowIds += q.getLong(0)
                    }
                }
                if (rowIds.isNotEmpty()) {
                    usePrepared("DELETE FROM `$FTS_TABLE` WHERE `rowid` = ?") { del ->
                        for (rid in rowIds) {
                            del.reset()
                            del.bindLong(1, rid)
                            del.step()
                        }
                    }
                    usePrepared("DELETE FROM `$FTS_MAP_TABLE` WHERE `nodeId` = ?") { del ->
                        for (nodeId in nodeIds) {
                            del.reset()
                            del.bindText(1, nodeId)
                            del.step()
                        }
                    }
                }
            }
        }
    }

    suspend fun updateConversationAssistant(
        conversationId: String,
        newAssistantId: String
    ) = withContext(Dispatchers.IO) {
        db.useWriterConnection { transactor ->
            transactor.immediateTransaction {
                val rowIds = usePrepared("SELECT `ftsRowId` FROM `$FTS_MAP_TABLE` WHERE `conversationId` = ?") { q ->
                    q.bindText(1, conversationId)
                    buildList { while (q.step()) add(q.getLong(0)) }
                }
                if (rowIds.isNotEmpty()) {
                    usePrepared("UPDATE `$FTS_TABLE` SET `assistantId` = ? WHERE `rowid` = ?") { upd ->
                        for (rid in rowIds) {
                            upd.reset()
                            upd.bindText(1, newAssistantId)
                            upd.bindLong(2, rid)
                            upd.step()
                        }
                    }
                    usePrepared("UPDATE `$FTS_MAP_TABLE` SET `assistantId` = ? WHERE `conversationId` = ?") { upd ->
                        upd.bindText(1, newAssistantId)
                        upd.bindText(2, conversationId)
                        upd.step()
                    }
                }
            }
        }
    }

    suspend fun reassignAssistant(
        fromAssistantId: String,
        toAssistantId: String
    ) = withContext(Dispatchers.IO) {
        db.useWriterConnection { transactor ->
            transactor.immediateTransaction {
                val rowIds = usePrepared("SELECT `ftsRowId` FROM `$FTS_MAP_TABLE` WHERE `assistantId` = ?") { q ->
                    q.bindText(1, fromAssistantId)
                    buildList { while (q.step()) add(q.getLong(0)) }
                }
                if (rowIds.isNotEmpty()) {
                    usePrepared("UPDATE `$FTS_TABLE` SET `assistantId` = ? WHERE `rowid` = ?") { upd ->
                        for (rid in rowIds) {
                            upd.reset()
                            upd.bindText(1, toAssistantId)
                            upd.bindLong(2, rid)
                            upd.step()
                        }
                    }
                    usePrepared("UPDATE `$FTS_MAP_TABLE` SET `assistantId` = ? WHERE `assistantId` = ?") { upd ->
                        upd.bindText(1, toAssistantId)
                        upd.bindText(2, fromAssistantId)
                        upd.step()
                    }
                }
            }
        }
    }

    // -------------------------------------------------------------------------
    // Background backfill & manual rebuild
    // -------------------------------------------------------------------------

    suspend fun refreshIndexCount() = withContext(Dispatchers.IO) {
        val total = runCatching {
            db.conversationDao().count() + db.messageDao().countIndexableVariants()
        }.getOrDefault(0)
        val indexed = runCatching { countFtsRows() }.getOrDefault(0)
        val ready = (uiPrefs?.ftsIndexVersion?.value ?: CURRENT_FTS_INDEX_VERSION) >= CURRENT_FTS_INDEX_VERSION
        _indexState.value = _indexState.value.copy(
            indexedCount = indexed,
            totalCount = total,
            isReady = ready && !_indexState.value.isIndexing
        )
    }

    suspend fun ensureIndexUpToDate() = withContext(Dispatchers.IO) {
        val currentVersion = uiPrefs?.ftsIndexVersion?.value ?: 0
        if (currentVersion >= CURRENT_FTS_INDEX_VERSION) {
            // Self-heal fts_doc_map if empty while FTS5 has rows
            val ftsCount = runCatching { countFtsRows() }.getOrDefault(0)
            val mapCount = runCatching { countMapRows() }.getOrDefault(0)
            if (ftsCount > 0 && mapCount == 0) {
                runCatching {
                    db.useWriterConnection { transactor ->
                        transactor.immediateTransaction {
                            execSQL(OnlyChatDatabase.POPULATE_FTS_MAP_SQL)
                        }
                    }
                }
            }
            refreshIndexCount()
            return@withContext
        }
        rebuildIndex()
    }

    suspend fun rebuildIndex(): Result<Int> = withContext(Dispatchers.IO) {
        indexMutex.withLock {
            runCatching {
                val conversations = db.conversationDao().getAllForIndex()
                val totalVariants = db.messageDao().countIndexableVariants()
                val total = conversations.size + totalVariants

                _indexState.value = SearchIndexState(
                    indexedCount = 0,
                    totalCount = total,
                    isIndexing = true,
                    isReady = false,
                    lastError = null
                )

                db.useWriterConnection { transactor ->
                    transactor.immediateTransaction {
                        execSQL("DELETE FROM `$FTS_TABLE`")
                        execSQL("DELETE FROM `$FTS_MAP_TABLE`")
                    }
                }

                var processed = 0

                conversations.chunked(INDEX_BATCH_SIZE).forEach { chunk ->
                    val tokenized = chunk.map { c -> Triple(c, titleRowId(c.id), CjkSearchNormalizer.normalizeForIndex(c.title)) }
                    db.useWriterConnection { transactor ->
                        transactor.immediateTransaction {
                            for ((c, docKey, tokens) in tokenized) {
                                if (tokens.isNotEmpty()) {
                                    usePrepared(
                                        "INSERT INTO `$FTS_TABLE` (variantId, nodeId, conversationId, assistantId, titleTokens, contentTokens) VALUES (?, '', ?, ?, ?, '')"
                                    ) { ins ->
                                        ins.bindText(1, docKey)
                                        ins.bindText(2, c.id)
                                        ins.bindText(3, c.assistantId)
                                        ins.bindText(4, tokens)
                                        ins.step()
                                    }
                                    val ftsRowId = lastInsertRowId()
                                    if (ftsRowId > 0L) {
                                        usePrepared(
                                            "INSERT OR REPLACE INTO `$FTS_MAP_TABLE` (`docKey`, `ftsRowId`, `nodeId`, `conversationId`, `assistantId`) VALUES (?, ?, '', ?, ?)"
                                        ) { mIns ->
                                            mIns.bindText(1, docKey)
                                            mIns.bindLong(2, ftsRowId)
                                            mIns.bindText(3, c.id)
                                            mIns.bindText(4, c.assistantId)
                                            mIns.step()
                                        }
                                    }
                                }
                                processed++
                            }
                        }
                    }
                    _indexState.value = _indexState.value.copy(indexedCount = processed)
                    yield()
                }

                var lastVariantId = ""
                while (true) {
                    val page = db.messageDao().getVariantsForIndexAfter(lastVariantId, INDEX_BATCH_SIZE)
                    if (page.isEmpty()) break
                    val tokenized = page.map { row -> row to CjkSearchNormalizer.normalizeForIndex(row.plainText) }
                    db.useWriterConnection { transactor ->
                        transactor.immediateTransaction {
                            for ((row, tokens) in tokenized) {
                                if (tokens.isNotEmpty()) {
                                    usePrepared(
                                        "INSERT INTO `$FTS_TABLE` (variantId, nodeId, conversationId, assistantId, titleTokens, contentTokens) VALUES (?, ?, ?, ?, '', ?)"
                                    ) { ins ->
                                        ins.bindText(1, row.variantId)
                                        ins.bindText(2, row.nodeId)
                                        ins.bindText(3, row.conversationId)
                                        ins.bindText(4, row.assistantId)
                                        ins.bindText(5, tokens)
                                        ins.step()
                                    }
                                    val ftsRowId = lastInsertRowId()
                                    if (ftsRowId > 0L) {
                                        usePrepared(
                                            "INSERT OR REPLACE INTO `$FTS_MAP_TABLE` (`docKey`, `ftsRowId`, `nodeId`, `conversationId`, `assistantId`) VALUES (?, ?, ?, ?, ?)"
                                        ) { mIns ->
                                            mIns.bindText(1, row.variantId)
                                            mIns.bindLong(2, ftsRowId)
                                            mIns.bindText(3, row.nodeId)
                                            mIns.bindText(4, row.conversationId)
                                            mIns.bindText(5, row.assistantId)
                                            mIns.step()
                                        }
                                    }
                                }
                                processed++
                            }
                        }
                    }
                    lastVariantId = page.last().variantId
                    _indexState.value = _indexState.value.copy(indexedCount = processed)
                    yield()
                }

                uiPrefs?.setFtsIndexVersion(CURRENT_FTS_INDEX_VERSION)
                val finalCount = countFtsRows()
                _indexState.value = SearchIndexState(
                    indexedCount = finalCount,
                    totalCount = total,
                    isIndexing = false,
                    isReady = true,
                    lastError = null
                )
                finalCount
            }.onFailure { err ->
                _indexState.value = _indexState.value.copy(
                    isIndexing = false,
                    lastError = err.message ?: "索引构建失败"
                )
            }
        }
    }

    private suspend fun countFtsRows(): Int {
        return db.useReaderConnection { transactor ->
            transactor.usePrepared("SELECT COUNT(*) FROM `$FTS_TABLE`") { stmt ->
                if (stmt.step()) stmt.getLong(0).toInt() else 0
            }
        }
    }

    private suspend fun countMapRows(): Int {
        return db.useReaderConnection { transactor ->
            transactor.usePrepared("SELECT COUNT(*) FROM `$FTS_MAP_TABLE`") { stmt ->
                if (stmt.step()) stmt.getLong(0).toInt() else 0
            }
        }
    }

    // -------------------------------------------------------------------------
    // 3-Tier Search Execution (L1 Exact -> L2 Cross-Message -> L3 2-gram Fuzzy)
    // -------------------------------------------------------------------------

    private data class RawFtsMatch(
        val variantId: String,
        val nodeId: String,
        val conversationId: String,
        val bm25Score: Double
    )

    suspend fun search(
        rawQuery: String,
        assistantId: String? = null
    ): Result<List<FtsSearchHit>> = withContext(Dispatchers.IO) {
        runCatching {
            val compiledTerms = FtsQueryCompiler.compileTerms(rawQuery)
            if (compiledTerms.isEmpty()) return@runCatching emptyList()
            val rawTerms = compiledTerms.map { it.rawTerm }

            val results = ArrayList<FtsSearchHit>()
            val seenConvIds = HashSet<String>()

            // ---- L1: Single-message or title exact multi-term AND (BM25 ranked) ----
            val exactAndExpr = FtsQueryCompiler.compileExactAnd(compiledTerms)
            val l1Raw = queryFtsMatches(
                matchExpr = exactAndExpr,
                assistantId = assistantId,
                limit = MAX_EXACT_RESULTS * 3
            )
            val l1BestByConv = LinkedHashMap<String, RawFtsMatch>()
            for (m in l1Raw) {
                if (m.conversationId !in l1BestByConv) {
                    l1BestByConv[m.conversationId] = m
                    if (l1BestByConv.size >= MAX_EXACT_RESULTS) break
                }
            }

            if (l1BestByConv.isNotEmpty()) {
                val convMap = db.conversationDao().getByIds(l1BestByConv.keys.toList())
                    .associateBy { it.id }
                val variantIds = l1BestByConv.values
                    .map { it.variantId }
                    .filterNot { it.startsWith(TITLE_ROW_PREFIX) }
                val snippetMap = if (variantIds.isNotEmpty()) {
                    db.messageDao().getVariantsByIds(variantIds).associateBy { it.id }
                } else {
                    emptyMap()
                }
                for ((convId, match) in l1BestByConv) {
                    val conv = convMap[convId] ?: continue
                    val variantRow = snippetMap[match.variantId]
                    results.add(
                        FtsSearchHit(
                            summary = conv.toSummary(),
                            targetNodeId = variantRow?.nodeId?.takeIf { it.isNotBlank() },
                            snippet = variantRow?.plainText,
                            matchTier = SearchMatchTier.EXACT,
                            isCrossMessage = false,
                            matchedTerms = rawTerms,
                            score = -match.bm25Score
                        )
                    )
                    seenConvIds.add(convId)
                }
            }

            // ---- L2: Same-conversation cross-message intersection ----
            if (compiledTerms.size >= 2 && seenConvIds.size < MAX_EXACT_RESULTS) {
                var intersected: Set<String>? = null
                for (term in compiledTerms) {
                    val convsForTerm = queryMatchingConversations(term.ftsExpr, assistantId, limit = 600)
                    intersected = if (intersected == null) convsForTerm else intersected.intersect(convsForTerm)
                    if (intersected.isEmpty()) break
                }
                val l2ConvIds = intersected.orEmpty()
                    .filterNot { it in seenConvIds }
                    .take(MAX_EXACT_RESULTS - seenConvIds.size)

                if (l2ConvIds.isNotEmpty()) {
                    val convMap = db.conversationDao().getByIds(l2ConvIds).associateBy { it.id }
                    val anchorTerm = compiledTerms.maxByOrNull { it.tokens.size } ?: compiledTerms[0]
                    val anchorMatches = queryBestMatchPerConversation(
                        matchExpr = anchorTerm.ftsExpr,
                        candidateConvIds = l2ConvIds,
                        assistantId = assistantId
                    )
                    val variantIds = anchorMatches.values
                        .map { it.variantId }
                        .filterNot { it.startsWith(TITLE_ROW_PREFIX) }
                    val snippetMap = if (variantIds.isNotEmpty()) {
                        db.messageDao().getVariantsByIds(variantIds).associateBy { it.id }
                    } else {
                        emptyMap()
                    }
                    val sortedL2 = l2ConvIds
                        .mapNotNull { convMap[it] }
                        .sortedWith(compareByDescending<ConversationEntity> { it.isPinned }.thenByDescending { it.updatedAt })
                    for (conv in sortedL2) {
                        val match = anchorMatches[conv.id]
                        val variantRow = match?.let { snippetMap[it.variantId] }
                        results.add(
                            FtsSearchHit(
                                summary = conv.toSummary(),
                                targetNodeId = variantRow?.nodeId?.takeIf { it.isNotBlank() },
                                snippet = variantRow?.plainText,
                                matchTier = SearchMatchTier.EXACT,
                                isCrossMessage = true,
                                matchedTerms = rawTerms,
                                score = 0.0
                            )
                        )
                        seenConvIds.add(conv.id)
                    }
                }
            }

            // ---- L3: Overlapping 2-gram fuzzy fallback (strictly when L1+L2 < threshold) ----
            if (results.size < FUZZY_TRIGGER_THRESHOLD) {
                val fuzzyPlan = FtsQueryCompiler.compileFuzzyBigrams(compiledTerms)
                if (fuzzyPlan != null) {
                    val minMatches = FtsQueryCompiler.minFuzzyMatches(fuzzyPlan.probes.size)
                    val fuzzyRaw = queryFtsMatches(
                        matchExpr = fuzzyPlan.ftsMatchExpr,
                        assistantId = assistantId,
                        limit = 260
                    )
                    val bestByConv = LinkedHashMap<String, RawFtsMatch>()
                    for (m in fuzzyRaw) {
                        if (m.conversationId in seenConvIds) continue
                        val existing = bestByConv[m.conversationId]
                        if (existing == null || m.bm25Score < existing.bm25Score) {
                            bestByConv[m.conversationId] = m
                        }
                    }
                    if (bestByConv.isNotEmpty()) {
                        val convMap = db.conversationDao().getByIds(bestByConv.keys.toList())
                            .associateBy { it.id }
                        val variantIds = bestByConv.values
                            .map { it.variantId }
                            .filterNot { it.startsWith(TITLE_ROW_PREFIX) }
                        val snippetMap = if (variantIds.isNotEmpty()) {
                            db.messageDao().getVariantsByIds(variantIds).associateBy { it.id }
                        } else {
                            emptyMap()
                        }

                        val scoredFuzzy = ArrayList<FtsSearchHit>()
                        for ((convId, match) in bestByConv) {
                            val conv = convMap[convId] ?: continue
                            val variantRow = snippetMap[match.variantId]
                            val haystackFolded = CjkSearchNormalizer.foldForMatching(
                                "${conv.title}\n${variantRow?.plainText.orEmpty()}"
                            )
                            val matchedProbes = fuzzyPlan.probes.filter { probe ->
                                haystackFolded.contains(probe.displayText)
                            }
                            if (matchedProbes.size < minMatches) continue
                            val coverage = matchedProbes.size.toDouble() / fuzzyPlan.probes.size.toDouble()
                            val bm25Norm = (-match.bm25Score).coerceAtLeast(0.0).let { it / (it + 5.0) }
                            val score = coverage * 0.7 + bm25Norm * 0.3
                            scoredFuzzy.add(
                                FtsSearchHit(
                                    summary = conv.toSummary(),
                                    targetNodeId = variantRow?.nodeId?.takeIf { it.isNotBlank() },
                                    snippet = variantRow?.plainText,
                                    matchTier = SearchMatchTier.FUZZY,
                                    isCrossMessage = false,
                                    matchedTerms = matchedProbes.map { it.displayText },
                                    score = score
                                )
                            )
                        }
                        scoredFuzzy.sortWith(
                            compareByDescending<FtsSearchHit> { it.score }
                                .thenByDescending { it.summary.updatedAt }
                        )
                        results.addAll(scoredFuzzy.take(MAX_FUZZY_RESULTS))
                    }
                }
            }

            results
        }
    }

    private suspend fun queryFtsMatches(
        matchExpr: String,
        assistantId: String?,
        limit: Int
    ): List<RawFtsMatch> {
        if (matchExpr.isBlank()) return emptyList()
        val sql = if (assistantId.isNullOrBlank()) {
            """
            SELECT variantId, nodeId, conversationId,
                   bm25(`$FTS_TABLE`, 0.0, 0.0, 0.0, 0.0, 4.0, 1.0) AS score
            FROM `$FTS_TABLE`
            WHERE `$FTS_TABLE` MATCH ?
            ORDER BY score ASC
            LIMIT ?
            """.trimIndent()
        } else {
            """
            SELECT variantId, nodeId, conversationId,
                   bm25(`$FTS_TABLE`, 0.0, 0.0, 0.0, 0.0, 4.0, 1.0) AS score
            FROM `$FTS_TABLE`
            WHERE `$FTS_TABLE` MATCH ?
              AND assistantId = ?
            ORDER BY score ASC
            LIMIT ?
            """.trimIndent()
        }
        return db.useReaderConnection { transactor ->
            transactor.usePrepared(sql) { stmt ->
                stmt.bindText(1, matchExpr)
                if (assistantId.isNullOrBlank()) {
                    stmt.bindLong(2, limit.toLong())
                } else {
                    stmt.bindText(2, assistantId)
                    stmt.bindLong(3, limit.toLong())
                }
                val out = ArrayList<RawFtsMatch>()
                while (stmt.step()) {
                    out.add(
                        RawFtsMatch(
                            variantId = stmt.getText(0),
                            nodeId = stmt.getText(1),
                            conversationId = stmt.getText(2),
                            bm25Score = stmt.getDouble(3)
                        )
                    )
                }
                out
            }
        }
    }

    private suspend fun queryMatchingConversations(
        matchExpr: String,
        assistantId: String?,
        limit: Int
    ): Set<String> {
        val sql = if (assistantId.isNullOrBlank()) {
            "SELECT DISTINCT conversationId FROM `$FTS_TABLE` WHERE `$FTS_TABLE` MATCH ? LIMIT ?"
        } else {
            "SELECT DISTINCT conversationId FROM `$FTS_TABLE` WHERE `$FTS_TABLE` MATCH ? AND assistantId = ? LIMIT ?"
        }
        return db.useReaderConnection { transactor ->
            transactor.usePrepared(sql) { stmt ->
                stmt.bindText(1, matchExpr)
                if (assistantId.isNullOrBlank()) {
                    stmt.bindLong(2, limit.toLong())
                } else {
                    stmt.bindText(2, assistantId)
                    stmt.bindLong(3, limit.toLong())
                }
                val out = HashSet<String>()
                while (stmt.step()) {
                    out.add(stmt.getText(0))
                }
                out
            }
        }
    }

    private suspend fun queryBestMatchPerConversation(
        matchExpr: String,
        candidateConvIds: List<String>,
        assistantId: String?
    ): Map<String, RawFtsMatch> {
        if (candidateConvIds.isEmpty()) return emptyMap()
        val placeholders = candidateConvIds.joinToString(",") { "?" }
        val sql = buildString {
            append("SELECT variantId, nodeId, conversationId, bm25(`$FTS_TABLE`, 0.0, 0.0, 0.0, 0.0, 4.0, 1.0) AS score ")
            append("FROM `$FTS_TABLE` WHERE `$FTS_TABLE` MATCH ? ")
            if (!assistantId.isNullOrBlank()) {
                append("AND assistantId = ? ")
            }
            append("AND conversationId IN ($placeholders) ")
            append("ORDER BY score ASC LIMIT ?")
        }
        return db.useReaderConnection { transactor ->
            transactor.usePrepared(sql) { stmt ->
                var idx = 1
                stmt.bindText(idx++, matchExpr)
                if (!assistantId.isNullOrBlank()) {
                    stmt.bindText(idx++, assistantId)
                }
                for (cid in candidateConvIds) {
                    stmt.bindText(idx++, cid)
                }
                stmt.bindLong(idx, (candidateConvIds.size * 3).toLong())
                val out = LinkedHashMap<String, RawFtsMatch>()
                while (stmt.step()) {
                    val convId = stmt.getText(2)
                    if (convId !in out) {
                        out[convId] = RawFtsMatch(
                            variantId = stmt.getText(0),
                            nodeId = stmt.getText(1),
                            conversationId = convId,
                            bm25Score = stmt.getDouble(3)
                        )
                    }
                }
                out
            }
        }
    }

    private fun ConversationEntity.toSummary(): ConversationSummary = ConversationSummary(
        id = id,
        title = title,
        preview = preview,
        isPinned = isPinned,
        updatedAt = updatedAt,
        assistantId = assistantId,
        activeProviderId = activeProviderId,
        activeModelId = activeModelId,
        isResearchMode = isResearchMode
    )
}
