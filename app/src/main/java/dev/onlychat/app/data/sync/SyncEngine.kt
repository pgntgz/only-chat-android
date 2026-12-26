package dev.onlychat.app.data.sync

import androidx.room.TransactionScope
import androidx.room.immediateTransaction
import androidx.room.useReaderConnection
import androidx.room.useWriterConnection
import androidx.sqlite.SQLiteConnection
import dev.onlychat.app.data.backup.OcbAssistantRecord
import dev.onlychat.app.data.backup.OcbConversationRecord
import dev.onlychat.app.data.backup.OcbMessageNodeRecord
import dev.onlychat.app.data.backup.OcbMessageVariantRecord
import dev.onlychat.app.data.backup.OcbModelRecord
import dev.onlychat.app.data.backup.OcbPromptModuleRecord
import dev.onlychat.app.data.backup.OcbProviderRecord
import dev.onlychat.app.data.db.DatabaseMaintenanceCoordinator
import dev.onlychat.app.data.db.OnlyChatDatabase
import dev.onlychat.app.data.model.MessagePart
import dev.onlychat.app.data.model.ModelIdGenerator
import dev.onlychat.app.data.model.PolicyMerger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.UUID

/**
 * Incremental multi-device sync engine over any [RemoteStorageAdapter].
 *
 * Guarantees:
 * - Zero-knowledge E2EE via DEK + HKDF-SHA256 per-object subkey + path-bound GCM AAD.
 * - Per-device exclusive `heads/dev_<id>.json` (never clobbers another device's head).
 * - 3-way conversation merge preserving conflict copies (`（同步冲突 · <deviceName>）`).
 * - Tombstone anti-resurrection + natural-key model deduplication.
 * - Layered compaction (>2 unreferenced shards older than 24h) + 7-day Safe GC.
 * - Single-transaction ACID local DB apply under [DatabaseMaintenanceCoordinator.maintenanceMutex].
 */
object SyncEngine {

