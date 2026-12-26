package dev.onlychat.app.data.backup

import androidx.room.PooledConnection
import androidx.room.useReaderConnection
import androidx.sqlite.SQLiteConnection
import dev.onlychat.app.data.db.OnlyChatDatabase
import dev.onlychat.app.data.model.MessagePart
import dev.onlychat.app.data.model.PolicyMerger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.BufferedOutputStream
import java.io.File
import java.io.OutputStream
import java.nio.charset.StandardCharsets
import java.security.DigestOutputStream
import java.security.MessageDigest
import java.util.TreeMap
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Streaming OCB v2 exporter.
 *
 * Pipes `JSONL / Media -> ZipOutputStream -> [optional OcbEncryptOutputStream] -> OutputStream`
 * with `manifest.json` written LAST, zero temporary plaintext `.zip` files on disk,
 * deterministic canonical ordering, and unconditional WireTrace redaction.
 */
object OcbBackupExporter {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = true
    }

    private val compactJson = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
    }

    private class CountingDigestOutputStream(private val target: OutputStream) : OutputStream() {
        private val md = MessageDigest.getInstance("SHA-256")
        var bytesWritten: Long = 0L
            private set

        override fun write(b: Int) {
            target.write(b)
            md.update(b.toByte())
            bytesWritten++
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            target.write(b, off, len)
            md.update(b, off, len)
            bytesWritten += len
        }

        fun hexDigest(): String = toHex(md.digest())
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

    private fun sha256File(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(16 * 1024)
        file.inputStream().use { input ->
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                md.update(buf, 0, n)
            }
        }
        return toHex(md.digest())
    }

    private suspend fun writeZipEntry(
        zos: ZipOutputStream,
        entryName: String,
        timestampMs: Long,
        block: suspend (OutputStream) -> Unit
    ): String {
        val entry = ZipEntry(entryName).apply {
            time = timestampMs
        }
        zos.putNextEntry(entry)
        val digestOut = CountingDigestOutputStream(zos)
        block(digestOut)
        zos.closeEntry()
        return digestOut.hexDigest()
    }

    private fun sanitizeProviderPolicy(rawJson: String, includeSecrets: Boolean): String {
        if (includeSecrets || rawJson.isBlank() || rawJson == "{}") return rawJson
        return runCatching {
            val policy = compactJson.decodeFromString<dev.onlychat.app.data.model.ApiPolicy>(rawJson)
            if (policy.customHeaders.isEmpty()) return rawJson
            val redacted = policy.copy(customHeaders = PolicyMerger.redactHeaders(policy.customHeaders))
            compactJson.encodeToString(redacted)
        }.getOrDefault(rawJson)
    }

    private fun redactPartsAttachments(
        rawPartsJson: String,
        includeAttachments: Boolean,
        mediaFilesByEntry: MutableMap<String, Pair<File, OcbMediaEntry>>,
        mediaBySourcePath: MutableMap<String, String>
    ): String {
        if (!includeAttachments || rawPartsJson.isBlank() || rawPartsJson == "[]") return rawPartsJson
        val parts = runCatching { compactJson.decodeFromString<List<MessagePart>>(rawPartsJson) }.getOrNull()
            ?: return rawPartsJson
        var changed = false
        val rewritten = parts.map { part ->
            if (part is MessagePart.Attachment && part.uriPath.isNotBlank()) {
                val cached = mediaBySourcePath[part.uriPath]
                if (cached != null) {
                    changed = true
                    part.copy(uriPath = cached)
                } else {
                    val file = File(part.uriPath)
                    if (file.isFile) {
                        val sha = sha256File(file)
                        val ext = file.extension.lowercase().takeIf { it.isNotBlank() && it.length <= 10 }?.let { ".$it" }.orEmpty()
                        val entryName = "attachments/$sha$ext"
                        mediaBySourcePath[part.uriPath] = entryName
                        mediaFilesByEntry.putIfAbsent(
                            entryName,
                            file to OcbMediaEntry(
                                sha256 = sha,
                                sizeBytes = file.length(),
                                mimeType = part.mimeType,
                                originalName = part.displayName
                            )
                        )
                        changed = true
                        part.copy(uriPath = entryName)
                    } else {
                        part
                    }
                }
            } else {
                part
            }
        }
        return if (changed) compactJson.encodeToString(rewritten) else rawPartsJson
    }

    suspend fun exportDatabase(
        database: OnlyChatDatabase,
        output: OutputStream,
        options: OcbExportOptions,
        onProgress: (OcbProgress) -> Unit = {}
    ): OcbManifest = withContext(Dispatchers.IO) {
        val adapter = object : SqlReader {
            override suspend fun <T> query(sql: String, bind: ((StatementBinder) -> Unit)?, reader: (RowCursor) -> T): T {
                return database.useReaderConnection { conn ->
                    conn.usePrepared(sql) { stmt ->
                        bind?.invoke(object : StatementBinder {
                            override fun bindText(index: Int, value: String) = stmt.bindText(index, value)
                        })
                        reader(object : RowCursor {
                            override fun step() = stmt.step()
                            override fun isNull(index: Int) = stmt.isNull(index)
                            override fun getText(index: Int) = stmt.getText(index)
                            override fun getLong(index: Int) = stmt.getLong(index)
                        })
                    }
                }
            }
        }
        exportInternal(adapter, output, options, onProgress)
    }

    /** Pure helper for JVM unit tests using raw [SQLiteConnection]. */
    suspend fun exportFromConnection(
        connection: SQLiteConnection,
        output: OutputStream,
        options: OcbExportOptions,
        onProgress: (OcbProgress) -> Unit = {}
    ): OcbManifest {
        val adapter = object : SqlReader {
            override suspend fun <T> query(sql: String, bind: ((StatementBinder) -> Unit)?, reader: (RowCursor) -> T): T {
                val stmt = connection.prepare(sql)
                return try {
                    bind?.invoke(object : StatementBinder {
                        override fun bindText(index: Int, value: String) = stmt.bindText(index, value)
                    })
                    reader(object : RowCursor {
                        override fun step() = stmt.step()
                        override fun isNull(index: Int) = stmt.isNull(index)
                        override fun getText(index: Int) = stmt.getText(index)
                        override fun getLong(index: Int) = stmt.getLong(index)
                    })
                } finally {
                    stmt.close()
                }
            }
        }
        return exportInternal(adapter, output, options, onProgress)
    }

    private interface StatementBinder {
        fun bindText(index: Int, value: String)
    }

    private interface RowCursor {
        fun step(): Boolean
        fun isNull(index: Int): Boolean
        fun getText(index: Int): String
        fun getLong(index: Int): Long
        fun getTextOrNull(index: Int): String? = if (isNull(index)) null else getText(index)
        fun getLongOrNull(index: Int): Long? = if (isNull(index)) null else getLong(index)
        fun getIntOrNull(index: Int): Int? = if (isNull(index)) null else getLong(index).toInt()
    }

    private interface SqlReader {
        suspend fun <T> query(
            sql: String,
            bind: ((StatementBinder) -> Unit)? = null,
            reader: (RowCursor) -> T
        ): T
    }

    private suspend fun exportInternal(
        sql: SqlReader,
        output: OutputStream,
        options: OcbExportOptions,
        onProgress: (OcbProgress) -> Unit
    ): OcbManifest {
        val encrypt = options.encrypted
        val pass = options.passphrase
        if (encrypt && (pass == null || pass.isEmpty())) {
            throw IllegalArgumentException("启用加密备份时必须提供口令")
        }

        val shaMap = TreeMap<String, String>()
        val mediaFilesByEntry = TreeMap<String, Pair<File, OcbMediaEntry>>()
        val mediaBySourcePath = mutableMapOf<String, String>()

        var moduleCount = 0
        var providerCount = 0
        var modelCount = 0
        var assistantCount = 0
        var convCount = 0
        var nodeCount = 0
        var variantCount = 0
        var attachmentCount = 0
        var avatarCount = 0

        val outerStream: OutputStream = if (encrypt) {
            OcbEncryptOutputStream(
                delegate = BufferedOutputStream(output, 64 * 1024),
                passphrase = pass!!,
                header = OcbCrypto.newArgon2Header(options.argon2Params),
                closeDelegate = false
            )
        } else {
            BufferedOutputStream(output, 64 * 1024)
        }

        ZipOutputStream(outerStream).use { zos ->
            zos.setLevel(Deflater.DEFAULT_COMPRESSION)
            val entryTime = options.createdAtMs

            // 1. prompt_modules.jsonl
            onProgress(OcbProgress("正在导出提示词模块…"))
            val modules = sql.query(
                "SELECT `id`, `name`, `content`, `description`, `sortOrder`, `createdAt`, `updatedAt` FROM `prompt_modules` ORDER BY `sortOrder` ASC, `id` ASC"
            ) { c ->
                buildList {
                    while (c.step()) {
                        add(
                            OcbPromptModuleRecord(
                                id = c.getText(0),
                                name = c.getText(1),
                                content = c.getText(2),
                                description = c.getText(3),
                                sortOrder = c.getLong(4).toInt(),
                                createdAtMs = c.getLongOrNull(5),
                                updatedAtMs = c.getLongOrNull(6)
                            )
                        )
                    }
                }
            }
            moduleCount = modules.size
            shaMap[OcbManifest.FILE_PROMPT_MODULES] = writeZipEntry(zos, OcbManifest.FILE_PROMPT_MODULES, entryTime) { out ->
                modules.forEach { rec ->
                    out.write(json.encodeToString(rec).toByteArray(StandardCharsets.UTF_8))
                    out.write('\n'.code)
                }
            }

            // 2. providers.jsonl
            onProgress(OcbProgress("正在导出服务商配置…"))
            val providers = sql.query(
                "SELECT `id`, `name`, `type`, `baseUrl`, `apiKey`, `defaultPolicyJson`, `enabled`, `sortOrder`, `updatedAt` FROM `providers` ORDER BY `sortOrder` ASC, `id` ASC"
            ) { c ->
                buildList {
                    while (c.step()) {
                        val rawKey = c.getText(4)
                        val rawPolicy = c.getText(5)
                        add(
                            OcbProviderRecord(
                                id = c.getText(0),
                                name = c.getText(1),
                                type = c.getText(2),
                                baseUrl = c.getText(3),
                                apiKey = if (options.includeSecrets) rawKey else "",
                                defaultPolicyJson = sanitizeProviderPolicy(rawPolicy, options.includeSecrets),
                                enabled = c.getLong(6) != 0L,
                                sortOrder = c.getLong(7).toInt(),
                                updatedAtMs = c.getLongOrNull(8)
                            )
                        )
                    }
                }
            }
            providerCount = providers.size
            shaMap[OcbManifest.FILE_PROVIDERS] = writeZipEntry(zos, OcbManifest.FILE_PROVIDERS, entryTime) { out ->
                providers.forEach { rec ->
                    out.write(json.encodeToString(rec).toByteArray(StandardCharsets.UTF_8))
                    out.write('\n'.code)
                }
            }

            // 3. models.jsonl
            onProgress(OcbProgress("正在导出模型预设…"))
            val models = sql.query(
                "SELECT `id`, `providerId`, `baseModelId`, `displayName`, `defaultPolicyJson`, `contextLength`, `isFavorite`, `updatedAt` FROM `model_presets` ORDER BY `providerId` ASC, `baseModelId` ASC, `id` ASC"
            ) { c ->
                buildList {
                    while (c.step()) {
                        add(
                            OcbModelRecord(
                                id = c.getText(0),
                                providerId = c.getText(1),
                                baseModelId = c.getText(2),
                                displayName = c.getText(3),
                                defaultPolicyJson = c.getText(4),
                                contextLength = c.getIntOrNull(5),
                                isFavorite = c.getLong(6) != 0L,
                                updatedAtMs = c.getLongOrNull(7)
                            )
                        )
                    }
                }
            }
            modelCount = models.size
            shaMap[OcbManifest.FILE_MODELS] = writeZipEntry(zos, OcbManifest.FILE_MODELS, entryTime) { out ->
                models.forEach { rec ->
                    out.write(json.encodeToString(rec).toByteArray(StandardCharsets.UTF_8))
                    out.write('\n'.code)
                }
            }

            // 4. assistants.jsonl
            onProgress(OcbProgress("正在导出角色预设…"))
            val assistants = sql.query(
                "SELECT `id`, `name`, `description`, `corePrompt`, `moduleIdsJson`, `defaultProviderId`, `defaultModelId`, `defaultPolicyJson`, `avatarPath`, `isDefault`, `sourceApp`, `externalId`, `sortOrder`, `createdAt`, `updatedAt` FROM `assistants` ORDER BY `isDefault` DESC, `sortOrder` ASC, `id` ASC"
            ) { c ->
                buildList {
                    while (c.step()) {
                        val rawAvatar = c.getTextOrNull(8)
                        val avatarRef = if (options.includeAvatars && !rawAvatar.isNullOrBlank()) {
                            val file = File(rawAvatar)
                            if (file.isFile) {
                                val cached = mediaBySourcePath[rawAvatar]
                                if (cached != null) cached else {
                                    val sha = sha256File(file)
                                    val ext = file.extension.lowercase().takeIf { it.isNotBlank() && it.length <= 10 }?.let { ".$it" }.orEmpty()
                                    val entryName = "avatars/$sha$ext"
                                    mediaBySourcePath[rawAvatar] = entryName
                                    mediaFilesByEntry.putIfAbsent(
                                        entryName,
                                        file to OcbMediaEntry(
                                            sha256 = sha,
                                            sizeBytes = file.length(),
                                            mimeType = if (ext == ".png") "image/png" else "image/jpeg",
                                            originalName = file.name
                                        )
                                    )
                                    entryName
                                }
                            } else null
                        } else null

                        add(
                            OcbAssistantRecord(
                                id = c.getText(0),
                                name = c.getText(1),
                                description = c.getText(2),
                                corePrompt = c.getText(3),
                                moduleIdsJson = c.getText(4),
                                defaultProviderId = c.getTextOrNull(5),
                                defaultModelId = c.getTextOrNull(6),
                                defaultPolicyJson = c.getText(7),
                                avatarRef = avatarRef,
                                isDefault = c.getLong(9) != 0L,
                                sourceApp = c.getTextOrNull(10),
                                externalId = c.getTextOrNull(11),
                                sortOrder = c.getLong(12).toInt(),
                                createdAtMs = c.getLongOrNull(13),
                                updatedAtMs = c.getLongOrNull(14)
                            )
                        )
                    }
                }
            }
            assistantCount = assistants.size
            shaMap[OcbManifest.FILE_ASSISTANTS] = writeZipEntry(zos, OcbManifest.FILE_ASSISTANTS, entryTime) { out ->
                assistants.forEach { rec ->
                    out.write(json.encodeToString(rec).toByteArray(StandardCharsets.UTF_8))
                    out.write('\n'.code)
                }
            }

            // 5. conversations.jsonl
            onProgress(OcbProgress("正在导出对话列表…"))
            val conversations = sql.query(
                "SELECT `id`, `title`, `assistantId`, `systemPrompt`, `promptOverrideJson`, `isResearchMode`, `activeProviderId`, `activeModelId`, `policyOverrideJson`, `preview`, `isPinned`, `sourceApp`, `externalId`, `contentHash`, `createdAt`, `updatedAt` FROM `conversations` ORDER BY `id` ASC"
            ) { c ->
                buildList {
                    while (c.step()) {
                        add(
                            OcbConversationRecord(
                                id = c.getText(0),
                                title = c.getText(1),
                                assistantId = c.getText(2),
                                systemPrompt = c.getText(3),
                                promptOverrideJson = c.getTextOrNull(4) ?: "{}",
                                isResearchMode = c.getLong(5) != 0L,
                                activeProviderId = c.getTextOrNull(6),
                                activeModelId = c.getTextOrNull(7),
                                policyOverrideJson = c.getText(8),
                                preview = c.getText(9),
                                isPinned = c.getLong(10) != 0L,
                                sourceApp = c.getTextOrNull(11),
                                externalId = c.getTextOrNull(12),
                                contentHash = c.getTextOrNull(13),
                                createdAtMs = c.getLongOrNull(14),
                                updatedAtMs = c.getLongOrNull(15)
                            )
                        )
                    }
                }
            }
            convCount = conversations.size
            shaMap[OcbManifest.FILE_CONVERSATIONS] = writeZipEntry(zos, OcbManifest.FILE_CONVERSATIONS, entryTime) { out ->
                conversations.forEach { rec ->
                    out.write(json.encodeToString(rec).toByteArray(StandardCharsets.UTF_8))
                    out.write('\n'.code)
                }
            }

            // 6. messages.jsonl (per-conversation streaming to keep RAM bounded)
            shaMap[OcbManifest.FILE_MESSAGES] = writeZipEntry(zos, OcbManifest.FILE_MESSAGES, entryTime) { out ->
                for ((idx, conv) in conversations.withIndex()) {
                    if (idx % 10 == 0 || idx == conversations.lastIndex) {
                        onProgress(OcbProgress("正在导出消息历史…", idx + 1, conversations.size))
                    }
                    val nodes = sql.query(
                        sql = "SELECT `id`, `conversationId`, `nodeIndex`, `selectedVariantIndex`, `isBookmarked`, `createdAt` FROM `message_nodes` WHERE `conversationId` = ? ORDER BY `nodeIndex` ASC, `id` ASC",
                        bind = { it.bindText(1, conv.id) }
                    ) { c ->
                        buildList {
                            while (c.step()) {
                                add(
                                    OcbMessageNodeRecord(
                                        id = c.getText(0),
                                        conversationId = c.getText(1),
                                        nodeIndex = c.getLong(2).toInt(),
                                        selectedVariantIndex = c.getLong(3).toInt(),
                                        isBookmarked = c.getLong(4) != 0L,
                                        createdAtMs = c.getLongOrNull(5)
                                    )
                                )
                            }
                        }
                    }
                    if (nodes.isEmpty()) continue

                    val variantsByNode = sql.query(
                        sql = "SELECT `id`, `nodeId`, `conversationId`, `variantIndex`, `role`, `partsJson`, `plainText`, `status`, `modelSnapshotJson`, `usageJson`, `wireTraceJson`, `isContextCheckpoint`, `createdAt`, `finishedAt` FROM `message_variants` WHERE `conversationId` = ? ORDER BY `nodeId` ASC, `variantIndex` ASC, `id` ASC",
                        bind = { it.bindText(1, conv.id) }
                    ) { c ->
                        val map = mutableMapOf<String, MutableList<OcbMessageVariantRecord>>()
                        while (c.step()) {
                            val rawTrace = c.getTextOrNull(10)
                            // Double-insurance redaction whenever wireTraces are included
                            val finalTrace = if (options.includeWireTraces && !rawTrace.isNullOrBlank()) {
                                PolicyMerger.redactWireTraceJson(rawTrace)
                            } else {
                                null
                            }
                            val partsJson = redactPartsAttachments(
                                rawPartsJson = c.getText(5),
                                includeAttachments = options.includeAttachments,
                                mediaFilesByEntry = mediaFilesByEntry,
                                mediaBySourcePath = mediaBySourcePath
                            )
                            val v = OcbMessageVariantRecord(
                                id = c.getText(0),
                                nodeId = c.getText(1),
                                conversationId = c.getText(2),
                                variantIndex = c.getLong(3).toInt(),
                                role = c.getText(4),
                                partsJson = partsJson,
                                plainText = c.getText(6),
                                status = c.getText(7).lowercase(),
                                modelSnapshotJson = c.getTextOrNull(8),
                                usageJson = c.getTextOrNull(9),
                                wireTraceJson = finalTrace,
                                isContextCheckpoint = c.getLong(11) != 0L,
                                createdAtMs = c.getLongOrNull(12),
                                finishedAtMs = c.getLongOrNull(13)
                            )
                            map.getOrPut(v.nodeId) { mutableListOf() }.add(v)
                        }
                        map
                    }

                    for (node in nodes) {
                        val sortedVariants = variantsByNode[node.id]
                            ?.sortedWith(compareBy<OcbMessageVariantRecord> { it.variantIndex }.thenBy { it.id })
                            .orEmpty()
                        val fullNode = node.copy(variants = sortedVariants)
                        out.write(json.encodeToString(fullNode).toByteArray(StandardCharsets.UTF_8))
                        out.write('\n'.code)
                        nodeCount++
                        variantCount += sortedVariants.size
                    }
                }
            }

            // 7. prefs.json
            options.prefs?.let { prefs ->
                onProgress(OcbProgress("正在导出偏好设置…"))
                shaMap[OcbManifest.FILE_PREFS] = writeZipEntry(zos, OcbManifest.FILE_PREFS, entryTime) { out ->
                    out.write(json.encodeToString(prefs).toByteArray(StandardCharsets.UTF_8))
                }
            }

            // 8. Optional sync_config.json (ONLY when includeSecrets && includeSyncConfig)
            val includeSync = options.includeSecrets && options.includeSyncConfig && options.syncConfig != null
            if (includeSync) {
                shaMap[OcbManifest.FILE_SYNC_CONFIG] = writeZipEntry(zos, OcbManifest.FILE_SYNC_CONFIG, entryTime) { out ->
                    out.write(json.encodeToString(options.syncConfig!!).toByteArray(StandardCharsets.UTF_8))
                }
            }

            // 9. Content-addressed media files sorted deterministically
            val mediaIndex = TreeMap<String, OcbMediaEntry>()
            val totalMedia = mediaFilesByEntry.size
            var mediaIdx = 0
            for ((entryName, pair) in mediaFilesByEntry) {
                mediaIdx++
                onProgress(OcbProgress("正在打包附件与头像…", mediaIdx, totalMedia))
                val (file, meta) = pair
                val digestHex = writeZipEntry(zos, entryName, entryTime) { out ->
                    file.inputStream().buffered().use { input -> input.copyTo(out) }
                }
                val verifiedMeta = meta.copy(sha256 = digestHex)
                mediaIndex[entryName] = verifiedMeta
                shaMap[entryName] = digestHex
                if (entryName.startsWith("attachments/")) attachmentCount++ else if (entryName.startsWith("avatars/")) avatarCount++
            }

            // 10. manifest.json written LAST
            val manifest = OcbManifest(
                appVersion = options.appVersion,
                dbSchemaVersion = 8,
                createdAtMs = options.createdAtMs,
                includeSecrets = options.includeSecrets,
                includeWireTraces = options.includeWireTraces,
                includeAttachments = options.includeAttachments,
                includeAvatars = options.includeAvatars,
                includeSyncConfig = includeSync,
                encrypted = encrypt,
                counts = OcbCounts(
                    promptModules = moduleCount,
                    providers = providerCount,
                    models = modelCount,
                    assistants = assistantCount,
                    conversations = convCount,
                    messageNodes = nodeCount,
                    messageVariants = variantCount,
                    attachments = attachmentCount,
                    avatars = avatarCount
                ),
                sha256 = shaMap,
                mediaIndex = mediaIndex
            )
            writeZipEntry(zos, OcbManifest.FILE_MANIFEST, entryTime) { out ->
                out.write(json.encodeToString(manifest).toByteArray(StandardCharsets.UTF_8))
            }
            onProgress(OcbProgress("备份导出完成", 1, 1))
            return manifest
        }
    }
}
