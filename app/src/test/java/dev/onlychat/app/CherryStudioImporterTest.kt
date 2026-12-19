package dev.onlychat.app

import dev.onlychat.app.data.importer.CherryStudioImporter
import dev.onlychat.app.data.importer.InMemoryBlockStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import java.io.File

class CherryStudioImporterTest {

    @Test
    fun scanAndParseDoubleEncodedPersist_detectsOrphansAndConflicts() {
        val innerAssistants = """{"assistants":[{"id":"ast-1","name":"测试助手","prompt":"核心设定","topics":[{"id":"t-1","name":"会话一","createdAt":"2026-01-01T00:00:00Z","updatedAt":"2026-01-02T00:00:00Z"}]}]}"""
        val persistPayload = """{"assistants":${jsonQuote(innerAssistants)}}"""
        val dataJson = """
            {
              "localStorage": {
                "persist:cherry-studio": ${jsonQuote(persistPayload)}
              },
              "indexedDB": {
                "message_blocks": [
                  {"id":"b1","type":"main_text","content":"你好"},
                  {"id":"b2","type":"thinking","content":"思考中"},
                  {"id":"b3","type":"error","content":"失败"}
                ],
                "topics": [
                  {
                    "id": "t-1",
                    "messages": [
                      {"id":"m1","role":"user","blocks":["b1"]},
                      {"id":"m2","role":"assistant","blocks":["b2","b3"]}
                    ]
                  },
                  {
                    "id": "t-orphan",
                    "messages": [
                      {"id":"m3","role":"user","blocks":["b1"]}
                    ]
                  }
                ]
              }
            }
        """.trimIndent()

        val tempFile = File.createTempFile("cs_test_", ".json")
        try {
            tempFile.writeText(dataJson)
            val scan = CherryStudioImporter.scanCherryStudioFile(
                jsonFile = tempFile,
                displayName = "cs.json",
                displaySizeBytes = tempFile.length(),
                existingExternalIds = setOf("t-1")
            )
            assertEquals(1, scan.assistantCount)
            assertEquals(2, scan.conversationCount)
            assertEquals(3, scan.nodeCount)
            assertEquals(1, scan.orphanTopicCount)
            assertEquals(1, scan.conflictCount)

            val store = InMemoryBlockStore()
            var count = 0
            CherryStudioImporter.streamMessageBlocksIntoStore(tempFile, store) { count = it }
            assertEquals(3, count)
            assertNotNull(store.get("b2"))
            assertEquals("thinking", store.get("b2")?.type)
            assertEquals("思考中", store.get("b2")?.content)
            store.close()
        } finally {
            tempFile.delete()
        }
    }

    private fun jsonQuote(value: String): String {
        val escaped = value
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", "\\n")
            .replace("\r", "\\r")
            .replace("\t", "\\t")
        return "\"$escaped\""
    }
}
