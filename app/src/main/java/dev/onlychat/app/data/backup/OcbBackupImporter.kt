package dev.onlychat.app.data.backup

import androidx.room.Transactor
import androidx.room.immediateTransaction
import androidx.room.useReaderConnection
import androidx.room.useWriterConnection
import androidx.sqlite.SQLiteConnection
import dev.onlychat.app.data.db.DatabaseMaintenanceCoordinator
import dev.onlychat.app.data.db.OnlyChatDatabase
import dev.onlychat.app.data.model.MessagePart
import dev.onlychat.app.data.model.ModelIdGenerator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.BufferedInputStream
import java.io.File
import java.io.InputStream
import java.io.PushbackInputStream
import java.security.MessageDigest
import java.util.UUID
import java.util.zip.ZipInputStream

/**
 * Streaming OCB v2 importer with:
 * - Zero plaintext `.zip` disk spill (`[OcbDecryptInputStream ->] ZipInputStream -> stagingDir`)
 * - Strict Zip Slip canonical path validation & unpack size cap
 * - Full SHA-256 verification against `manifest.json` before touching the DB
 * - Dry-run diff preview & 4 conflict resolution strategies
 * - Single-transaction true ACID restore (`immediateTransaction`, streaming JSONL, O(1) heap)
 */
object OcbBackupImporter {

