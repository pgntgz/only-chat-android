package dev.onlychat.app

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import dev.onlychat.app.data.backup.Argon2Params
import dev.onlychat.app.data.backup.OcbBackupExporter
import dev.onlychat.app.data.backup.OcbBackupImporter
import dev.onlychat.app.data.backup.OcbConflictStrategy
import dev.onlychat.app.data.backup.OcbExportOptions
import dev.onlychat.app.data.backup.OcbManifest
import dev.onlychat.app.data.backup.OcbPrefsRecord
import dev.onlychat.app.data.backup.OcbSyncConfigRecord
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class OcbBackupRoundTripTest {

    private val fastArgon2 = Argon2Params(memKiB = 4096, iterations = 1, parallelism = 1)

    private fun createV7Schema(conn: androidx.sqlite.SQLiteConnection) {
        conn.execSQL(
            """
            CREATE TABLE `prompt_modules` (
                `id` TEXT NOT NULL PRIMARY KEY,
                `name` TEXT NOT NULL,
                `content` TEXT NOT NULL,
                `description` TEXT NOT NULL,
                `sortOrder` INTEGER NOT NULL,
                `createdAt` INTEGER NOT NULL,
                `updatedAt` INTEGER NOT NULL
            )
            """.trimIndent()
        )
        conn.execSQL(
            """
            CREATE TABLE `assistants` (
                `id` TEXT NOT NULL PRIMARY KEY,
                `name` TEXT NOT NULL,
                `description` TEXT NOT NULL,
                `corePrompt` TEXT NOT NULL,
                `moduleIdsJson` TEXT NOT NULL,
                `defaultProviderId` TEXT,
                `defaultModelId` TEXT,
                `defaultPolicyJson` TEXT NOT NULL,
                `avatarPath` TEXT,
                `isDefault` INTEGER NOT NULL,
                `sourceApp` TEXT,
                `externalId` TEXT,
                `sortOrder` INTEGER NOT NULL,
                `createdAt` INTEGER NOT NULL,
                `updatedAt` INTEGER NOT NULL
            )
            """.trimIndent()
        )
        conn.execSQL(
            """
            CREATE TABLE `providers` (
                `id` TEXT NOT NULL PRIMARY KEY,
                `name` TEXT NOT NULL,
                `type` TEXT NOT NULL,
                `baseUrl` TEXT NOT NULL,
                `apiKey` TEXT NOT NULL,
                `defaultPolicyJson` TEXT NOT NULL,
                `enabled` INTEGER NOT NULL,
                `sortOrder` INTEGER NOT NULL,
                `updatedAt` INTEGER NOT NULL
            )
            """.trimIndent()
        )
        conn.execSQL(
            """
            CREATE TABLE `model_presets` (
                `id` TEXT NOT NULL PRIMARY KEY,
                `providerId` TEXT NOT NULL,
                `baseModelId` TEXT NOT NULL,
                `displayName` TEXT NOT NULL,
                `defaultPolicyJson` TEXT NOT NULL,
                `contextLength` INTEGER,
                `isFavorite` INTEGER NOT NULL,
                `updatedAt` INTEGER NOT NULL
            )
            """.trimIndent()
        )
        conn.execSQL(
            "CREATE UNIQUE INDEX `index_model_presets_providerId_baseModelId` ON `model_presets` (`providerId`, `baseModelId`)"
        )
        conn.execSQL(
            """
            CREATE TABLE `conversations` (
                `id` TEXT NOT NULL PRIMARY KEY,
                `title` TEXT NOT NULL,
                `assistantId` TEXT NOT NULL,
                `systemPrompt` TEXT NOT NULL,
                `promptOverrideJson` TEXT NOT NULL DEFAULT '{}',
                `isResearchMode` INTEGER NOT NULL DEFAULT 0,
                `activeProviderId` TEXT,
                `activeModelId` TEXT,
                `policyOverrideJson` TEXT NOT NULL,
                `preview` TEXT NOT NULL,
                `isPinned` INTEGER NOT NULL,
                `sourceApp` TEXT,
                `externalId` TEXT,
                `contentHash` TEXT,
                `createdAt` INTEGER NOT NULL,
                `updatedAt` INTEGER NOT NULL
            )
            """.trimIndent()
        )
        conn.execSQL(
            """
            CREATE TABLE `message_nodes` (
                `id` TEXT NOT NULL PRIMARY KEY,
                `conversationId` TEXT NOT NULL,
                `nodeIndex` INTEGER NOT NULL,
                `selectedVariantIndex` INTEGER NOT NULL,
                `isBookmarked` INTEGER NOT NULL,
                `createdAt` INTEGER NOT NULL
            )
            """.trimIndent()
        )
        conn.execSQL(
            """
            CREATE TABLE `message_variants` (
                `id` TEXT NOT NULL PRIMARY KEY,
                `nodeId` TEXT NOT NULL,
                `conversationId` TEXT NOT NULL,
                `variantIndex` INTEGER NOT NULL,
                `role` TEXT NOT NULL,
                `partsJson` TEXT NOT NULL,
                `plainText` TEXT NOT NULL,
                `status` TEXT NOT NULL,
                `modelSnapshotJson` TEXT,
                `usageJson` TEXT,
                `wireTraceJson` TEXT,
                `isContextCheckpoint` INTEGER NOT NULL,
                `createdAt` INTEGER NOT NULL,
                `finishedAt` INTEGER
            )
            """.trimIndent()
        )
        conn.execSQL(
            """
            CREATE TABLE `sync_tombstones` (
                `entityType` TEXT NOT NULL,
                `entityId` TEXT NOT NULL,
                `deletedAt` INTEGER NOT NULL,
                PRIMARY KEY(`entityType`, `entityId`)
            )
            """.trimIndent()
        )
    }

    private fun seedRichDatabase(conn: androidx.sqlite.SQLiteConnection, srcFilesDir: File) {
        val attachDir = File(srcFilesDir, "attachments").apply { mkdirs() }
        val avatarDir = File(srcFilesDir, "avatars").apply { mkdirs() }
        val imgFile = File(attachDir, "sample.png").apply { writeBytes(byteArrayOf(1, 2, 3, 4, 5, 6, 7)) }
        val avFile = File(avatarDir, "avatar.jpg").apply { writeBytes(byteArrayOf(9, 8, 7, 6)) }

        conn.execSQL("INSERT INTO `prompt_modules` VALUES ('pm1', '中文', '仅用中文', '', 0, 100, 200)")
        conn.execSQL("INSERT INTO `providers` VALUES ('p1', 'OpenRouter', 'OPENROUTER', 'https://openrouter.ai/api/v1', 'sk-or-live-1234567890', '{\"customHeaders\":{\"X-Secret-Header\":\"topsecret9999\"}}', 1, 0, 500)")
        conn.execSQL("INSERT INTO `model_presets` VALUES ('m1', 'p1', 'anthropic/claude-opus-5.5', 'Claude Opus', '{}', 200000, 1, 500)")
        val insAsst = conn.prepare("INSERT INTO `assistants` VALUES ('a1', 'Tester', '', 'Prompt', '[\"pm1\"]', 'p1', 'm1', '{}', ?, 1, NULL, NULL, 0, 100, 500)")
        insAsst.bindText(1, avFile.absolutePath); insAsst.step(); insAsst.close()
        conn.execSQL("INSERT INTO `conversations` VALUES ('c1', '测试对话', 'a1', '', '{}', 0, 'p1', 'm1', '{}', 'hello', 1, NULL, NULL, 'hash1', 1000, 2000)")
        conn.execSQL("INSERT INTO `message_nodes` VALUES ('n1', 'c1', 0, 1, 1, 1000)")

        val userParts = """[{"type":"attachment","uriPath":"${imgFile.absolutePath.replace("\\", "\\\\")}","displayName":"sample.png","mimeType":"image/png","sizeBytes":7,"isImage":true},{"type":"text","text":"看看图"}]"""
        val dirtyTrace = """{"url":"https://api.example.com/v1?api_key=sk-url-secret-123456","method":"POST","requestHeaders":{"Authorization":"Bearer sk-dirty-trace-999999","Accept":"text/event-stream"},"requestBody":"{}"}"""
        val insV0 = conn.prepare("INSERT INTO `message_variants` VALUES ('v0', 'n1', 'c1', 0, 'user', ?, '看看图', 'success', NULL, NULL, NULL, 0, 1000, 1000)")
        insV0.bindText(1, userParts); insV0.step(); insV0.close()
        val insV1 = conn.prepare("INSERT INTO `message_variants` VALUES ('v1', 'n1', 'c1', 1, 'assistant', '[{\"type\":\"reasoning\",\"text\":\"think\",\"metadataJson\":\"{\\\"thoughtSignature\\\":\\\"sig1\\\"}\"},{\"type\":\"text\",\"text\":\"答案\"}]', '答案', 'success', '{}', '{}', ?, 1, 1100, 1500)")
        insV1.bindText(1, dirtyTrace); insV1.step(); insV1.close()
    }

    @Test
    fun encryptedRoundTripPreservesAllDataRedactsWireTracesAndRemapsMedia() = runTest {
        val srcDir = Files.createTempDirectory("ocb_src_").toFile()
        val dstDir = Files.createTempDirectory("ocb_dst_").toFile()
        val stagingRoot = Files.createTempDirectory("ocb_stage_").toFile()
        val driver = BundledSQLiteDriver()
        val srcConn = driver.open(":memory:")
        val dstConn = driver.open(":memory:")
        try {
            createV7Schema(srcConn)
            createV7Schema(dstConn)
            seedRichDatabase(srcConn, srcDir)

            // 1. Export encrypted WITH secrets + wireTraces + syncConfig
            val encOut = ByteArrayOutputStream()
            val manifest = OcbBackupExporter.exportFromConnection(
                connection = srcConn,
                output = encOut,
                options = OcbExportOptions(
                    includeSecrets = true,
                    includeWireTraces = true,
                    includeAttachments = true,
                    includeAvatars = true,
                    includeSyncConfig = true,
                    encrypted = true,
                    passphrase = "my-strong-backup-password".toCharArray(),
                    argon2Params = fastArgon2,
                    createdAtMs = 1_797_848_000_000L,
                    prefs = OcbPrefsRecord(themeMode = "DARK", pureBlack = true),
                    syncConfig = OcbSyncConfigRecord(backendType = "WEBDAV", endpointUrl = "https://dav.example.com")
                )
            )
            assertTrue(manifest.encrypted)
            assertEquals(1, manifest.counts.conversations)
            assertEquals(1, manifest.counts.messageNodes)
            assertEquals(2, manifest.counts.messageVariants)
            assertEquals(1, manifest.counts.attachments)
            assertEquals(1, manifest.counts.avatars)
            assertTrue(manifest.includeSyncConfig)

            // 2. Stage & verify
            val staged = OcbBackupImporter.stageAndVerify(
                input = ByteArrayInputStream(encOut.toByteArray()),
                stagingRoot = stagingRoot,
                passphrase = "my-strong-backup-password".toCharArray()
            )
            val scan = OcbBackupImporter.dryRunScanConnection(dstConn, staged)
            assertEquals(1, scan.newConversations)
            assertEquals(0, scan.totalConflicts)
            assertEquals(0, scan.missingMediaCount)

            assertEquals("DARK", OcbBackupImporter.readPrefs(staged)?.themeMode)
            assertEquals("https://dav.example.com", OcbBackupImporter.readSyncConfig(staged)?.endpointUrl)

            // 3. Commit into fresh dstConn
            val summary = OcbBackupImporter.commitImportOnConnection(
                connection = dstConn,
                staged = staged,
                strategy = OcbConflictStrategy.SKIP_EXISTING,
                filesDir = dstDir
            )
            assertEquals(1, summary.conversationsImported)
            assertEquals(1, summary.nodesImported)
            assertEquals(2, summary.variantsImported)
            assertEquals(2, summary.mediaCopied)
            assertTrue(summary.syncConfigFound)
            assertFalse("Staging dir must be cleaned up", staged.stagingDir.exists())

            // Verify double-insurance wireTrace redaction even when includeSecrets=true
            val tStmt = dstConn.prepare("SELECT `wireTraceJson`, `isContextCheckpoint` FROM `message_variants` WHERE `id` = 'v1'")
            assertTrue(tStmt.step())
            val trace = tStmt.getText(0)
            assertFalse(trace.contains("sk-dirty-trace-999999"))
            assertFalse(trace.contains("sk-url-secret-123456"))
            assertEquals(1L, tStmt.getLong(1))
            tStmt.close()

            // Verify attachment path remapped into dstDir/attachments/<sha>.png
            val pStmt = dstConn.prepare("SELECT `partsJson` FROM `message_variants` WHERE `id` = 'v0'")
            assertTrue(pStmt.step())
            assertTrue(pStmt.getText(0).contains(dstDir.absolutePath))
            pStmt.close()

            // Verify API key preserved when includeSecrets=true
            val kStmt = dstConn.prepare("SELECT `apiKey` FROM `providers` WHERE `id` = 'p1'")
            assertTrue(kStmt.step())
            assertEquals("sk-or-live-1234567890", kStmt.getText(0))
            kStmt.close()
        } finally {
            srcConn.close()
            dstConn.close()
            srcDir.deleteRecursively()
            dstDir.deleteRecursively()
            stagingRoot.deleteRecursively()
        }
    }

    @Test
    fun deterministicPlaintextExportMatchesByteForByteAndStripsSecretsByDefault() = runTest {
        val srcDir = Files.createTempDirectory("ocb_det_").toFile()
        val driver = BundledSQLiteDriver()
        val conn = driver.open(":memory:")
        try {
            createV7Schema(conn)
            seedRichDatabase(conn, srcDir)

            val opts = OcbExportOptions(
                includeSecrets = false,
                includeWireTraces = false,
                encrypted = false,
                createdAtMs = 1_797_848_000_000L
            )
            val b1 = ByteArrayOutputStream().also { OcbBackupExporter.exportFromConnection(conn, it, opts) }.toByteArray()
            val b2 = ByteArrayOutputStream().also { OcbBackupExporter.exportFromConnection(conn, it, opts) }.toByteArray()
            assertEquals(b1.size, b2.size)
            assertTrue("Deterministic export must match byte-for-byte", b1.contentEquals(b2))

            // Verify secrets & wireTraces stripped
            val stagingRoot = Files.createTempDirectory("ocb_det_stage_").toFile()
            val staged = OcbBackupImporter.stageAndVerify(ByteArrayInputStream(b1), stagingRoot, null)
            val provLine = File(staged.stagingDir, OcbManifest.FILE_PROVIDERS).readText()
            assertFalse(provLine.contains("sk-or-live-1234567890"))
            assertFalse(provLine.contains("topsecret9999"))
            val msgLine = File(staged.stagingDir, OcbManifest.FILE_MESSAGES).readText()
            assertFalse(msgLine.contains("sk-dirty-trace-999999"))
            assertFalse(File(staged.stagingDir, OcbManifest.FILE_SYNC_CONFIG).exists())
            staged.cleanup()
            stagingRoot.deleteRecursively()
        } finally {
            conn.close()
            srcDir.deleteRecursively()
        }
    }

    @Test
    fun rejectsZipSlipAndSha256TamperAndRollsBackOnMidTxFailure() = runTest {
        val stagingRoot = Files.createTempDirectory("ocb_sec_stage_").toFile()
        try {
            // 1. Zip Slip rejection
            val slipBytes = ByteArrayOutputStream().apply {
                ZipOutputStream(this).use { zos ->
                    zos.putNextEntry(ZipEntry("../../evil.txt"))
                    zos.write("pwn".toByteArray())
                    zos.closeEntry()
                }
            }.toByteArray()
            try {
                OcbBackupImporter.stageAndVerify(ByteArrayInputStream(slipBytes), stagingRoot, null)
                fail("Expected SecurityException for Zip Slip")
            } catch (_: SecurityException) {
                // expected
            }

            // 2. SHA-256 tamper rejection
            val driver = BundledSQLiteDriver()
            val srcConn = driver.open(":memory:")
            val dstConn = driver.open(":memory:")
            val srcDir = Files.createTempDirectory("ocb_rb_src_").toFile()
            val dstDir = Files.createTempDirectory("ocb_rb_dst_").toFile()
            try {
                createV7Schema(srcConn)
                createV7Schema(dstConn)
                seedRichDatabase(srcConn, srcDir)

                val validZip = ByteArrayOutputStream().also {
                    OcbBackupExporter.exportFromConnection(srcConn, it, OcbExportOptions(createdAtMs = 1_797_848_000_000L))
                }.toByteArray()

                // Test single-transaction rollback on fault injection
                val stagedForRollback = OcbBackupImporter.stageAndVerify(ByteArrayInputStream(validZip), stagingRoot, null)
                try {
                    OcbBackupImporter.commitImportOnConnection(
                        connection = dstConn,
                        staged = stagedForRollback,
                        strategy = OcbConflictStrategy.SKIP_EXISTING,
                        filesDir = dstDir,
                        faultInjectAfterNodes = 0
                    )
                    fail("Expected injected fault")
                } catch (_: IllegalStateException) {
                    // expected
                }
                // Entire DB must be untouched (0 conversations, 0 providers, 0 models)
                val cntStmt = dstConn.prepare("SELECT COUNT(*) FROM `conversations`")
                cntStmt.step(); assertEquals(0L, cntStmt.getLong(0)); cntStmt.close()
                val provCnt = dstConn.prepare("SELECT COUNT(*) FROM `providers`")
                provCnt.step(); assertEquals(0L, provCnt.getLong(0)); provCnt.close()

                // Tamper one byte in conversations.jsonl inside zip
                val badZip = ByteArrayOutputStream().apply {
                    val zin = java.util.zip.ZipInputStream(ByteArrayInputStream(validZip))
                    ZipOutputStream(this).use { zos ->
                        while (true) {
                            val e = zin.nextEntry ?: break
                            val data = zin.readBytes()
                            zos.putNextEntry(ZipEntry(e.name))
                            if (e.name == OcbManifest.FILE_CONVERSATIONS) {
                                zos.write(data + " ".toByteArray())
                            } else {
                                zos.write(data)
                            }
                            zos.closeEntry()
                            zin.closeEntry()
                        }
                    }
                }.toByteArray()
                try {
                    OcbBackupImporter.stageAndVerify(ByteArrayInputStream(badZip), stagingRoot, null)
                    fail("Expected SHA-256 mismatch error")
                } catch (e: IllegalStateException) {
                    assertTrue(e.message.orEmpty().contains("SHA-256"))
                }
            } finally {
                srcConn.close()
                dstConn.close()
                srcDir.deleteRecursively()
                dstDir.deleteRecursively()
            }
        } finally {
            stagingRoot.deleteRecursively()
        }
    }

    @Test
    fun allFourConflictStrategiesBehaveCorrectly() = runTest {
        val srcDir = Files.createTempDirectory("ocb_cs_src_").toFile()
        val dstDir = Files.createTempDirectory("ocb_cs_dst_").toFile()
        val stagingRoot = Files.createTempDirectory("ocb_cs_stage_").toFile()
        val driver = BundledSQLiteDriver()
        val srcConn = driver.open(":memory:")
        try {
            createV7Schema(srcConn)
            seedRichDatabase(srcConn, srcDir)
            val zipBytes = ByteArrayOutputStream().also {
                OcbBackupExporter.exportFromConnection(srcConn, it, OcbExportOptions(createdAtMs = 1_797_848_000_000L))
            }.toByteArray()

            // Helper to build dst db with older (updatedAt=1000) or newer (updatedAt=9000) conversation c1
            suspend fun testStrategy(strategy: OcbConflictStrategy, localUpdatedAt: Long): List<String> {
                val dst = driver.open(":memory:")
                return try {
                    createV7Schema(dst)
                    dst.execSQL("INSERT INTO `conversations` VALUES ('c1', '本地标题', 'a1', '', '{}', 0, 'p1', 'm1', '{}', 'local', 0, NULL, NULL, NULL, 500, $localUpdatedAt)")
                    val staged = OcbBackupImporter.stageAndVerify(ByteArrayInputStream(zipBytes), stagingRoot, null)
                    OcbBackupImporter.commitImportOnConnection(dst, staged, strategy, dstDir)
                    val stmt = dst.prepare("SELECT `title` FROM `conversations` ORDER BY `id` ASC")
                    try {
                        buildList { while (stmt.step()) add(stmt.getText(0)) }
                    } finally {
                        stmt.close()
                    }
                } finally {
                    dst.close()
                }
            }

            assertEquals(listOf("本地标题"), testStrategy(OcbConflictStrategy.SKIP_EXISTING, 1000))
            assertEquals(listOf("测试对话"), testStrategy(OcbConflictStrategy.KEEP_NEWER, 1000))
            assertEquals(listOf("本地标题"), testStrategy(OcbConflictStrategy.KEEP_NEWER, 9000))
            assertEquals(listOf("测试对话"), testStrategy(OcbConflictStrategy.OVERWRITE_LOCAL, 9000))
            val copies = testStrategy(OcbConflictStrategy.IMPORT_AS_COPY, 9000)
            assertEquals(2, copies.size)
            assertTrue(copies.contains("本地标题"))
            assertTrue(copies.any { it.contains("（导入副本）") })
        } finally {
            srcConn.close()
            srcDir.deleteRecursively()
            dstDir.deleteRecursively()
            stagingRoot.deleteRecursively()
        }
    }
}
