package dev.onlychat.app.data.importer

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.nio.charset.StandardCharsets
import java.util.Base64

data class ParsedTavernCard(
    val name: String,
    val description: String,
    val corePrompt: String,
    val ignoredLorebookCount: Int,
    val isPng: Boolean
)

/**
 * Pure-Kotlin parser for SillyTavern / TavernAI Character Cards (V1, V2, V3) in PNG or JSON format.
 * Intentionally ignores `character_book` (世界书) entries per project anti-goals, only counting them
 * for informational feedback.
 */
object TavernCardParser {

    private val PNG_MAGIC = byteArrayOf(
        0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A
    )

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    fun isPng(bytes: ByteArray): Boolean {
        if (bytes.size < PNG_MAGIC.size) return false
        for (i in PNG_MAGIC.indices) {
            if (bytes[i] != PNG_MAGIC[i]) return false
        }
        return true
    }

    fun parseFromBytes(bytes: ByteArray, fileNameHint: String? = null): Result<ParsedTavernCard> = runCatching {
        val png = isPng(bytes)
        val rawJsonText = if (png) {
            extractJsonFromPng(bytes) ?: error("PNG 图片中未找到角色卡元数据 (ccv3 / chara)")
        } else {
            String(bytes, StandardCharsets.UTF_8).trim().removePrefix("\uFEFF")
        }

        val root = runCatching { json.parseToJsonElement(rawJsonText).jsonObject }
            .getOrElse { error("角色卡 JSON 解析失败：${it.message}") }

        // Support V2/V3 (`root.data`) and V1 (flat `root`)
        val dataObj: JsonObject = (root["data"] as? JsonObject) ?: root

        val fallbackName = fileNameHint
            ?.substringBeforeLast('.')
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: "未命名角色"

        val name = dataObj.str("name").ifBlank { fallbackName }
        val systemPrompt = dataObj.str("system_prompt")
        val charDescription = dataObj.str("description")
        val personality = dataObj.str("personality")
        val scenario = dataObj.str("scenario")
        val postHistory = dataObj.str("post_history_instructions")
        val creatorNotes = dataObj.str("creator_notes")

        val ignoredLorebookCount = (dataObj["character_book"] as? JsonObject)
            ?.get("entries")
            ?.let { el -> runCatching { el.jsonArray.size }.getOrDefault(0) }
            ?: 0

        val promptParts = mutableListOf<String>()
        if (systemPrompt.isNotBlank()) {
            promptParts += systemPrompt
        }
        if (charDescription.isNotBlank()) {
            promptParts += "【角色设定】\n$charDescription"
        }
        if (personality.isNotBlank()) {
            promptParts += "【性格特点】\n$personality"
        }
        if (scenario.isNotBlank()) {
            promptParts += "【背景场景】\n$scenario"
        }
        if (postHistory.isNotBlank()) {
            promptParts += "【补充指令】\n$postHistory"
        }
        val assembledPrompt = promptParts.joinToString("\n\n").trim()

        val shortDesc = creatorNotes
            .lineSequence()
            .map { it.trim() }
            .firstOrNull { it.isNotBlank() }
            ?.take(48)
            .orEmpty()

        ParsedTavernCard(
            name = name,
            description = shortDesc,
            corePrompt = assembledPrompt,
            ignoredLorebookCount = ignoredLorebookCount,
            isPng = png
        )
    }

    private fun extractJsonFromPng(bytes: ByteArray): String? {
        var pos = PNG_MAGIC.size
        var ccv3Payload: String? = null
        var charaPayload: String? = null

        while (pos + 12 <= bytes.size) {
            val length = readIntBE(bytes, pos)
            if (length < 0 || pos + 12 + length > bytes.size) break
            val type = String(bytes, pos + 4, 4, StandardCharsets.US_ASCII)
            val dataStart = pos + 8
            val dataEnd = dataStart + length

            if (type == "tEXt") {
                val nulIdx = indexOfByte(bytes, dataStart, dataEnd, 0)
                if (nulIdx > dataStart) {
                    val key = String(bytes, dataStart, nulIdx - dataStart, StandardCharsets.ISO_8859_1).lowercase()
                    if (key == "ccv3" || key == "chara") {
                        val value = String(bytes, nulIdx + 1, dataEnd - (nulIdx + 1), StandardCharsets.ISO_8859_1).trim()
                        if (key == "ccv3") ccv3Payload = value else if (charaPayload == null) charaPayload = value
                    }
                }
            } else if (type == "iTXt") {
                val nul1 = indexOfByte(bytes, dataStart, dataEnd, 0)
                if (nul1 > dataStart && nul1 + 2 < dataEnd) {
                    val key = String(bytes, dataStart, nul1 - dataStart, StandardCharsets.ISO_8859_1).lowercase()
                    val compressionFlag = bytes[nul1 + 1].toInt() and 0xFF
                    if (compressionFlag == 0 && (key == "ccv3" || key == "chara")) {
                        // Skip compressionFlag(1), compressionMethod(1), languageTag\0, translatedKeyword\0
                        val nul2 = indexOfByte(bytes, nul1 + 3, dataEnd, 0)
                        val nul3 = if (nul2 >= 0) indexOfByte(bytes, nul2 + 1, dataEnd, 0) else -1
                        if (nul3 >= 0 && nul3 + 1 <= dataEnd) {
                            val value = String(bytes, nul3 + 1, dataEnd - (nul3 + 1), StandardCharsets.UTF_8).trim()
                            if (key == "ccv3") ccv3Payload = value else if (charaPayload == null) charaPayload = value
                        }
                    }
                }
            } else if (type == "IEND") {
                break
            }

            pos = dataEnd + 4 // skip CRC
        }

        val chosen = ccv3Payload ?: charaPayload ?: return null
        return decodeBase64OrRawJson(chosen)
    }

    private fun decodeBase64OrRawJson(value: String): String {
        val trimmed = value.trim()
        if (trimmed.startsWith("{")) return trimmed
        val compact = trimmed.replace(Regex("\\s+"), "")
        val decoded = runCatching { Base64.getDecoder().decode(compact) }
            .getOrElse {
                runCatching { Base64.getMimeDecoder().decode(trimmed) }
                    .getOrElse { error("角色卡 Base64 解码失败") }
            }
        return String(decoded, StandardCharsets.UTF_8).trim().removePrefix("\uFEFF")
    }

    private fun readIntBE(bytes: ByteArray, offset: Int): Int {
        return ((bytes[offset].toInt() and 0xFF) shl 24) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 8) or
            (bytes[offset + 3].toInt() and 0xFF)
    }

    private fun indexOfByte(bytes: ByteArray, from: Int, to: Int, target: Byte): Int {
        for (i in from until to) {
            if (bytes[i] == target) return i
        }
        return -1
    }

    private fun JsonObject.str(key: String): String {
        return runCatching { this[key]?.jsonPrimitive?.contentOrNull }.getOrNull().orEmpty().trim()
    }
}