    private const val MAX_UNPACK_BYTES: Long = 2L * 1024L * 1024L * 1024L // 2 GiB safety cap

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val compactJson = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
    }

    fun isEncryptedStream(input: InputStream): Pair<Boolean, PushbackInputStream> {
        val pb = PushbackInputStream(BufferedInputStream(input, 64 * 1024), 4)
        return OcbCrypto.isOcbeMagic(pb) to pb
    }

    /**
     * Streams archive directly into an isolated staging directory under [stagingRoot],
     * verifying Zip Slip safety and every SHA-256 digest declared in `manifest.json`.
     */
    suspend fun stageAndVerify(
        input: InputStream,
        stagingRoot: File,
        passphrase: CharArray?,
        onProgress: (OcbProgress) -> Unit = {}
    ): OcbStagedBackup = withContext(Dispatchers.IO) {
        val stagingDir = File(stagingRoot, "ocb_${UUID.randomUUID()}")
        stagingDir.mkdirs()
        val canonicalRoot = stagingDir.canonicalFile.path + File.separator
        val computedHashes = mutableMapOf<String, String>()
        var totalUnpacked = 0L

        try {
            val (encrypted, pb) = isEncryptedStream(input)
            val zipSource: InputStream = if (encrypted) {
                if (passphrase == null || passphrase.isEmpty()) {
                    throw OcbCryptoException("此备份已加密，请输入解密口令")
                }
                OcbDecryptInputStream(pb, passphrase, closeSource = true)
            } else {
                pb
            }

            onProgress(OcbProgress("正在流式解包并校验完整性…"))
            ZipInputStream(zipSource).use { zis ->
                val buf = ByteArray(16 * 1024)
                var entryCount = 0
                while (true) {
                    val entry = zis.nextEntry ?: break
                    val name = entry.name
                    if (entry.isDirectory) {
                        zis.closeEntry()
                        continue
                    }
                    // Reject path traversal (Zip Slip)
                    if (name.startsWith("/") || name.startsWith("\\") || name.contains("..")) {
                        throw SecurityException("检测到非法 ZIP 路径：$name")
                    }
                    val target = File(stagingDir, name)
                    if (!target.canonicalFile.path.startsWith(canonicalRoot)) {
                        throw SecurityException("检测到 Zip Slip 越界路径：$name")
                    }
                    target.parentFile?.mkdirs()

                    val md = MessageDigest.getInstance("SHA-256")
                    target.outputStream().buffered().use { out ->
                        while (true) {
                            val n = zis.read(buf)
                            if (n <= 0) break
                            totalUnpacked += n
                            if (totalUnpacked > MAX_UNPACK_BYTES) {
                                throw IllegalStateException("解包体积超过 2 GiB 安全上限")
                            }
                            md.update(buf, 0, n)
                            out.write(buf, 0, n)
                        }
                    }
                    computedHashes[name] = toHex(md.digest())
                    entryCount++
                    if (entryCount % 10 == 0) {
                        onProgress(OcbProgress("正在解包校验（已处理 $entryCount 项）…"))
                    }
                    zis.closeEntry()
                }
            }

            val manifestFile = File(stagingDir, OcbManifest.FILE_MANIFEST)
            if (!manifestFile.isFile) {
                throw IllegalStateException("备份缺少 manifest.json，不是有效的 OCB v2 备份")
            }
            val manifest = json.decodeFromString<OcbManifest>(manifestFile.readText(Charsets.UTF_8))
            if (manifest.format != OcbManifest.FORMAT_ID) {
                throw IllegalStateException("不支持的备份格式：${manifest.format}")
            }
            if (manifest.minReaderVersion > OcbManifest.CURRENT_FORMAT_VERSION) {
                throw IllegalStateException("此备份需要更新版本的 OnlyChat（要求格式 v${manifest.minReaderVersion}）")
            }

            // Verify every declared file hash
            for ((path, expectedHash) in manifest.sha256) {
                val actualHash = computedHashes[path]
                    ?: throw IllegalStateException("备份完整性校验失败：缺少文件 $path")
                if (!actualHash.equals(expectedHash, ignoreCase = true)) {
                    throw IllegalStateException("备份完整性校验失败：文件 $path 的 SHA-256 不匹配")
                }
            }
            // Verify every mediaIndex hash
            for ((path, meta) in manifest.mediaIndex) {
                val actualHash = computedHashes[path]
                    ?: throw IllegalStateException("备份完整性校验失败：缺少媒体文件 $path")
                if (!actualHash.equals(meta.sha256, ignoreCase = true)) {
                    throw IllegalStateException("备份完整性校验失败：媒体 $path 的 SHA-256 不匹配")
                }
            }

            OcbStagedBackup(stagingDir, manifest)
        } catch (e: Exception) {
            runCatching { stagingDir.deleteRecursively() }
            throw e
        }
    }

    suspend fun dryRunScan(database: OnlyChatDatabase, staged: OcbStagedBackup): OcbScanResult =
        withContext(Dispatchers.IO) {
            val sql = roomReader(database)
            dryRunScanInternal(sql, staged)
        }

    suspend fun dryRunScanConnection(connection: SQLiteConnection, staged: OcbStagedBackup): OcbScanResult {
        val sql = rawReader(connection)
        return dryRunScanInternal(sql, staged)
    }

    private suspend fun dryRunScanInternal(sql: SqlReader, staged: OcbStagedBackup): OcbScanResult {
        val existingModules = sql.readStringSet("SELECT `id` FROM `prompt_modules`")
        val existingProviders = sql.readStringSet("SELECT `id` FROM `providers`")
        val existingModels = sql.readPairSet("SELECT `providerId`, `baseModelId` FROM `model_presets`")
        val existingAssistants = sql.readStringSet("SELECT `id` FROM `assistants`")
        val existingConvs = sql.readStringSet("SELECT `id` FROM `conversations`")

        var newModules = 0; var conflictModules = 0
        forEachJsonl<OcbPromptModuleRecord>(File(staged.stagingDir, OcbManifest.FILE_PROMPT_MODULES)) { r ->
            if (r.id in existingModules) conflictModules++ else newModules++
        }
        var newProviders = 0; var conflictProviders = 0
        forEachJsonl<OcbProviderRecord>(File(staged.stagingDir, OcbManifest.FILE_PROVIDERS)) { r ->
            if (r.id in existingProviders) conflictProviders++ else newProviders++
        }
        var newModels = 0; var conflictModels = 0
        forEachJsonl<OcbModelRecord>(File(staged.stagingDir, OcbManifest.FILE_MODELS)) { r ->
            if ((r.providerId to r.baseModelId) in existingModels) conflictModels++ else newModels++
        }
        var newAssistants = 0; var conflictAssistants = 0
        forEachJsonl<OcbAssistantRecord>(File(staged.stagingDir, OcbManifest.FILE_ASSISTANTS)) { r ->
            if (r.id in existingAssistants) conflictAssistants++ else newAssistants++
        }
        var newConvs = 0; var conflictConvs = 0
        forEachJsonl<OcbConversationRecord>(File(staged.stagingDir, OcbManifest.FILE_CONVERSATIONS)) { r ->
            if (r.id in existingConvs) conflictConvs++ else newConvs++
        }

        val missingMedia = staged.manifest.mediaIndex.keys.count { path ->
            !File(staged.stagingDir, path).isFile
        }

        return OcbScanResult(
            manifest = staged.manifest,
            newModules = newModules,
            conflictModules = conflictModules,
            newProviders = newProviders,
            conflictProviders = conflictProviders,
            newModels = newModels,
            conflictModels = conflictModels,
            newAssistants = newAssistants,
            conflictAssistants = conflictAssistants,
            newConversations = newConvs,
            conflictConversations = conflictConvs,
            missingMediaCount = missingMedia
        )
    }

    /**
     * Reads optional `prefs.json` from a staged backup.
     */
    fun readPrefs(staged: OcbStagedBackup): OcbPrefsRecord? {
        val f = File(staged.stagingDir, OcbManifest.FILE_PREFS)
        if (!f.isFile) return null
        return runCatching { json.decodeFromString<OcbPrefsRecord>(f.readText(Charsets.UTF_8)) }.getOrNull()
    }

    /**
     * Reads optional `sync_config.json` from a staged backup.
     */
    fun readSyncConfig(staged: OcbStagedBackup): OcbSyncConfigRecord? {
        val f = File(staged.stagingDir, OcbManifest.FILE_SYNC_CONFIG)
        if (!f.isFile) return null
        return runCatching { json.decodeFromString<OcbSyncConfigRecord>(f.readText(Charsets.UTF_8)) }.getOrNull()
    }

    /**
     * Commits verified staged backup into Room in **ONE single SQLite WAL immediateTransaction**
     * protected by [DatabaseMaintenanceCoordinator.maintenanceMutex].
     */
    suspend fun commitImport(
        database: OnlyChatDatabase,
        staged: OcbStagedBackup,
        strategy: OcbConflictStrategy,
        filesDir: File,
        onProgress: (OcbProgress) -> Unit = {},
        cleanupStaging: Boolean = true
    ): OcbImportSummary = withContext(Dispatchers.IO) {
        try {
            val (mediaCopied, mediaPathMap) = copyMediaToFilesDir(staged, filesDir, onProgress)
            onProgress(OcbProgress("正在单事务原子写入数据库…"))
            DatabaseMaintenanceCoordinator.maintenanceMutex.withLock {
                database.useWriterConnection { transactor ->
                    transactor.immediateTransaction {
                        val rw = pooledReadWrite(this)
                        importIntoTransaction(
                            rw = rw,
                            staged = staged,
                            strategy = strategy,
                            mediaPathMap = mediaPathMap,
                            mediaCopied = mediaCopied,
                            onProgress = onProgress
                        )
                    }
                }
            }
        } finally {
            if (cleanupStaging) {
                staged.cleanup()
            }
        }
    }

    /**
     * Pure transactional helper for JVM unit tests using raw [SQLiteConnection].
     * Wraps the ENTIRE import in ONE `BEGIN IMMEDIATE` / `COMMIT` / `ROLLBACK` transaction.
     */
    suspend fun commitImportOnConnection(
        connection: SQLiteConnection,
        staged: OcbStagedBackup,
        strategy: OcbConflictStrategy,
        filesDir: File,
        onProgress: (OcbProgress) -> Unit = {},
        cleanupStaging: Boolean = true,
        faultInjectAfterNodes: Int = -1
    ): OcbImportSummary {
        try {
            val (mediaCopied, mediaPathMap) = copyMediaToFilesDir(staged, filesDir, onProgress)
            execRaw(connection, "BEGIN IMMEDIATE")
            return try {
                val rw = rawReadWrite(connection)
                val summary = importIntoTransaction(
                    rw = rw,
                    staged = staged,
                    strategy = strategy,
                    mediaPathMap = mediaPathMap,
                    mediaCopied = mediaCopied,
                    onProgress = onProgress,
                    faultInjectAfterNodes = faultInjectAfterNodes
                )
                execRaw(connection, "COMMIT")
                summary
            } catch (e: Throwable) {
                runCatching { execRaw(connection, "ROLLBACK") }
                throw e
            }
        } finally {
            if (cleanupStaging) {
                staged.cleanup()
            }
        }
    }

    private fun copyMediaToFilesDir(
        staged: OcbStagedBackup,
        filesDir: File,
        onProgress: (OcbProgress) -> Unit
    ): Pair<Int, Map<String, String>> {
        val map = mutableMapOf<String, String>()
        var copied = 0
        val total = staged.manifest.mediaIndex.size
        var idx = 0
        for ((entryName, meta) in staged.manifest.mediaIndex) {
            idx++
            if (total > 0 && (idx % 5 == 0 || idx == total)) {
                onProgress(OcbProgress("正在落盘附件与头像…", idx, total))
            }
            val src = File(staged.stagingDir, entryName)
            if (!src.isFile) continue
            val dst = File(filesDir, entryName)
            dst.parentFile?.mkdirs()
            if (!dst.isFile || dst.length() != meta.sizeBytes) {
                val tmp = File(dst.parentFile, ".tmp_${UUID.randomUUID()}")
                src.inputStream().buffered().use { input ->
                    tmp.outputStream().buffered().use { out -> input.copyTo(out) }
                }
                if (!tmp.renameTo(dst)) {
                    tmp.copyTo(dst, overwrite = true)
                    tmp.delete()
                }
                copied++
            }
            map[entryName] = dst.absolutePath
        }
        return copied to map
    }

    private suspend fun importIntoTransaction(
        rw: SqlReadWrite,
        staged: OcbStagedBackup,
        strategy: OcbConflictStrategy,
        mediaPathMap: Map<String, String>,
        mediaCopied: Int,
        onProgress: (OcbProgress) -> Unit,
        faultInjectAfterNodes: Int = -1
    ): OcbImportSummary {
        val now = System.currentTimeMillis()
        var modulesImported = 0
        var providersImported = 0
        var modelsImported = 0
        var assistantsImported = 0
        var convsImported = 0
        var convsSkipped = 0
        var nodesImported = 0
        var variantsImported = 0

        // 1. Prompt Modules
        val existingModules = rw.readIdUpdatedAt("prompt_modules", "updatedAt")
        forEachJsonl<OcbPromptModuleRecord>(File(staged.stagingDir, OcbManifest.FILE_PROMPT_MODULES)) { r ->
            val localUpdated = existingModules[r.id]
            val shouldWrite = shouldOverwriteSimple(localUpdated, r.updatedAtMs ?: 0L, strategy)
            if (shouldWrite) {
                rw.execParams(
                    """
                    INSERT OR REPLACE INTO `prompt_modules`
                        (`id`, `name`, `content`, `description`, `sortOrder`, `createdAt`, `updatedAt`)
                    VALUES (?, ?, ?, ?, ?, ?, ?)
                    """.trimIndent(),
                    listOf(r.id, r.name, r.content, r.description, r.sortOrder.toLong(), r.createdAtMs ?: 0L, r.updatedAtMs ?: now)
                )
                rw.deleteTombstone("prompt_module", r.id)
                modulesImported++
            }
        }

        // 2. Providers
        val existingProviders = rw.readIdUpdatedAt("providers", "updatedAt")
        val existingProviderKeys = rw.readProviderApiKeys()
        forEachJsonl<OcbProviderRecord>(File(staged.stagingDir, OcbManifest.FILE_PROVIDERS)) { r ->
            val localUpdated = existingProviders[r.id]
            val shouldWrite = shouldOverwriteSimple(localUpdated, r.updatedAtMs ?: 0L, strategy)
            if (shouldWrite) {
                // Preserve local API key when restoring a sanitized backup
                val finalKey = r.apiKey.ifBlank { existingProviderKeys[r.id].orEmpty() }
                rw.execParams(
                    """
                    INSERT OR REPLACE INTO `providers`
                        (`id`, `name`, `type`, `baseUrl`, `apiKey`, `defaultPolicyJson`, `enabled`, `sortOrder`, `updatedAt`)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """.trimIndent(),
                    listOf(
                        r.id, r.name, r.type, r.baseUrl, finalKey, r.defaultPolicyJson,
                        if (r.enabled) 1L else 0L, r.sortOrder.toLong(), r.updatedAtMs ?: now
                    )
                )
                rw.deleteTombstone("provider", r.id)
                providersImported++
            }
        }

        // 3. Models (strict natural-key dedup by (providerId, baseModelId) + ID remap map)
        val modelIdRemap = mutableMapOf<String, String>()
        val existingModelsByNatural = rw.readModelsByNaturalKey()
        forEachJsonl<OcbModelRecord>(File(staged.stagingDir, OcbManifest.FILE_MODELS)) { r ->
            val cleanBase = r.baseModelId.trim()
            val naturalKey = r.providerId to cleanBase
            val existing = existingModelsByNatural[naturalKey]
            if (existing != null) {
                modelIdRemap[r.id] = existing.first
                if (strategy == OcbConflictStrategy.OVERWRITE_LOCAL ||
                    (strategy == OcbConflictStrategy.KEEP_NEWER && (r.updatedAtMs ?: 0L) > existing.second)
                ) {
                    rw.execParams(
                        """
                        UPDATE `model_presets`
                        SET `displayName` = ?, `defaultPolicyJson` = ?, `contextLength` = ?, `isFavorite` = ?, `updatedAt` = ?
                        WHERE `id` = ?
                        """.trimIndent(),
                        listOf(
                            r.displayName, r.defaultPolicyJson, r.contextLength?.toLong(),
                            if (r.isFavorite) 1L else 0L, r.updatedAtMs ?: now, existing.first
                        )
                    )
                    modelsImported++
                }
            } else {
                val targetId = r.id.ifBlank { ModelIdGenerator.deterministicModelId(r.providerId, cleanBase) }
                rw.execParams(
                    """
                    INSERT OR REPLACE INTO `model_presets`
                        (`id`, `providerId`, `baseModelId`, `displayName`, `defaultPolicyJson`, `contextLength`, `isFavorite`, `updatedAt`)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                    """.trimIndent(),
                    listOf(
                        targetId, r.providerId, cleanBase, r.displayName, r.defaultPolicyJson,
                        r.contextLength?.toLong(), if (r.isFavorite) 1L else 0L, r.updatedAtMs ?: now
                    )
                )
                rw.deleteTombstone("model_preset", targetId)
                modelIdRemap[r.id] = targetId
                existingModelsByNatural[naturalKey] = targetId to (r.updatedAtMs ?: now)
                modelsImported++
            }
        }

        // 4. Assistants
        val existingAssistants = rw.readIdUpdatedAt("assistants", "updatedAt")
        forEachJsonl<OcbAssistantRecord>(File(staged.stagingDir, OcbManifest.FILE_ASSISTANTS)) { r ->
            val localUpdated = existingAssistants[r.id]
            val shouldWrite = shouldOverwriteSimple(localUpdated, r.updatedAtMs ?: 0L, strategy)
            if (shouldWrite) {
                val localAvatar = r.avatarRef?.let { mediaPathMap[it] }
                val remappedModelId = r.defaultModelId?.let { modelIdRemap[it] ?: it }
                rw.execParams(
                    """
                    INSERT OR REPLACE INTO `assistants`
                        (`id`, `name`, `description`, `corePrompt`, `moduleIdsJson`, `defaultProviderId`, `defaultModelId`, `defaultPolicyJson`, `avatarPath`, `isDefault`, `sourceApp`, `externalId`, `sortOrder`, `createdAt`, `updatedAt`)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """.trimIndent(),
                    listOf(
                        r.id, r.name, r.description, r.corePrompt, r.moduleIdsJson,
                        r.defaultProviderId, remappedModelId, r.defaultPolicyJson, localAvatar,
                        if (r.isDefault) 1L else 0L, r.sourceApp, r.externalId,
                        r.sortOrder.toLong(), r.createdAtMs ?: 0L, r.updatedAtMs ?: now
                    )
                )
                rw.deleteTombstone("assistant", r.id)
                assistantsImported++
            }
        }

        // 5. Conversations (build convIdRemap for IMPORT_AS_COPY and acceptedConvIds for streaming messages.jsonl)
        val existingConvs = rw.readIdUpdatedAt("conversations", "updatedAt")
        val acceptedConvIdMap = mutableMapOf<String, String>() // incomingConvId -> targetConvId
        forEachJsonl<OcbConversationRecord>(File(staged.stagingDir, OcbManifest.FILE_CONVERSATIONS)) { r ->
            val localUpdated = existingConvs[r.id]
            val incomingUpdated = r.updatedAtMs ?: 0L
            val remappedModelId = r.activeModelId?.let { modelIdRemap[it] ?: it }
            val decision = if (localUpdated == null) {
                ConvDecision.INSERT_NEW
            } else {
                when (strategy) {
                    OcbConflictStrategy.SKIP_EXISTING -> ConvDecision.SKIP
                    OcbConflictStrategy.KEEP_NEWER -> if (incomingUpdated > localUpdated) ConvDecision.REPLACE else ConvDecision.SKIP
                    OcbConflictStrategy.OVERWRITE_LOCAL -> ConvDecision.REPLACE
                    OcbConflictStrategy.IMPORT_AS_COPY -> ConvDecision.COPY
                }
            }
            when (decision) {
                ConvDecision.SKIP -> convsSkipped++
                ConvDecision.INSERT_NEW, ConvDecision.REPLACE -> {
                    if (decision == ConvDecision.REPLACE) {
                        rw.execParams("DELETE FROM `message_nodes` WHERE `conversationId` = ?", listOf(r.id))
                    }
                    rw.execParams(
                        """
                        INSERT OR REPLACE INTO `conversations`
                            (`id`, `title`, `assistantId`, `systemPrompt`, `promptOverrideJson`, `isResearchMode`, `activeProviderId`, `activeModelId`, `policyOverrideJson`, `preview`, `isPinned`, `sourceApp`, `externalId`, `contentHash`, `createdAt`, `updatedAt`)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """.trimIndent(),
                        listOf(
                            r.id, r.title, r.assistantId, r.systemPrompt, r.promptOverrideJson,
                            if (r.isResearchMode) 1L else 0L, r.activeProviderId, remappedModelId,
                            r.policyOverrideJson, r.preview, if (r.isPinned) 1L else 0L, r.sourceApp,
                            r.externalId, r.contentHash, r.createdAtMs ?: 0L, r.updatedAtMs ?: now
                        )
                    )
                    rw.deleteTombstone("conversation", r.id)
                    acceptedConvIdMap[r.id] = r.id
                    convsImported++
                }
                ConvDecision.COPY -> {
                    val copyId = UUID.randomUUID().toString()
                    val copyTitle = if (r.title.endsWith("（导入副本）")) r.title else "${r.title}（导入副本）"
                    rw.execParams(
                        """
                        INSERT INTO `conversations`
                            (`id`, `title`, `assistantId`, `systemPrompt`, `promptOverrideJson`, `isResearchMode`, `activeProviderId`, `activeModelId`, `policyOverrideJson`, `preview`, `isPinned`, `sourceApp`, `externalId`, `contentHash`, `createdAt`, `updatedAt`)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """.trimIndent(),
                        listOf(
                            copyId, copyTitle, r.assistantId, r.systemPrompt, r.promptOverrideJson,
                            if (r.isResearchMode) 1L else 0L, r.activeProviderId, remappedModelId,
                            r.policyOverrideJson, r.preview, if (r.isPinned) 1L else 0L, r.sourceApp,
                            null, null, r.createdAtMs ?: 0L, r.updatedAtMs ?: now
                        )
                    )
                    acceptedConvIdMap[r.id] = copyId
                    convsImported++
                }
            }
        }

        // 6. Messages (strictly line-by-line streaming, O(1) heap!)
        val isCopyMode = strategy == OcbConflictStrategy.IMPORT_AS_COPY
        val totalExpectedNodes = staged.manifest.counts.messageNodes
        forEachJsonl<OcbMessageNodeRecord>(File(staged.stagingDir, OcbManifest.FILE_MESSAGES)) { node ->
            val targetConvId = acceptedConvIdMap[node.conversationId] ?: return@forEachJsonl
            val isCopiedConv = isCopyMode && targetConvId != node.conversationId
            val targetNodeId = if (isCopiedConv) UUID.randomUUID().toString() else node.id

            if (faultInjectAfterNodes in 0..nodesImported) {
                throw IllegalStateException("Injected fault for ACID rollback verification")
            }

            rw.execParams(
                """
                INSERT OR REPLACE INTO `message_nodes`
                    (`id`, `conversationId`, `nodeIndex`, `selectedVariantIndex`, `isBookmarked`, `createdAt`)
                VALUES (?, ?, ?, ?, ?, ?)
                """.trimIndent(),
                listOf(
                    targetNodeId, targetConvId, node.nodeIndex.toLong(),
                    node.selectedVariantIndex.toLong(), if (node.isBookmarked) 1L else 0L,
                    node.createdAtMs ?: 0L
                )
            )
            nodesImported++
            if (nodesImported % 200 == 0) {
                onProgress(OcbProgress("正在原子写入消息…", nodesImported, totalExpectedNodes))
            }

            for (v in node.variants) {
                val targetVarId = if (isCopiedConv) UUID.randomUUID().toString() else v.id
                val remappedParts = remapAttachmentPaths(v.partsJson, mediaPathMap)
                rw.execParams(
                    """
                    INSERT OR REPLACE INTO `message_variants`
                        (`id`, `nodeId`, `conversationId`, `variantIndex`, `role`, `partsJson`, `plainText`, `status`, `modelSnapshotJson`, `usageJson`, `wireTraceJson`, `isContextCheckpoint`, `createdAt`, `finishedAt`)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """.trimIndent(),
                    listOf(
                        targetVarId, targetNodeId, targetConvId, v.variantIndex.toLong(),
                        v.role, remappedParts, v.plainText, v.status.lowercase(),
                        v.modelSnapshotJson, v.usageJson, v.wireTraceJson,
                        if (v.isContextCheckpoint) 1L else 0L, v.createdAtMs ?: 0L, v.finishedAtMs
                    )
                )
                variantsImported++
            }
        }

        return OcbImportSummary(
            modulesImported = modulesImported,
            providersImported = providersImported,
            modelsImported = modelsImported,
            assistantsImported = assistantsImported,
            conversationsImported = convsImported,
            conversationsSkipped = convsSkipped,
            nodesImported = nodesImported,
            variantsImported = variantsImported,
            mediaCopied = mediaCopied,
            prefsApplied = false,
            syncConfigFound = File(staged.stagingDir, OcbManifest.FILE_SYNC_CONFIG).isFile
        )
    }

    private enum class ConvDecision { INSERT_NEW, REPLACE, SKIP, COPY }

    private fun shouldOverwriteSimple(localUpdated: Long?, incomingUpdated: Long, strategy: OcbConflictStrategy): Boolean {
        if (localUpdated == null) return true
        return when (strategy) {
            OcbConflictStrategy.SKIP_EXISTING, OcbConflictStrategy.IMPORT_AS_COPY -> false
            OcbConflictStrategy.KEEP_NEWER -> incomingUpdated > localUpdated
            OcbConflictStrategy.OVERWRITE_LOCAL -> true
        }
    }

    private fun remapAttachmentPaths(rawPartsJson: String, mediaPathMap: Map<String, String>): String {
        if (mediaPathMap.isEmpty() || rawPartsJson.isBlank() || rawPartsJson == "[]") return rawPartsJson
        val parts = runCatching { compactJson.decodeFromString<List<MessagePart>>(rawPartsJson) }.getOrNull()
            ?: return rawPartsJson
        var changed = false
        val rewritten = parts.map { part ->
            if (part is MessagePart.Attachment) {
                val mapped = mediaPathMap[part.uriPath]
                if (mapped != null) {
                    changed = true
                    part.copy(uriPath = mapped)
                } else part
            } else part
        }
        return if (changed) compactJson.encodeToString(rewritten) else rawPartsJson
    }

    private inline fun <reified T> forEachJsonl(file: File, block: (T) -> Unit) {
        if (!file.isFile) return
        file.bufferedReader(Charsets.UTF_8).useLines { lines ->
            lines.forEach { line ->
                if (line.isNotBlank()) {
                    block(json.decodeFromString<T>(line))
                }
            }
        }
    }

    private fun toHex(bytes: ByteArray): String {
        val hex = "0123456789abcdef"
        val out = CharArray(bytes.size * 2)
        for (i in bytes.indices) {
            val v = bytes[i].toInt() and 0xFF
            out[i * 2] = hex[v ushr 4]
            out[i * 2 + 1] = hex[v and 0x0F]
        }
        return String(out)
    }

    private interface SqlReader {
        suspend fun readStringSet(sql: String): Set<String>
        suspend fun readPairSet(sql: String): Set<Pair<String, String>>
    }

    private interface SqlReadWrite {
        suspend fun readIdUpdatedAt(table: String, updatedCol: String): Map<String, Long>
        suspend fun readProviderApiKeys(): Map<String, String>
        suspend fun readModelsByNaturalKey(): MutableMap<Pair<String, String>, Pair<String, Long>>
        suspend fun execParams(sql: String, params: List<Any?>)
        suspend fun deleteTombstone(entityType: String, entityId: String) {
            execParams(
                "DELETE FROM `sync_tombstones` WHERE `entityType` = ? AND `entityId` = ?",
                listOf(entityType, entityId)
            )
        }
    }

    private fun roomReader(database: OnlyChatDatabase): SqlReader = object : SqlReader {
        override suspend fun readStringSet(sql: String): Set<String> =
            database.useReaderConnection { conn ->
                conn.usePrepared(sql) { stmt ->
                    buildSet {
                        while (stmt.step()) add(stmt.getText(0))
                    }
                }
            }

        override suspend fun readPairSet(sql: String): Set<Pair<String, String>> =
            database.useReaderConnection { conn ->
                conn.usePrepared(sql) { stmt ->
                    buildSet {
                        while (stmt.step()) add(stmt.getText(0) to stmt.getText(1))
                    }
                }
            }
    }

    private fun rawReader(connection: SQLiteConnection): SqlReader = object : SqlReader {
        override suspend fun readStringSet(sql: String): Set<String> {
            val stmt = connection.prepare(sql)
            return try {
                buildSet { while (stmt.step()) add(stmt.getText(0)) }
            } finally {
                stmt.close()
            }
        }

        override suspend fun readPairSet(sql: String): Set<Pair<String, String>> {
            val stmt = connection.prepare(sql)
            return try {
                buildSet { while (stmt.step()) add(stmt.getText(0) to stmt.getText(1)) }
            } finally {
                stmt.close()
            }
        }
    }

    private fun pooledReadWrite(scope: androidx.room.TransactionScope<*>): SqlReadWrite = object : SqlReadWrite {
        override suspend fun readIdUpdatedAt(table: String, updatedCol: String): Map<String, Long> =
            scope.usePrepared("SELECT `id`, `$updatedCol` FROM `$table`") { stmt ->
                buildMap {
                    while (stmt.step()) {
                        put(stmt.getText(0), if (stmt.isNull(1)) 0L else stmt.getLong(1))
                    }
                }
            }

        override suspend fun readProviderApiKeys(): Map<String, String> =
            scope.usePrepared("SELECT `id`, `apiKey` FROM `providers`") { stmt ->
                buildMap {
                    while (stmt.step()) put(stmt.getText(0), stmt.getText(1))
                }
            }

        override suspend fun readModelsByNaturalKey(): MutableMap<Pair<String, String>, Pair<String, Long>> =
            scope.usePrepared("SELECT `id`, `providerId`, `baseModelId`, `updatedAt` FROM `model_presets`") { stmt ->
                val map = mutableMapOf<Pair<String, String>, Pair<String, Long>>()
                while (stmt.step()) {
                    val id = stmt.getText(0)
                    val prov = stmt.getText(1)
                    val base = stmt.getText(2)
                    val updated = if (stmt.isNull(3)) 0L else stmt.getLong(3)
                    map[prov to base] = id to updated
                }
                map
            }

        override suspend fun execParams(sql: String, params: List<Any?>) {
            scope.usePrepared(sql) { stmt ->
                params.forEachIndexed { idx, v ->
                    val col = idx + 1
                    when (v) {
                        null -> stmt.bindNull(col)
                        is String -> stmt.bindText(col, v)
                        is Long -> stmt.bindLong(col, v)
                        is Int -> stmt.bindLong(col, v.toLong())
                        else -> stmt.bindText(col, v.toString())
                    }
                }
                stmt.step()
            }
        }
    }

    private fun execRaw(connection: SQLiteConnection, sql: String) {
        val stmt = connection.prepare(sql)
        try {
            stmt.step()
        } finally {
            stmt.close()
        }
    }

    private fun rawReadWrite(connection: SQLiteConnection): SqlReadWrite = object : SqlReadWrite {
        override suspend fun readIdUpdatedAt(table: String, updatedCol: String): Map<String, Long> {
            val stmt = connection.prepare("SELECT `id`, `$updatedCol` FROM `$table`")
            return try {
                buildMap {
                    while (stmt.step()) {
                        put(stmt.getText(0), if (stmt.isNull(1)) 0L else stmt.getLong(1))
                    }
                }
            } finally {
                stmt.close()
            }
        }

        override suspend fun readProviderApiKeys(): Map<String, String> {
            val stmt = connection.prepare("SELECT `id`, `apiKey` FROM `providers`")
            return try {
                buildMap {
                    while (stmt.step()) put(stmt.getText(0), stmt.getText(1))
                }
            } finally {
                stmt.close()
            }
        }

        override suspend fun readModelsByNaturalKey(): MutableMap<Pair<String, String>, Pair<String, Long>> {
            val stmt = connection.prepare("SELECT `id`, `providerId`, `baseModelId`, `updatedAt` FROM `model_presets`")
            return try {
                val map = mutableMapOf<Pair<String, String>, Pair<String, Long>>()
                while (stmt.step()) {
                    val id = stmt.getText(0)
                    val prov = stmt.getText(1)
                    val base = stmt.getText(2)
                    val updated = if (stmt.isNull(3)) 0L else stmt.getLong(3)
                    map[prov to base] = id to updated
                }
                map
            } finally {
                stmt.close()
            }
        }

        override suspend fun execParams(sql: String, params: List<Any?>) {
            val stmt = connection.prepare(sql)
            try {
                params.forEachIndexed { idx, v ->
                    val col = idx + 1
                    when (v) {
                        null -> stmt.bindNull(col)
                        is String -> stmt.bindText(col, v)
                        is Long -> stmt.bindLong(col, v)
                        is Int -> stmt.bindLong(col, v.toLong())
                        else -> stmt.bindText(col, v.toString())
                    }
                }
                stmt.step()
            } finally {
                stmt.close()
            }
        }
    }
}
