package dev.onlychat.app

import androidx.sqlite.SQLiteException
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import dev.onlychat.app.data.db.DatabaseMaintenanceCoordinator
import dev.onlychat.app.data.db.OnlyChatDatabase
import dev.onlychat.app.data.model.ModelIdGenerator
import dev.onlychat.app.data.model.PolicyMerger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.nio.charset.StandardCharsets

class DatabaseMigrationV6ToV7Test {

    private fun createV6Schema(conn: androidx.sqlite.SQLiteConnection) {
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
                `sortOrder` INTEGER NOT NULL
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
                `isFavorite` INTEGER NOT NULL
            )
            """.trimIndent()
        )
        conn.execSQL("CREATE INDEX `index_model_presets_providerId` ON `model_presets` (`providerId`)")
        conn.execSQL(
            """
            CREATE TABLE `assistants` (
                `id` TEXT NOT NULL PRIMARY KEY,
                `name` TEXT NOT NULL,
                `defaultProviderId` TEXT,
                `defaultModelId` TEXT
            )
            """.trimIndent()
        )
        conn.execSQL(
            """
            CREATE TABLE `conversations` (
                `id` TEXT NOT NULL PRIMARY KEY,
                `title` TEXT NOT NULL,
                `activeProviderId` TEXT,
                `activeModelId` TEXT
            )
            """.trimIndent()
        )
        conn.execSQL(
            """
            CREATE TABLE `message_variants` (
                `id` TEXT NOT NULL PRIMARY KEY,
                `nodeId` TEXT NOT NULL,
                `conversationId` TEXT NOT NULL,
                `plainText` TEXT NOT NULL,
                `wireTraceJson` TEXT
            )
            """.trimIndent()
        )
    }

    @Test
    fun migration6To7RedactsWireTracesDeduplicatesModelsAndAddsSyncColumns() {
        val driver = BundledSQLiteDriver()
        val conn = driver.open(":memory:")
        try {
            createV6Schema(conn)

            conn.execSQL(
                "INSERT INTO `providers` VALUES ('p-or', 'OpenRouter', 'OPENROUTER', 'https://openrouter.ai/api/v1', 'sk-live', '{}', 1, 0)"
            )
            // 3 duplicate rows for the same (providerId, baseModelId): m-fav should win survivor
            conn.execSQL(
                "INSERT INTO `model_presets` VALUES ('m-a-plain', 'p-or', 'anthropic/claude-opus-5.5', 'Claude Old', '{}', 200000, 0)"
            )
            conn.execSQL(
                "INSERT INTO `model_presets` VALUES ('m-b-policy', 'p-or', 'anthropic/claude-opus-5.5', 'Claude Policy', '{\"temperature\":0.5}', 200000, 0)"
            )
            conn.execSQL(
                "INSERT INTO `model_presets` VALUES ('m-c-fav', 'p-or', 'anthropic/claude-opus-5.5', 'Claude Fav', '{}', 200000, 1)"
            )
            // Same baseModelId under a different provider must NOT be deduplicated
            conn.execSQL(
                "INSERT INTO `model_presets` VALUES ('m-ng', 'p-ng', 'anthropic/claude-opus-5.5', 'Claude NG', '{}', 200000, 0)"
            )
            // References pointing to losers
            conn.execSQL("INSERT INTO `conversations` VALUES ('c1', 'Chat', 'p-or', 'm-a-plain')")
            conn.execSQL("INSERT INTO `assistants` VALUES ('a1', 'Role', 'p-or', 'm-b-policy')")

            val dirtyTrace = """{"url":"https://generativelanguage.googleapis.com/v1beta/models/g:stream?key=AIzaUrlKey123456","method":"POST","requestHeaders":{"Authorization":"Bearer sk-secret-1234567890","x-goog-api-key":"AIzaTestKey999999","X-Custom-Token":"tok-abcdef123456","Content-Type":"application/json"},"requestBody":"{}"}"""
            val insTrace = conn.prepare("INSERT INTO `message_variants` VALUES ('v1', 'n1', 'c1', 'hi', ?)")
            try {
                insTrace.bindText(1, dirtyTrace)
                insTrace.step()
            } finally {
                insTrace.close()
            }

            OnlyChatDatabase.MIGRATION_6_7.migrate(conn)

            // 1. Assert wireTraceJson redacted
            val traceCheck = conn.prepare("SELECT `wireTraceJson` FROM `message_variants` WHERE `id` = 'v1'")
            try {
                assertTrue(traceCheck.step())
                val scrubbed = traceCheck.getText(0)
                assertFalse("Bearer secret must be redacted: $scrubbed", scrubbed.contains("sk-secret-1234567890"))
                assertFalse("x-goog-api-key must be redacted: $scrubbed", scrubbed.contains("AIzaTestKey999999"))
                assertFalse("X-Custom-Token must be redacted: $scrubbed", scrubbed.contains("tok-abcdef123456"))
                assertFalse("URL query key must be redacted: $scrubbed", scrubbed.contains("AIzaUrlKey123456"))
                assertTrue("Content-Type header should be preserved", scrubbed.contains("application/json"))
                assertTrue("Bearer prefix should be preserved", scrubbed.contains("Bearer "))
            } finally {
                traceCheck.close()
            }

            // 2. Assert only favorite survivor remains for (p-or, anthropic/claude-opus-5.5), plus p-ng kept
            val modelsCheck = conn.prepare("SELECT `id`, `providerId`, `updatedAt` FROM `model_presets` ORDER BY `id`")
            val survivors = mutableListOf<Triple<String, String, Long>>()
            try {
                while (modelsCheck.step()) {
                    survivors += Triple(modelsCheck.getText(0), modelsCheck.getText(1), modelsCheck.getLong(2))
                }
            } finally {
                modelsCheck.close()
            }
            assertEquals(2, survivors.size)
            assertEquals("m-c-fav", survivors[0].first)
            assertTrue("model_presets.updatedAt must be backfilled", survivors[0].third > 0L)
            assertEquals("m-ng", survivors[1].first)

            // 3. Assert references remapped to survivor
            val convCheck = conn.prepare("SELECT `activeModelId` FROM `conversations` WHERE `id` = 'c1'")
            try {
                assertTrue(convCheck.step())
                assertEquals("m-c-fav", convCheck.getText(0))
            } finally {
                convCheck.close()
            }
            val asstCheck = conn.prepare("SELECT `defaultModelId` FROM `assistants` WHERE `id` = 'a1'")
            try {
                assertTrue(asstCheck.step())
                assertEquals("m-c-fav", asstCheck.getText(0))
            } finally {
                asstCheck.close()
            }

            // 4. Assert UNIQUE(providerId, baseModelId) blocks duplicates
            var threw = false
            try {
                conn.execSQL(
                    "INSERT INTO `model_presets` VALUES ('m-dup', 'p-or', 'anthropic/claude-opus-5.5', 'Dup', '{}', 200000, 0, 1)"
                )
            } catch (_: SQLiteException) {
                threw = true
            }
            assertTrue("UNIQUE index must reject duplicate (providerId, baseModelId)", threw)

            // 5. Assert providers.updatedAt backfilled and sync_tombstones works
            val provCheck = conn.prepare("SELECT `updatedAt` FROM `providers` WHERE `id` = 'p-or'")
            try {
                assertTrue(provCheck.step())
                assertTrue(provCheck.getLong(0) > 0L)
            } finally {
                provCheck.close()
            }
            conn.execSQL("INSERT INTO `sync_tombstones` (`entityType`, `entityId`, `deletedAt`) VALUES ('conversation', 'c-del', 12345)")
            val tombCheck = conn.prepare("SELECT COUNT(*) FROM `sync_tombstones` WHERE `entityType` = 'conversation' AND `entityId` = 'c-del'")
            try {
                assertTrue(tombCheck.step())
                assertEquals(1L, tombCheck.getLong(0))
            } finally {
                tombCheck.close()
            }
        } finally {
            conn.close()
        }
    }

    @Test
    fun vacuumErasesHistoricalApiKeysFromRawDatabaseBytes() {
        val dbFile = File.createTempFile("onlychat_raw_scan_", ".db")
        val walFile = File(dbFile.path + "-wal")
        val shmFile = File(dbFile.path + "-shm")
        try {
            val driver = BundledSQLiteDriver()
            val conn = driver.open(dbFile.absolutePath)
            val secretBearer = "sk-secret-rawscan-9876543210"
            val secretGemini = "AIzaTestKeyRawScan123456"
            try {
                conn.execSQL("PRAGMA journal_mode=WAL")
                createV6Schema(conn)
                val trace = """{"url":"https://generativelanguage.googleapis.com/v1beta/models/g:stream?key=$secretGemini","method":"POST","requestHeaders":{"Authorization":"Bearer $secretBearer"},"requestBody":"{}"}"""
                val ins = conn.prepare("INSERT INTO `message_variants` VALUES ('v1', 'n1', 'c1', 'hi', ?)")
                try {
                    ins.bindText(1, trace)
                    ins.step()
                } finally {
                    ins.close()
                }
                OnlyChatDatabase.MIGRATION_6_7.migrate(conn)
                DatabaseMaintenanceCoordinator.runVacuumAndCheckpoint(conn)
            } finally {
                conn.close()
            }

            val raw = dbFile.readBytes().toString(StandardCharsets.ISO_8859_1)
            assertFalse("Raw DB bytes must not contain secretBearer after VACUUM", raw.contains(secretBearer))
            assertFalse("Raw DB bytes must not contain secretGemini after VACUUM", raw.contains(secretGemini))
        } finally {
            dbFile.delete()
            walFile.delete()
            shmFile.delete()
        }
    }

    @Test
    fun deterministicModelIdIncludesProviderAndIsStable() {
        val a1 = ModelIdGenerator.deterministicModelId("prov-openrouter", "anthropic/claude-opus-5.5")
        val a2 = ModelIdGenerator.deterministicModelId("prov-openrouter", "anthropic/claude-opus-5.5")
        val b = ModelIdGenerator.deterministicModelId("prov-nanogpt", "anthropic/claude-opus-5.5")
        assertEquals(a1, a2)
        assertNotEquals(a1, b)
        assertTrue(a1.startsWith("mdl-"))
        assertEquals(20, a1.length)
    }

    @Test
    fun redactHeadersAndUrlSecretsHandleEdgeCases() {
        val redacted = PolicyMerger.redactHeaders(
            mapOf(
                "Authorization" to "bearer sk-proj-1234567890abcdef",
                "X-Api-Key" to "secret-value-99999",
                "Set-Cookie" to "session=abc1234567890",
                "X-Provider-Auth" to "token-9988776655",
                "Accept" to "text/event-stream"
            )
        )
        assertFalse(redacted.getValue("Authorization").contains("1234567890"))
        assertTrue(redacted.getValue("Authorization").startsWith("Bearer "))
        assertFalse(redacted.getValue("X-Api-Key").contains("secret-value"))
        assertFalse(redacted.getValue("Set-Cookie").contains("abc1234567890"))
        assertFalse(redacted.getValue("X-Provider-Auth").contains("9988776655"))
        assertEquals("text/event-stream", redacted.getValue("Accept"))

        val cleanUrl = PolicyMerger.redactUrlSecrets("https://example.com/v1/chat?foo=bar&api_key=sk-urlsecret1234&alt=sse")
        assertTrue(cleanUrl.contains("foo=bar"))
        assertTrue(cleanUrl.contains("alt=sse"))
        assertFalse(cleanUrl.contains("sk-urlsecret1234"))
    }
}
