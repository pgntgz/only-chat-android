package dev.onlychat.app

import dev.onlychat.app.data.importer.RikkaHubImporter
import dev.onlychat.app.data.model.MessagePart
import dev.onlychat.app.data.model.MessageRole
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RikkaHubImporterTest {

    @Test
    fun parseNodeMessages_preservesMultipleVariantsAndReasoningMetadata() {
        val raw = """
            [
              {
                "role": "assistant",
                "createdAt": 1700000000000,
                "finishedAt": 1700000002000,
                "generationTimeMs": 2000,
                "isContextCheckpoint": true,
                "modelId": "anthropic/claude-sonnet-4",
                "modelSnapshot": {"modelId": "anthropic/claude-sonnet-4", "displayName": "OpenRouter"},
                "usage": {"promptTokens": 100, "completionTokens": 50, "totalTokens": 150},
                "parts": [
                  {
                    "type": "reasoning",
                    "reasoning": "先分析一下",
                    "metadata": {"openrouter_reasoning_details": [{"id":"rd1"}], "thoughtSignature": "sig-123"}
                  },
                  {
                    "type": "text",
                    "text": "最终回答 V1"
                  }
                ]
              },
              {
                "role": "assistant",
                "createdAt": 1700000005000,
                "parts": [
                  {"type": "text", "text": "最终回答 V2"}
                ]
              },
              {
                "role": "assistant",
                "createdAt": 1700000008000,
                "parts": [
                  {"type": "text", "text": "最终回答 V3"}
                ]
              }
            ]
        """.trimIndent()

        val variants = RikkaHubImporter.parseRikkaHubNodeMessages(raw)
        assertEquals(3, variants.size)
        assertEquals(MessageRole.ASSISTANT, variants[0].role)
        assertTrue(variants[0].isContextCheckpoint)
        assertEquals("最终回答 V1", variants[0].plainText)
        assertEquals("最终回答 V2", variants[1].plainText)
        assertEquals("最终回答 V3", variants[2].plainText)

        val reasoning = variants[0].parts.filterIsInstance<MessagePart.Reasoning>().first()
        assertEquals("先分析一下", reasoning.text)
        assertTrue(reasoning.metadataJson!!.contains("openrouter_reasoning_details"))
        assertTrue(reasoning.metadataJson!!.contains("thoughtSignature"))
        assertTrue(variants[0].usageJson!!.contains("150"))
        assertTrue(variants[0].modelSnapshotJson!!.contains("claude-sonnet-4"))
    }

    @Test
    fun parseSettingsAssistants_extractsPromptAndExternalId() {
        val settings = """
            {
              "assistants": [
                {"id": "rh-1", "name": "写作助手", "systemPrompt": "保持清晰专业"}
              ]
            }
        """.trimIndent()
        val parsed = RikkaHubImporter.parseSettingsAssistants(settings)
        assertEquals(1, parsed.size)
        assertEquals("rh-1", parsed[0].externalId)
        assertEquals("写作助手", parsed[0].name)
        assertEquals("保持清晰专业", parsed[0].corePrompt)
    }

    @Test
    fun parseSettingsProviders_filtersConfiguredOnlyAndMapsTypes() {
        val settings = """
            {
              "providers": [
                {
                  "id": "p1",
                  "name": "OpenRouter",
                  "type": "openai",
                  "baseUrl": "https://openrouter.ai/api/v1",
                  "apiKey": "sk-or-123",
                  "enabled": true,
                  "models": [{"modelId": "google/gemini-3.6-flash", "displayName": "Gemini 3.6 Flash"}]
                },
                {
                  "id": "p2",
                  "name": "Empty Template",
                  "type": "openai",
                  "baseUrl": "https://example.com/v1",
                  "apiKey": "",
                  "enabled": false,
                  "models": []
                }
              ]
            }
        """.trimIndent()
        val providers = RikkaHubImporter.parseSettingsProviders(settings)
        assertEquals(1, providers.size)
        assertEquals("sk-or-123", providers[0].apiKey)
        assertEquals(1, providers[0].models.size)
    }
}