    private const val COMPACTION_AGE_MS = 24L * 3_600_000L
    private const val COMPACTION_KEEP_UNREF = 2
    private const val SAFE_GC_AGE_MS = 7L * 86_400_000L
    private const val MAX_CONFLICT_HISTORY = 20

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = true
    }

    private val compactJson = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
    }

    suspend fun syncDatabase(
        adapter: RemoteStorageAdapter,
        database: OnlyChatDatabase,
        filesDir: File,
        config: SyncConfig,
        dek: ByteArray?,
        localStateFile: File,
        nowMs: Long = System.currentTimeMillis(),
        onProgress: (SyncProgress) -> Unit = {}
    ): SyncReport = withContext(Dispatchers.IO) {
        val dbAccess = roomDbAccess(database)
        runSync(adapter, dbAccess, filesDir, config, dek, localStateFile, nowMs, onProgress)
    }

    /** Pure helper for JVM unit tests with raw [SQLiteConnection]. */
    suspend fun syncWithConnection(
        adapter: RemoteStorageAdapter,
        connection: SQLiteConnection,
        filesDir: File,
        config: SyncConfig,
        dek: ByteArray?,
        localStateFile: File,
        nowMs: Long = System.currentTimeMillis(),
        onProgress: (SyncProgress) -> Unit = {}
    ): SyncReport {
        val dbAccess = rawDbAccess(connection)
        return runSync(adapter, dbAccess, filesDir, config, dek, localStateFile, nowMs, onProgress)
    }

    private suspend fun runSync(
        adapter: RemoteStorageAdapter,
        db: DbAccess,
        filesDir: File,
        config: SyncConfig,
        dek: ByteArray?,
        localStateFile: File,
        nowMs: Long,
        onProgress: (SyncProgress) -> Unit
    ): SyncReport {
        val encrypted = config.e2eeEnabled
        if (encrypted && (dek == null || dek.size != 32)) {
            throw IllegalStateException("远端同步已启用端到端加密，请先解锁同步口令")
        }

        val state = loadLocalState(localStateFile).toMutable()
        onProgress(SyncProgress("正在连接远端同步仓库…"))
        adapter.ensureRoot()

        // Ensure remote vault.json exists (plaintext marker when e2ee=false)
        if (!adapter.exists(SyncVaultLayout.VAULT_FILE)) {
            if (!encrypted) {
                val manifest = SyncVaultManifest(e2ee = false, createdAtMs = nowMs)
                adapter.putBytes(
                    SyncVaultLayout.VAULT_FILE,
                    json.encodeToString(manifest).toByteArray(StandardCharsets.UTF_8)
                )
            } else {
                throw IllegalStateException("远端仓库缺少 vault.json，请先初始化加密口令")
            }
        }

        // 1. List all device heads (including Syncthing .sync-conflict-* variants)
        onProgress(SyncProgress("正在读取设备索引…"))
        val headMetas = adapter.list(SyncVaultLayout.DIR_HEADS)
        val myHeadPath = SyncVaultLayout.headPath(config.deviceId)
        val otherHeads = mutableListOf<SyncDeviceHead>()
        for (meta in headMetas) {
            if (!meta.path.endsWith(".json") && !meta.path.contains(".sync-conflict-")) continue
            if (meta.path == myHeadPath) continue
            runCatching {
                val raw = adapter.get(meta.path)
                json.decodeFromString<SyncDeviceHead>(String(raw, StandardCharsets.UTF_8))
            }.getOrNull()?.let { otherHeads += it }
        }

        var pulledConvs = 0
        var pushedConvs = 0
        var conflictCopies = 0
        var uploadedBlobs = 0
        var downloadedBlobs = 0
        var catalogUpdated = false

        // Snapshot local state before pull
        val localCatalogBefore = db.readCatalog(config.includeProviderApiKeys)
        val localConvsBefore = db.readAllConversations()
        val localTombstones = localCatalogBefore.tombstones
            .filter { it.entityType == "conversation" }
            .associateBy { it.entityId }

        // 2. Pull & merge remote catalogs (LWW + tombstone anti-resurrection + model natural-key dedup)
        val remoteCatalogs = otherHeads
            .filter { it.catalogPath.isNotBlank() && it.catalogHash != state.lastCatalogHash }
            .distinctBy { it.catalogPath }
            .mapNotNull { head ->
                runCatching {
                    val bytes = readObject(adapter, head.catalogPath, encrypted, dek)
                    json.decodeFromString<SyncCatalogSnapshot>(String(bytes, StandardCharsets.UTF_8))
                }.getOrNull()
            }

        // 3. Determine remote conversation changes to pull (3-way merge against baseConvRevs)
        data class PendingConvApply(
            val convId: String,
            val replaceMain: SyncConversationSnapshot?,
            val createConflictCopy: Pair<SyncConversationSnapshot, String>? = null, // snapshot to remoteDeviceName
            val deleteLocal: Boolean = false
        )

        val remoteEntriesByConv = mutableMapOf<String, MutableList<Pair<SyncDeviceHead, SyncHeadConvEntry>>>()
        for (head in otherHeads) {
            for ((convId, entry) in head.conversations) {
                remoteEntriesByConv.getOrPut(convId) { mutableListOf() }.add(head to entry)
            }
        }

        val pendingApplies = mutableListOf<PendingConvApply>()
        for ((convId, entries) in remoteEntriesByConv) {
            // Pick latest remote revision across other devices
            val (winnerHead, remoteEntry) = entries.maxBy { it.second.updatedAtMs }
            val baseRev = state.baseConvRevs[convId]
            val localConv = localConvsBefore[convId]
            val localRev = if (localConv != null) computeConvRevHash(localConv) else null
            val localTomb = localTombstones[convId]

            // Handle remote deletion tombstone
            if (remoteEntry.deletedAtMs != null) {
                val localUpdated = localConv?.conversation?.updatedAtMs ?: 0L
                if (localConv != null && remoteEntry.deletedAtMs >= localUpdated) {
                    pendingApplies += PendingConvApply(convId = convId, replaceMain = null, deleteLocal = true)
                    state.baseConvRevs[convId] = remoteEntry.revHash
                }
                continue
            }

            // Local tombstone newer than remote update -> anti-resurrection
            if (localTomb != null && localTomb.deletedAtMs >= remoteEntry.updatedAtMs) {
                continue
            }

            // Already in sync with remote
            if (localRev == remoteEntry.revHash) {
                state.baseConvRevs[convId] = remoteEntry.revHash
                continue
            }

            // Remote unchanged since our last sync base
            if (baseRev != null && remoteEntry.revHash == baseRev) {
                continue
            }

            val remoteBytes = runCatching {
                readObject(adapter, remoteEntry.path, encrypted, dek)
            }.getOrNull() ?: continue
            val remoteSnap = runCatching {
                json.decodeFromString<SyncConversationSnapshot>(String(remoteBytes, StandardCharsets.UTF_8))
            }.getOrNull() ?: continue

            // Download missing media blobs referenced by this remote conversation
            for (blobName in remoteSnap.blobEntries) {
                val targetFile = File(filesDir, blobName)
                if (!targetFile.isFile) {
                    val sha = blobName.substringAfterLast('/').substringBefore('.')
                    val remoteBlobPath = SyncVaultLayout.blobPath(sha, encrypted)
                    runCatching {
                        val blobBytes = readObject(adapter, remoteBlobPath, encrypted, dek)
                        targetFile.parentFile?.mkdirs()
                        val tmp = File(targetFile.parentFile, ".tmp_${UUID.randomUUID()}")
                        tmp.writeBytes(blobBytes)
                        if (!tmp.renameTo(targetFile)) {
                            tmp.copyTo(targetFile, overwrite = true)
                            tmp.delete()
                        }
                        state.knownRemoteBlobs += sha
                        downloadedBlobs++
                    }
                }
            }

            val localModifiedSinceBase = localRev != null && baseRev != null && localRev != baseRev
            if (localConv == null || !localModifiedSinceBase) {
                // Single-side change -> fast-forward!
                pendingApplies += PendingConvApply(convId = convId, replaceMain = remoteSnap)
                state.baseConvRevs[convId] = remoteEntry.revHash
                pulledConvs++
            } else {
                // Dual-side offline concurrent modification! Preserve newer as main, save other as conflict copy
                val localUpdated = localConv.conversation.updatedAtMs ?: 0L
                val remoteUpdated = remoteSnap.conversation.updatedAtMs ?: 0L
                if (remoteUpdated >= localUpdated) {
                    // Remote wins main, keep local snapshot as conflict copy
                    pendingApplies += PendingConvApply(
                        convId = convId,
                        replaceMain = remoteSnap,
                        createConflictCopy = localConv to config.deviceName
                    )
                } else {
                    // Local wins main, save remote snapshot as conflict copy
                    pendingApplies += PendingConvApply(
                        convId = convId,
                        replaceMain = null,
                        createConflictCopy = remoteSnap to winnerHead.deviceName
                    )
                }
                state.baseConvRevs[convId] = remoteEntry.revHash
                pulledConvs++
                conflictCopies++
            }
        }

        // 4. Apply pulled catalogs + conversation merges in ONE single ACID transaction
        if (remoteCatalogs.isNotEmpty() || pendingApplies.isNotEmpty()) {
            onProgress(SyncProgress("正在单事务合并远端变更…"))
            val newConflicts = db.applyInSingleTransaction { rw ->
                for (rc in remoteCatalogs) {
                    applyCatalogLww(rw, rc)
                }
                val conflictRecords = mutableListOf<SyncConflictRecord>()
                for (op in pendingApplies) {
                    if (op.deleteLocal) {
                        rw.execParams("DELETE FROM `conversations` WHERE `id` = ?", listOf(op.convId))
                        rw.execParams(
                            "INSERT OR REPLACE INTO `sync_tombstones` (`entityType`, `entityId`, `deletedAt`) VALUES ('conversation', ?, ?)",
                            listOf(op.convId, nowMs)
                        )
                        continue
                    }
                    op.replaceMain?.let { snap ->
                        writeConversationSnapshot(rw, snap, filesDir, overrideConvId = null, overrideTitle = null)
                    }
                    op.createConflictCopy?.let { (loserSnap, devName) ->
                        val copyId = UUID.randomUUID().toString()
                        val baseTitle = loserSnap.conversation.title
                        val suffix = "（同步冲突 · $devName）"
                        val copyTitle = if (baseTitle.endsWith(suffix)) baseTitle else "$baseTitle$suffix"
                        writeConversationSnapshot(
                            rw = rw,
                            snap = loserSnap,
                            filesDir = filesDir,
                            overrideConvId = copyId,
                            overrideTitle = copyTitle,
                            mintNewNodeIds = true
                        )
                        conflictRecords += SyncConflictRecord(
                            timestampMs = nowMs,
                            conversationId = op.convId,
                            title = copyTitle,
                            copyConversationId = copyId,
                            remoteDeviceName = devName
                        )
                    }
                }
                conflictRecords
            }
            state.recentConflicts.addAll(0, newConflicts)
            while (state.recentConflicts.size > MAX_CONFLICT_HISTORY) {
                state.recentConflicts.removeAt(state.recentConflicts.lastIndex)
            }
        }

        // 5. Push local snapshot incrementally
        onProgress(SyncProgress("正在扫描本地增量变更…"))
        val finalCatalog = db.readCatalog(config.includeProviderApiKeys)
        val catalogBytes = json.encodeToString(finalCatalog).toByteArray(StandardCharsets.UTF_8)
        val catalogHash = sha256Hex(catalogBytes).take(16)
        val catalogPath = SyncVaultLayout.catalogPath(catalogHash, encrypted)
        if (catalogHash != state.lastCatalogHash || !adapter.exists(catalogPath)) {
            writeObject(adapter, catalogPath, catalogBytes, encrypted, dek)
            state.lastCatalogHash = catalogHash
            catalogUpdated = true
        }

        val finalConvs = db.readAllConversations()
        val headConvMap = mutableMapOf<String, SyncHeadConvEntry>()
        val activeConvIds = finalConvs.keys

        // Emit tombstones for deleted conversations so other devices don't resurrect them
        for (tomb in finalCatalog.tombstones) {
            if (tomb.entityType == "conversation" && tomb.entityId !in activeConvIds) {
                headConvMap[tomb.entityId] = SyncHeadConvEntry(
                    path = "",
                    revHash = "del_${tomb.deletedAtMs}",
                    updatedAtMs = tomb.deletedAtMs,
                    deletedAtMs = tomb.deletedAtMs
                )
            }
        }

        var idx = 0
        for ((convId, snapRaw) in finalConvs) {
            idx++
            if (idx % 10 == 0 || idx == finalConvs.size) {
                onProgress(SyncProgress("正在同步会话…", idx, finalConvs.size))
            }
            // Upload missing blobs using local knownRemoteBlobs cache
            val blobEntries = mutableListOf<String>()
            val rewrittenNodes = snapRaw.nodes.map { node ->
                node.copy(variants = node.variants.map { v ->
                    val (rewrittenParts, refs) = rewritePartsForSync(v.partsJson, filesDir)
                    for (ref in refs) {
                        blobEntries += ref.entryName
                        if (ref.sha256 !in state.knownRemoteBlobs) {
                            val remoteBlobPath = SyncVaultLayout.blobPath(ref.sha256, encrypted)
                            if (!adapter.exists(remoteBlobPath)) {
                                writeObject(adapter, remoteBlobPath, ref.file.readBytes(), encrypted, dek)
                                uploadedBlobs++
                            }
                            state.knownRemoteBlobs += ref.sha256
                        }
                    }
                    v.copy(partsJson = rewrittenParts)
                })
            }
            val normalizedSnap = snapRaw.copy(
                nodes = rewrittenNodes,
                blobEntries = blobEntries.distinct().sorted()
            )
            val revHash = computeConvRevHash(normalizedSnap)
            val convPath = SyncVaultLayout.convPath(convId, revHash, encrypted)
            val finalSnap = normalizedSnap.copy(revHash = revHash)
            val convUpdatedAt = normalizedSnap.conversation.updatedAtMs ?: nowMs

            if (state.baseConvRevs[convId] != revHash) {
                val convBytes = json.encodeToString(finalSnap).toByteArray(StandardCharsets.UTF_8)
                writeObject(adapter, convPath, convBytes, encrypted, dek)
                state.baseConvRevs[convId] = revHash
                pushedConvs++
            }
            headConvMap[convId] = SyncHeadConvEntry(
                path = convPath,
                revHash = revHash,
                updatedAtMs = convUpdatedAt
            )
        }

        // Write our exclusive device head LAST (atomic visibility point)
        val myHead = SyncDeviceHead(
            deviceId = config.deviceId,
            deviceName = config.deviceName,
            updatedAtMs = nowMs,
            catalogPath = catalogPath,
            catalogHash = catalogHash,
            conversations = headConvMap
        )
        adapter.putBytes(
            myHeadPath,
            json.encodeToString(myHead).toByteArray(StandardCharsets.UTF_8)
        )

        // 6. Layered Compaction + Safe GC
        val allHeads = otherHeads + myHead
        val deletedShards = runCompactionAndGc(adapter, allHeads, nowMs)

        state.lastSyncAtMs = nowMs
        saveLocalState(localStateFile, state.toImmutable())
        onProgress(SyncProgress("远端同步完成", 1, 1))

        return SyncReport(
            pulledConversations = pulledConvs,
            pushedConversations = pushedConvs,
            conflictCopiesCreated = conflictCopies,
            uploadedBlobs = uploadedBlobs,
            downloadedBlobs = downloadedBlobs,
            deletedShards = deletedShards,
            catalogUpdated = catalogUpdated,
            remoteDevicesSeen = otherHeads.size
        )
    }

    /**
     * Layered Compaction + Safe GC:
     * - Referenced by ANY device head -> NEVER delete.
     * - Unreferenced `convs/<convId>_*.json*` older than 24h beyond the 2 newest unreferenced -> prune.
     * - Any unreferenced `convs/` or `meta/` object older than 7 days -> prune.
     */
    private suspend fun runCompactionAndGc(
        adapter: RemoteStorageAdapter,
        allHeads: List<SyncDeviceHead>,
        nowMs: Long
    ): Int {
        val referencedConvs = mutableSetOf<String>()
        val referencedCatalogs = mutableSetOf<String>()
        for (h in allHeads) {
            if (h.catalogPath.isNotBlank()) referencedCatalogs += h.catalogPath
            for ((_, entry) in h.conversations) {
                if (entry.path.isNotBlank()) referencedConvs += entry.path
            }
        }
        var deleted = 0

        // Compact unreferenced conversation shards
        val convFiles = runCatching { adapter.list(SyncVaultLayout.DIR_CONVS) }.getOrDefault(emptyList())
        val unrefByConv = convFiles
            .filter { it.path !in referencedConvs }
            .groupBy { meta ->
                meta.path.substringAfterLast('/').substringBeforeLast('_')
            }
        for ((_, list) in unrefByConv) {
            val sortedNewestFirst = list.sortedByDescending { it.lastModifiedMs }
            for ((idx, meta) in sortedNewestFirst.withIndex()) {
                val ageMs = if (meta.lastModifiedMs > 0L) nowMs - meta.lastModifiedMs else 0L
                val shouldPrune = (ageMs > SAFE_GC_AGE_MS) ||
                    (idx >= COMPACTION_KEEP_UNREF && ageMs > COMPACTION_AGE_MS)
                if (shouldPrune) {
                    runCatching {
                        adapter.delete(meta.path)
                        deleted++
                    }
                }
            }
        }

        // Safe GC for unreferenced catalogs older than 7 days
        val metaFiles = runCatching { adapter.list(SyncVaultLayout.DIR_META) }.getOrDefault(emptyList())
        for (meta in metaFiles) {
            if (meta.path in referencedCatalogs) continue
            val ageMs = if (meta.lastModifiedMs > 0L) nowMs - meta.lastModifiedMs else 0L
            if (ageMs > SAFE_GC_AGE_MS) {
                runCatching {
                    adapter.delete(meta.path)
                    deleted++
                }
            }
        }
        return deleted
    }

    private suspend fun writeObject(
        adapter: RemoteStorageAdapter,
        path: String,
        plaintext: ByteArray,
        encrypted: Boolean,
        dek: ByteArray?
    ) {
        val payload = if (encrypted) SyncCryptoEnvelope.encryptObject(dek!!, path, plaintext) else plaintext
        adapter.putBytes(path, payload)
    }

    private suspend fun readObject(
        adapter: RemoteStorageAdapter,
        path: String,
        encrypted: Boolean,
        dek: ByteArray?
    ): ByteArray {
        val raw = adapter.get(path)
        return if (encrypted) SyncCryptoEnvelope.decryptObject(dek!!, path, raw) else raw
    }

    private data class BlobRef(val sha256: String, val entryName: String, val file: File)

    private fun rewritePartsForSync(rawPartsJson: String, filesDir: File): Pair<String, List<BlobRef>> {
        if (rawPartsJson.isBlank() || rawPartsJson == "[]") return rawPartsJson to emptyList()
        val parts = runCatching { compactJson.decodeFromString<List<MessagePart>>(rawPartsJson) }.getOrNull()
            ?: return rawPartsJson to emptyList()
        val refs = mutableListOf<BlobRef>()
        var changed = false
        val rewritten = parts.map { p ->
            if (p is MessagePart.Attachment && p.uriPath.isNotBlank()) {
                val f = if (p.uriPath.startsWith("attachments/")) File(filesDir, p.uriPath) else File(p.uriPath)
                if (f.isFile) {
                    val sha = sha256Hex(f.readBytes())
                    val ext = f.extension.lowercase().takeIf { it.isNotBlank() && it.length <= 10 }?.let { ".$it" }.orEmpty()
                    val entryName = "attachments/$sha$ext"
                    refs += BlobRef(sha, entryName, f)
                    changed = true
                    p.copy(uriPath = entryName)
                } else p
            } else p
        }
        return (if (changed) compactJson.encodeToString(rewritten) else rawPartsJson) to refs
    }

    private fun computeConvRevHash(snap: SyncConversationSnapshot): String {
        val canonical = json.encodeToString(snap.copy(revHash = ""))
        return sha256Hex(canonical.toByteArray(StandardCharsets.UTF_8)).take(16)
    }

    private fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        val hex = "0123456789abcdef"
        val out = CharArray(digest.size * 2)
        for (i in digest.indices) {
            val v = digest[i].toInt() and 0xFF
            out[i * 2] = hex[v ushr 4]
            out[i * 2 + 1] = hex[v and 0x0F]
        }
        return String(out)
    }

    private class MutableLocalSyncState(
        var lastSyncAtMs: Long,
        var lastAutoSyncAtMs: Long,
        var lastCatalogHash: String,
        val baseConvRevs: MutableMap<String, String>,
        val knownRemoteBlobs: MutableSet<String>,
        val recentConflicts: MutableList<SyncConflictRecord>
    ) {
        fun toImmutable() = LocalSyncState(
            lastSyncAtMs = lastSyncAtMs,
            lastAutoSyncAtMs = lastAutoSyncAtMs,
            lastCatalogHash = lastCatalogHash,
            baseConvRevs = baseConvRevs.toMap(),
            knownRemoteBlobs = knownRemoteBlobs.toSet(),
            recentConflicts = recentConflicts.toList()
        )
    }

    private fun LocalSyncState.toMutable() = MutableLocalSyncState(
        lastSyncAtMs, lastAutoSyncAtMs, lastCatalogHash,
        baseConvRevs.toMutableMap(), knownRemoteBlobs.toMutableSet(), recentConflicts.toMutableList()
    )

    private fun loadLocalState(file: File): LocalSyncState {
        if (!file.isFile) return LocalSyncState()
        return runCatching { json.decodeFromString<LocalSyncState>(file.readText(Charsets.UTF_8)) }
            .getOrDefault(LocalSyncState())
    }

    private fun saveLocalState(file: File, state: LocalSyncState) {
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, ".tmp_${UUID.randomUUID()}")
        tmp.writeText(json.encodeToString(state), Charsets.UTF_8)
        if (!tmp.renameTo(file)) {
            tmp.copyTo(file, overwrite = true)
            tmp.delete()
        }
    }

    private suspend fun applyCatalogLww(rw: DbTx, rc: SyncCatalogSnapshot) {
        val tombstones = rc.tombstones.associateBy { it.entityType to it.entityId }

        val localModules = rw.readIdUpdatedAt("prompt_modules")
        for (m in rc.promptModules) {
            val tomb = tombstones["prompt_module" to m.id]
            val incomingTs = m.updatedAtMs ?: 0L
            if (tomb != null && tomb.deletedAtMs >= incomingTs) continue
            if ((localModules[m.id] ?: -1L) < incomingTs) {
                rw.execParams(
                    "INSERT OR REPLACE INTO `prompt_modules` (`id`, `name`, `content`, `description`, `sortOrder`, `createdAt`, `updatedAt`) VALUES (?, ?, ?, ?, ?, ?, ?)",
                    listOf(m.id, m.name, m.content, m.description, m.sortOrder.toLong(), m.createdAtMs ?: 0L, incomingTs)
                )
            }
        }

        val localProviders = rw.readIdUpdatedAt("providers")
        val localKeys = rw.readProviderKeys()
        for (p in rc.providers) {
            val tomb = tombstones["provider" to p.id]
            val incomingTs = p.updatedAtMs ?: 0L
            if (tomb != null && tomb.deletedAtMs >= incomingTs) continue
            if ((localProviders[p.id] ?: -1L) < incomingTs) {
                val finalKey = p.apiKey.ifBlank { localKeys[p.id].orEmpty() }
                rw.execParams(
                    "INSERT OR REPLACE INTO `providers` (`id`, `name`, `type`, `baseUrl`, `apiKey`, `defaultPolicyJson`, `enabled`, `sortOrder`, `updatedAt`) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    listOf(p.id, p.name, p.type, p.baseUrl, finalKey, p.defaultPolicyJson, if (p.enabled) 1L else 0L, p.sortOrder.toLong(), incomingTs)
                )
            }
        }

        val localModels = rw.readModelsByNaturalKey()
        for (m in rc.models) {
            val incomingTs = m.updatedAtMs ?: 0L
            val existing = localModels[m.providerId to m.baseModelId.trim()]
            if (existing != null) {
                if (incomingTs > existing.second) {
                    rw.execParams(
                        "UPDATE `model_presets` SET `displayName` = ?, `defaultPolicyJson` = ?, `contextLength` = ?, `isFavorite` = ?, `updatedAt` = ? WHERE `id` = ?",
                        listOf(m.displayName, m.defaultPolicyJson, m.contextLength?.toLong(), if (m.isFavorite) 1L else 0L, incomingTs, existing.first)
                    )
                }
            } else {
                val targetId = m.id.ifBlank { ModelIdGenerator.deterministicModelId(m.providerId, m.baseModelId) }
                rw.execParams(
                    "INSERT OR REPLACE INTO `model_presets` (`id`, `providerId`, `baseModelId`, `displayName`, `defaultPolicyJson`, `contextLength`, `isFavorite`, `updatedAt`) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                    listOf(targetId, m.providerId, m.baseModelId.trim(), m.displayName, m.defaultPolicyJson, m.contextLength?.toLong(), if (m.isFavorite) 1L else 0L, incomingTs)
                )
            }
        }

        val localAssistants = rw.readIdUpdatedAt("assistants")
        for (a in rc.assistants) {
            val tomb = tombstones["assistant" to a.id]
            val incomingTs = a.updatedAtMs ?: 0L
            if (tomb != null && tomb.deletedAtMs >= incomingTs) continue
            if ((localAssistants[a.id] ?: -1L) < incomingTs) {
                rw.execParams(
                    "INSERT OR REPLACE INTO `assistants` (`id`, `name`, `description`, `corePrompt`, `moduleIdsJson`, `defaultProviderId`, `defaultModelId`, `defaultPolicyJson`, `avatarPath`, `isDefault`, `sourceApp`, `externalId`, `sortOrder`, `createdAt`, `updatedAt`) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    listOf(
                        a.id, a.name, a.description, a.corePrompt, a.moduleIdsJson, a.defaultProviderId,
                        a.defaultModelId, a.defaultPolicyJson, a.avatarRef, if (a.isDefault) 1L else 0L,
                        a.sourceApp, a.externalId, a.sortOrder.toLong(), a.createdAtMs ?: 0L, incomingTs
                    )
                )
            }
        }

        for (t in rc.tombstones) {
            rw.execParams(
                "INSERT OR REPLACE INTO `sync_tombstones` (`entityType`, `entityId`, `deletedAt`) VALUES (?, ?, ?)",
                listOf(t.entityType, t.entityId, t.deletedAtMs)
            )
        }
    }

    private suspend fun writeConversationSnapshot(
        rw: DbTx,
        snap: SyncConversationSnapshot,
        filesDir: File,
        overrideConvId: String?,
        overrideTitle: String?,
        mintNewNodeIds: Boolean = false
    ) {
        val c = snap.conversation
        val convId = overrideConvId ?: c.id
        val title = overrideTitle ?: c.title
        if (overrideConvId == null) {
            rw.execParams("DELETE FROM `message_nodes` WHERE `conversationId` = ?", listOf(convId))
        }
        rw.execParams(
            "INSERT OR REPLACE INTO `conversations` (`id`, `title`, `assistantId`, `systemPrompt`, `promptOverrideJson`, `isResearchMode`, `activeProviderId`, `activeModelId`, `policyOverrideJson`, `preview`, `isPinned`, `sourceApp`, `externalId`, `contentHash`, `createdAt`, `updatedAt`) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
            listOf(
                convId, title, c.assistantId, c.systemPrompt, c.promptOverrideJson,
                if (c.isResearchMode) 1L else 0L, c.activeProviderId, c.activeModelId,
                c.policyOverrideJson, c.preview, if (c.isPinned) 1L else 0L, c.sourceApp,
                if (mintNewNodeIds) null else c.externalId,
                if (mintNewNodeIds) null else c.contentHash,
                c.createdAtMs ?: 0L, c.updatedAtMs ?: 0L
            )
        )
        for (n in snap.nodes) {
            val nodeId = if (mintNewNodeIds) UUID.randomUUID().toString() else n.id
            rw.execParams(
                "INSERT OR REPLACE INTO `message_nodes` (`id`, `conversationId`, `nodeIndex`, `selectedVariantIndex`, `isBookmarked`, `createdAt`) VALUES (?, ?, ?, ?, ?, ?)",
                listOf(nodeId, convId, n.nodeIndex.toLong(), n.selectedVariantIndex.toLong(), if (n.isBookmarked) 1L else 0L, n.createdAtMs ?: 0L)
            )
            for (v in n.variants) {
                val varId = if (mintNewNodeIds) UUID.randomUUID().toString() else v.id
                val remappedParts = resolvePartsLocalPaths(v.partsJson, filesDir)
                rw.execParams(
                    "INSERT OR REPLACE INTO `message_variants` (`id`, `nodeId`, `conversationId`, `variantIndex`, `role`, `partsJson`, `plainText`, `status`, `modelSnapshotJson`, `usageJson`, `wireTraceJson`, `isContextCheckpoint`, `createdAt`, `finishedAt`) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    listOf(
                        varId, nodeId, convId, v.variantIndex.toLong(), v.role, remappedParts,
                        v.plainText, v.status.lowercase(), v.modelSnapshotJson, v.usageJson,
                        v.wireTraceJson, if (v.isContextCheckpoint) 1L else 0L,
                        v.createdAtMs ?: 0L, v.finishedAtMs
                    )
                )
            }
        }
    }

    private fun resolvePartsLocalPaths(rawPartsJson: String, filesDir: File): String {
        if (rawPartsJson.isBlank() || rawPartsJson == "[]") return rawPartsJson
        val parts = runCatching { compactJson.decodeFromString<List<MessagePart>>(rawPartsJson) }.getOrNull()
            ?: return rawPartsJson
        var changed = false
        val rewritten = parts.map { p ->
            if (p is MessagePart.Attachment && p.uriPath.startsWith("attachments/")) {
                changed = true
                p.copy(uriPath = File(filesDir, p.uriPath).absolutePath)
            } else p
        }
        return if (changed) compactJson.encodeToString(rewritten) else rawPartsJson
    }

    private interface DbTx {
        suspend fun readIdUpdatedAt(table: String): Map<String, Long>
        suspend fun readProviderKeys(): Map<String, String>
        suspend fun readModelsByNaturalKey(): Map<Pair<String, String>, Pair<String, Long>>
        suspend fun execParams(sql: String, params: List<Any?>)
    }

    private interface DbAccess {
        suspend fun readCatalog(includeApiKeys: Boolean): SyncCatalogSnapshot
        suspend fun readAllConversations(): Map<String, SyncConversationSnapshot>
        suspend fun <T> applyInSingleTransaction(block: suspend (DbTx) -> T): T
    }

    private fun roomDbAccess(database: OnlyChatDatabase): DbAccess = object : DbAccess {
        override suspend fun readCatalog(includeApiKeys: Boolean): SyncCatalogSnapshot {
            val modules = database.useReaderConnection { conn ->
                conn.usePrepared("SELECT `id`, `name`, `content`, `description`, `sortOrder`, `createdAt`, `updatedAt` FROM `prompt_modules` ORDER BY `sortOrder` ASC, `id` ASC") { s ->
                    buildList { while (s.step()) add(OcbPromptModuleRecord(s.getText(0), s.getText(1), s.getText(2), s.getText(3), s.getLong(4).toInt(), s.getLong(5), s.getLong(6))) }
                }
            }
            val providers = database.useReaderConnection { conn ->
                conn.usePrepared("SELECT `id`, `name`, `type`, `baseUrl`, `apiKey`, `defaultPolicyJson`, `enabled`, `sortOrder`, `updatedAt` FROM `providers` ORDER BY `sortOrder` ASC, `id` ASC") { s ->
                    buildList {
                        while (s.step()) {
                            val rawKey = s.getText(4)
                            val policy = s.getText(5)
                            add(OcbProviderRecord(s.getText(0), s.getText(1), s.getText(2), s.getText(3), if (includeApiKeys) rawKey else "", policy, s.getLong(6) != 0L, s.getLong(7).toInt(), s.getLong(8)))
                        }
                    }
                }
            }
            val models = database.useReaderConnection { conn ->
                conn.usePrepared("SELECT `id`, `providerId`, `baseModelId`, `displayName`, `defaultPolicyJson`, `contextLength`, `isFavorite`, `updatedAt` FROM `model_presets` ORDER BY `providerId` ASC, `baseModelId` ASC") { s ->
                    buildList { while (s.step()) add(OcbModelRecord(s.getText(0), s.getText(1), s.getText(2), s.getText(3), s.getText(4), if (s.isNull(5)) null else s.getLong(5).toInt(), s.getLong(6) != 0L, s.getLong(7))) }
                }
            }
            val assistants = database.useReaderConnection { conn ->
                conn.usePrepared("SELECT `id`, `name`, `description`, `corePrompt`, `moduleIdsJson`, `defaultProviderId`, `defaultModelId`, `defaultPolicyJson`, `avatarPath`, `isDefault`, `sourceApp`, `externalId`, `sortOrder`, `createdAt`, `updatedAt` FROM `assistants` ORDER BY `isDefault` DESC, `sortOrder` ASC, `id` ASC") { s ->
                    buildList {
                        while (s.step()) {
                            add(OcbAssistantRecord(
                                s.getText(0), s.getText(1), s.getText(2), s.getText(3), s.getText(4),
                                if (s.isNull(5)) null else s.getText(5), if (s.isNull(6)) null else s.getText(6),
                                s.getText(7), if (s.isNull(8)) null else s.getText(8), s.getLong(9) != 0L,
                                if (s.isNull(10)) null else s.getText(10), if (s.isNull(11)) null else s.getText(11),
                                s.getLong(12).toInt(), s.getLong(13), s.getLong(14)
                            ))
                        }
                    }
                }
            }
            val tombstones = database.useReaderConnection { conn ->
                conn.usePrepared("SELECT `entityType`, `entityId`, `deletedAt` FROM `sync_tombstones` ORDER BY `entityType` ASC, `entityId` ASC") { s ->
                    buildList { while (s.step()) add(SyncTombstoneRecord(s.getText(0), s.getText(1), s.getLong(2))) }
                }
            }
            val maxTs = maxOf(
                modules.maxOfOrNull { it.updatedAtMs ?: 0L } ?: 0L,
                providers.maxOfOrNull { it.updatedAtMs ?: 0L } ?: 0L,
                models.maxOfOrNull { it.updatedAtMs ?: 0L } ?: 0L,
                assistants.maxOfOrNull { it.updatedAtMs ?: 0L } ?: 0L,
                tombstones.maxOfOrNull { it.deletedAtMs } ?: 0L
            )
            return SyncCatalogSnapshot(maxTs, modules, providers, models, assistants, tombstones)
        }

        override suspend fun readAllConversations(): Map<String, SyncConversationSnapshot> {
            val convs = database.useReaderConnection { conn ->
                conn.usePrepared("SELECT `id`, `title`, `assistantId`, `systemPrompt`, `promptOverrideJson`, `isResearchMode`, `activeProviderId`, `activeModelId`, `policyOverrideJson`, `preview`, `isPinned`, `sourceApp`, `externalId`, `contentHash`, `createdAt`, `updatedAt` FROM `conversations` ORDER BY `id` ASC") { s ->
                    buildList {
                        while (s.step()) {
                            add(OcbConversationRecord(
                                s.getText(0), s.getText(1), s.getText(2), s.getText(3),
                                if (s.isNull(4)) "{}" else s.getText(4), s.getLong(5) != 0L,
                                if (s.isNull(6)) null else s.getText(6), if (s.isNull(7)) null else s.getText(7),
                                s.getText(8), s.getText(9), s.getLong(10) != 0L,
                                if (s.isNull(11)) null else s.getText(11), if (s.isNull(12)) null else s.getText(12),
                                if (s.isNull(13)) null else s.getText(13), s.getLong(14), s.getLong(15)
                            ))
                        }
                    }
                }
            }
            val result = linkedMapOf<String, SyncConversationSnapshot>()
            for (c in convs) {
                val nodes = database.useReaderConnection { conn ->
                    conn.usePrepared("SELECT `id`, `conversationId`, `nodeIndex`, `selectedVariantIndex`, `isBookmarked`, `createdAt` FROM `message_nodes` WHERE `conversationId` = ? ORDER BY `nodeIndex` ASC, `id` ASC") { s ->
                        s.bindText(1, c.id)
                        buildList { while (s.step()) add(OcbMessageNodeRecord(s.getText(0), s.getText(1), s.getLong(2).toInt(), s.getLong(3).toInt(), s.getLong(4) != 0L, s.getLong(5))) }
                    }
                }
                val variantsByNode = database.useReaderConnection { conn ->
                    conn.usePrepared("SELECT `id`, `nodeId`, `conversationId`, `variantIndex`, `role`, `partsJson`, `plainText`, `status`, `modelSnapshotJson`, `usageJson`, `isContextCheckpoint`, `createdAt`, `finishedAt` FROM `message_variants` WHERE `conversationId` = ? ORDER BY `nodeId` ASC, `variantIndex` ASC, `id` ASC") { s ->
                        s.bindText(1, c.id)
                        val m = mutableMapOf<String, MutableList<OcbMessageVariantRecord>>()
                        while (s.step()) {
                            val v = OcbMessageVariantRecord(
                                s.getText(0), s.getText(1), s.getText(2), s.getLong(3).toInt(),
                                s.getText(4), s.getText(5), s.getText(6), s.getText(7).lowercase(),
                                if (s.isNull(8)) null else s.getText(8), if (s.isNull(9)) null else s.getText(9),
                                null, s.getLong(10) != 0L, s.getLong(11), if (s.isNull(12)) null else s.getLong(12)
                            )
                            m.getOrPut(v.nodeId) { mutableListOf() }.add(v)
                        }
                        m
                    }
                }
                val fullNodes = nodes.map { n ->
                    n.copy(variants = variantsByNode[n.id].orEmpty().sortedWith(compareBy({ it.variantIndex }, { it.id })))
                }
                result[c.id] = SyncConversationSnapshot(c, fullNodes)
            }
            return result
        }

        override suspend fun <T> applyInSingleTransaction(block: suspend (DbTx) -> T): T {
            return DatabaseMaintenanceCoordinator.maintenanceMutex.withLock {
                database.useWriterConnection { transactor ->
                    transactor.immediateTransaction {
                        val scope: TransactionScope<*> = this
                        val tx = object : DbTx {
                            override suspend fun readIdUpdatedAt(table: String) =
                                scope.usePrepared("SELECT `id`, `updatedAt` FROM `$table`") { s ->
                                    buildMap { while (s.step()) put(s.getText(0), if (s.isNull(1)) 0L else s.getLong(1)) }
                                }
                            override suspend fun readProviderKeys() =
                                scope.usePrepared("SELECT `id`, `apiKey` FROM `providers`") { s ->
                                    buildMap { while (s.step()) put(s.getText(0), s.getText(1)) }
                                }
                            override suspend fun readModelsByNaturalKey() =
                                scope.usePrepared("SELECT `id`, `providerId`, `baseModelId`, `updatedAt` FROM `model_presets`") { s ->
                                    buildMap { while (s.step()) put(s.getText(1) to s.getText(2), s.getText(0) to (if (s.isNull(3)) 0L else s.getLong(3))) }
                                }
                            override suspend fun execParams(sql: String, params: List<Any?>) {
                                scope.usePrepared(sql) { s ->
                                    params.forEachIndexed { idx, v ->
                                        val col = idx + 1
                                        when (v) {
                                            null -> s.bindNull(col)
                                            is String -> s.bindText(col, v)
                                            is Long -> s.bindLong(col, v)
                                            is Int -> s.bindLong(col, v.toLong())
                                            else -> s.bindText(col, v.toString())
                                        }
                                    }
                                    s.step()
                                }
                            }
                        }
                        block(tx)
                    }
                }
            }
        }
    }

    private fun rawDbAccess(conn: SQLiteConnection): DbAccess = object : DbAccess {
        private fun <R> q(sql: String, bind: ((androidx.sqlite.SQLiteStatement) -> Unit)? = null, read: (androidx.sqlite.SQLiteStatement) -> R): R {
            val s = conn.prepare(sql)
            return try {
                bind?.invoke(s)
                read(s)
            } finally {
                s.close()
            }
        }

        override suspend fun readCatalog(includeApiKeys: Boolean): SyncCatalogSnapshot {
            val modules = q("SELECT `id`, `name`, `content`, `description`, `sortOrder`, `createdAt`, `updatedAt` FROM `prompt_modules` ORDER BY `sortOrder` ASC, `id` ASC") { s ->
                buildList { while (s.step()) add(OcbPromptModuleRecord(s.getText(0), s.getText(1), s.getText(2), s.getText(3), s.getLong(4).toInt(), s.getLong(5), s.getLong(6))) }
            }
            val providers = q("SELECT `id`, `name`, `type`, `baseUrl`, `apiKey`, `defaultPolicyJson`, `enabled`, `sortOrder`, `updatedAt` FROM `providers` ORDER BY `sortOrder` ASC, `id` ASC") { s ->
                buildList { while (s.step()) add(OcbProviderRecord(s.getText(0), s.getText(1), s.getText(2), s.getText(3), if (includeApiKeys) s.getText(4) else "", s.getText(5), s.getLong(6) != 0L, s.getLong(7).toInt(), s.getLong(8))) }
            }
            val models = q("SELECT `id`, `providerId`, `baseModelId`, `displayName`, `defaultPolicyJson`, `contextLength`, `isFavorite`, `updatedAt` FROM `model_presets` ORDER BY `providerId` ASC, `baseModelId` ASC") { s ->
                buildList { while (s.step()) add(OcbModelRecord(s.getText(0), s.getText(1), s.getText(2), s.getText(3), s.getText(4), if (s.isNull(5)) null else s.getLong(5).toInt(), s.getLong(6) != 0L, s.getLong(7))) }
            }
            val assistants = q("SELECT `id`, `name`, `description`, `corePrompt`, `moduleIdsJson`, `defaultProviderId`, `defaultModelId`, `defaultPolicyJson`, `avatarPath`, `isDefault`, `sourceApp`, `externalId`, `sortOrder`, `createdAt`, `updatedAt` FROM `assistants` ORDER BY `isDefault` DESC, `sortOrder` ASC, `id` ASC") { s ->
                buildList {
                    while (s.step()) add(OcbAssistantRecord(
                        s.getText(0), s.getText(1), s.getText(2), s.getText(3), s.getText(4),
                        if (s.isNull(5)) null else s.getText(5), if (s.isNull(6)) null else s.getText(6),
                        s.getText(7), if (s.isNull(8)) null else s.getText(8), s.getLong(9) != 0L,
                        if (s.isNull(10)) null else s.getText(10), if (s.isNull(11)) null else s.getText(11),
                        s.getLong(12).toInt(), s.getLong(13), s.getLong(14)
                    ))
                }
            }
            val tombstones = q("SELECT `entityType`, `entityId`, `deletedAt` FROM `sync_tombstones` ORDER BY `entityType` ASC, `entityId` ASC") { s ->
                buildList { while (s.step()) add(SyncTombstoneRecord(s.getText(0), s.getText(1), s.getLong(2))) }
            }
            val maxTs = maxOf(
                modules.maxOfOrNull { it.updatedAtMs ?: 0L } ?: 0L,
                providers.maxOfOrNull { it.updatedAtMs ?: 0L } ?: 0L,
                models.maxOfOrNull { it.updatedAtMs ?: 0L } ?: 0L,
                assistants.maxOfOrNull { it.updatedAtMs ?: 0L } ?: 0L,
                tombstones.maxOfOrNull { it.deletedAtMs } ?: 0L
            )
            return SyncCatalogSnapshot(maxTs, modules, providers, models, assistants, tombstones)
        }

        override suspend fun readAllConversations(): Map<String, SyncConversationSnapshot> {
            val convs = q("SELECT `id`, `title`, `assistantId`, `systemPrompt`, `promptOverrideJson`, `isResearchMode`, `activeProviderId`, `activeModelId`, `policyOverrideJson`, `preview`, `isPinned`, `sourceApp`, `externalId`, `contentHash`, `createdAt`, `updatedAt` FROM `conversations` ORDER BY `id` ASC") { s ->
                buildList {
                    while (s.step()) add(OcbConversationRecord(
                        s.getText(0), s.getText(1), s.getText(2), s.getText(3),
                        if (s.isNull(4)) "{}" else s.getText(4), s.getLong(5) != 0L,
                        if (s.isNull(6)) null else s.getText(6), if (s.isNull(7)) null else s.getText(7),
                        s.getText(8), s.getText(9), s.getLong(10) != 0L,
                        if (s.isNull(11)) null else s.getText(11), if (s.isNull(12)) null else s.getText(12),
                        if (s.isNull(13)) null else s.getText(13), s.getLong(14), s.getLong(15)
                    ))
                }
            }
            val result = linkedMapOf<String, SyncConversationSnapshot>()
            for (c in convs) {
                val nodes = q("SELECT `id`, `conversationId`, `nodeIndex`, `selectedVariantIndex`, `isBookmarked`, `createdAt` FROM `message_nodes` WHERE `conversationId` = ? ORDER BY `nodeIndex` ASC, `id` ASC", bind = { it.bindText(1, c.id) }) { s ->
                    buildList { while (s.step()) add(OcbMessageNodeRecord(s.getText(0), s.getText(1), s.getLong(2).toInt(), s.getLong(3).toInt(), s.getLong(4) != 0L, s.getLong(5))) }
                }
                val variantsByNode = q("SELECT `id`, `nodeId`, `conversationId`, `variantIndex`, `role`, `partsJson`, `plainText`, `status`, `modelSnapshotJson`, `usageJson`, `isContextCheckpoint`, `createdAt`, `finishedAt` FROM `message_variants` WHERE `conversationId` = ? ORDER BY `nodeId` ASC, `variantIndex` ASC, `id` ASC", bind = { it.bindText(1, c.id) }) { s ->
                    val m = mutableMapOf<String, MutableList<OcbMessageVariantRecord>>()
                    while (s.step()) {
                        val v = OcbMessageVariantRecord(
                            s.getText(0), s.getText(1), s.getText(2), s.getLong(3).toInt(),
                            s.getText(4), s.getText(5), s.getText(6), s.getText(7).lowercase(),
                            if (s.isNull(8)) null else s.getText(8), if (s.isNull(9)) null else s.getText(9),
                            null, s.getLong(10) != 0L, s.getLong(11), if (s.isNull(12)) null else s.getLong(12)
                        )
                        m.getOrPut(v.nodeId) { mutableListOf() }.add(v)
                    }
                    m
                }
                result[c.id] = SyncConversationSnapshot(c, nodes.map { n -> n.copy(variants = variantsByNode[n.id].orEmpty()) })
            }
            return result
        }

        override suspend fun <T> applyInSingleTransaction(block: suspend (DbTx) -> T): T {
            q("BEGIN IMMEDIATE") { it.step() }
            return try {
                val tx = object : DbTx {
                    override suspend fun readIdUpdatedAt(table: String) =
                        q("SELECT `id`, `updatedAt` FROM `$table`") { s ->
                            buildMap { while (s.step()) put(s.getText(0), if (s.isNull(1)) 0L else s.getLong(1)) }
                        }
                    override suspend fun readProviderKeys() =
                        q("SELECT `id`, `apiKey` FROM `providers`") { s ->
                            buildMap { while (s.step()) put(s.getText(0), s.getText(1)) }
                        }
                    override suspend fun readModelsByNaturalKey() =
                        q("SELECT `id`, `providerId`, `baseModelId`, `updatedAt` FROM `model_presets`") { s ->
                            buildMap { while (s.step()) put(s.getText(1) to s.getText(2), s.getText(0) to (if (s.isNull(3)) 0L else s.getLong(3))) }
                        }
                    override suspend fun execParams(sql: String, params: List<Any?>) {
                        q(sql, bind = { s ->
                            params.forEachIndexed { idx, v ->
                                val col = idx + 1
                                when (v) {
                                    null -> s.bindNull(col)
                                    is String -> s.bindText(col, v)
                                    is Long -> s.bindLong(col, v)
                                    is Int -> s.bindLong(col, v.toLong())
                                    else -> s.bindText(col, v.toString())
                                }
                            }
                        }) { it.step() }
                    }
                }
                val res = block(tx)
                q("COMMIT") { it.step() }
                res
            } catch (e: Throwable) {
                runCatching { q("ROLLBACK") { it.step() } }
                throw e
            }
        }
    }
}
