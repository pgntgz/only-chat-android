package dev.onlychat.app

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import dev.onlychat.app.data.db.OnlyChatDatabase
import dev.onlychat.app.data.search.CjkSearchNormalizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Migration5To6Test {

    @Test
    fun migration5To6DropsZombieFts4AndCreatesWorkingFts5() {
        val driver = BundledSQLiteDriver()
        val conn = driver.open(":memory:")
        try {
            // Simulate v5 schema subset with legacy FTS4 virtual table + data
            conn.execSQL(
                """
                CREATE TABLE `conversations` (
                    `id` TEXT NOT NULL PRIMARY KEY,
                    `title` TEXT NOT NULL,
                    `assistantId` TEXT NOT NULL
                )
                """.trimIndent()
            )
            conn.execSQL(
                """
                CREATE TABLE `message_variants` (
                    `id` TEXT NOT NULL PRIMARY KEY,
                    `nodeId` TEXT NOT NULL,
                    `conversationId` TEXT NOT NULL,
                    `plainText` TEXT NOT NULL
                )
                """.trimIndent()
            )
            conn.execSQL(
                "CREATE VIRTUAL TABLE `message_variants_fts` USING fts4(`plainText`, content=`message_variants`)"
            )
            conn.execSQL(
                "INSERT INTO `conversations` (`id`, `title`, `assistantId`) VALUES ('c1', '测试对话', 'a1')"
            )
            conn.execSQL(
                "INSERT INTO `message_variants` (`id`, `nodeId`, `conversationId`, `plainText`) VALUES ('v1', 'n1', 'c1', 'OpenRouter 路由缓存测试')"
            )

            // Run real MIGRATION_5_6 against SQLiteConnection
            OnlyChatDatabase.MIGRATION_5_6.migrate(conn)

            // Verify legacy zombie FTS4 table is gone
            val oldCheck = conn.prepare("SELECT name FROM sqlite_master WHERE type='table' AND name='message_variants_fts'")
            try {
                assertFalse("Legacy message_variants_fts should be dropped", oldCheck.step())
            } finally {
                oldCheck.close()
            }

            // Verify new standalone FTS5 virtual table exists
            val newCheck = conn.prepare("SELECT name FROM sqlite_master WHERE type='table' AND name='message_search_fts'")
            try {
                assertTrue("New message_search_fts should exist", newCheck.step())
            } finally {
                newCheck.close()
            }

            // Verify original data was untouched
            val convCheck = conn.prepare("SELECT title FROM conversations WHERE id='c1'")
            try {
                assertTrue(convCheck.step())
                assertEquals("测试对话", convCheck.getText(0))
            } finally {
                convCheck.close()
            }

            // Verify FTS5 insert + MATCH + bm25() + snippet() all succeed on BundledSQLiteDriver
            val tokens = CjkSearchNormalizer.normalizeForIndex("OpenRouter 路由缓存测试")
            val ins = conn.prepare(
                "INSERT INTO message_search_fts (variantId, nodeId, conversationId, assistantId, titleTokens, contentTokens) VALUES (?, ?, ?, ?, '', ?)"
            )
            try {
                ins.bindText(1, "v1")
                ins.bindText(2, "n1")
                ins.bindText(3, "c1")
                ins.bindText(4, "a1")
                ins.bindText(5, tokens)
                ins.step()
            } finally {
                ins.close()
            }

            val query = conn.prepare(
                "SELECT variantId, bm25(message_search_fts), snippet(message_search_fts, 5, '[', ']', '…', 6) FROM message_search_fts WHERE message_search_fts MATCH '\"路 由\"'"
            )
            try {
                assertTrue("FTS5 phrase match should hit", query.step())
                assertEquals("v1", query.getText(0))
                assertTrue(query.getText(2).contains("[路 由]"))
            } finally {
                query.close()
            }
        } finally {
            conn.close()
        }
    }
}
