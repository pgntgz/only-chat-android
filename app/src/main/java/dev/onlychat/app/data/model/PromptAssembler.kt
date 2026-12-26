package dev.onlychat.app.data.model

import dev.onlychat.app.data.db.AssistantEntity
import dev.onlychat.app.data.db.PromptModuleEntity
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

const val DEFAULT_ASSISTANT_ID = "assistant-default"

/**
 * Per-conversation granular prompt customization layered cleanly over an Assistant.
 * Allows disabling inherited assistant modules, adding conversation-only modules,
 * toggling the assistant core prompt, and appending conversation-specific instructions
 * without overwriting the entire assistant prompt.
 */
@Serializable
data class ConversationPromptOverride(
    val disabledModuleIds: List<String> = emptyList(),
    val addedModuleIds: List<String> = emptyList(),
    val extraPrompt: String = "",
    val disableAssistantCore: Boolean = false
) {
    val isCustomized: Boolean
        get() = disabledModuleIds.isNotEmpty() ||
            addedModuleIds.isNotEmpty() ||
            extraPrompt.isNotBlank() ||
            disableAssistantCore

    fun summaryBadge(): String? {
        if (!isCustomized) return null
        val parts = mutableListOf<String>()
        if (addedModuleIds.isNotEmpty()) parts += "+${addedModuleIds.size}"
        if (disabledModuleIds.isNotEmpty()) parts += "-${disabledModuleIds.size}"
        if (disableAssistantCore) parts += "无核心"
        if (extraPrompt.isNotBlank()) parts += "补充"
        return parts.joinToString(" ")
    }

    companion object {
        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false; isLenient = true }

        fun decode(raw: String?): ConversationPromptOverride {
            if (raw.isNullOrBlank() || raw.trim() == "{}") return ConversationPromptOverride()
            return runCatching { json.decodeFromString<ConversationPromptOverride>(raw) }
                .getOrDefault(ConversationPromptOverride())
        }

        fun encode(override: ConversationPromptOverride): String {
            if (!override.isCustomized) return "{}"
            return json.encodeToString(override)
        }
    }
}

object PromptAssembler {
    fun assemble(
        corePrompt: String,
        orderedModules: List<PromptModuleEntity>
    ): String {
        val parts = mutableListOf<String>()
        val core = corePrompt.trim()
        if (core.isNotEmpty()) {
            parts.add(core)
        }
        for (module in orderedModules) {
            val content = module.content.trim()
            if (content.isNotEmpty()) {
                parts.add(content)
            }
        }
        return parts.joinToString("\n\n")
    }

    fun resolveEffectivePrompt(
        conversationOverride: String,
        assistant: AssistantEntity?,
        moduleMap: Map<String, PromptModuleEntity>,
        moduleIds: List<String>,
        promptOverride: ConversationPromptOverride = ConversationPromptOverride()
    ): String {
        val legacyTrimmed = conversationOverride.trim()
        // Backward compatibility: if legacy raw full-override systemPrompt is set and no structured override is active
        if (legacyTrimmed.isNotEmpty() && !promptOverride.isCustomized) {
            return legacyTrimmed
        }

        val parts = mutableListOf<String>()
        if (legacyTrimmed.isNotEmpty()) {
            parts.add(legacyTrimmed)
        } else if (assistant != null && !promptOverride.disableAssistantCore) {
            val core = assistant.corePrompt.trim()
            if (core.isNotEmpty()) parts.add(core)
        }

        val disabledSet = promptOverride.disabledModuleIds.toSet()
        val seen = linkedSetOf<String>()
        val effectiveModuleIds = mutableListOf<String>()
        for (id in moduleIds) {
            if (id !in disabledSet && seen.add(id)) {
                effectiveModuleIds += id
            }
        }
        for (id in promptOverride.addedModuleIds) {
            if (seen.add(id)) {
                effectiveModuleIds += id
            }
        }
        for (id in effectiveModuleIds) {
            val content = moduleMap[id]?.content?.trim().orEmpty()
            if (content.isNotEmpty()) parts.add(content)
        }

        val extra = promptOverride.extraPrompt.trim()
        if (extra.isNotEmpty()) {
            parts.add(extra)
        }
        return parts.joinToString("\n\n")
    }
}
