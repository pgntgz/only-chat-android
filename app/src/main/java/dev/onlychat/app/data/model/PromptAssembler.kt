package dev.onlychat.app.data.model

import dev.onlychat.app.data.db.AssistantEntity
import dev.onlychat.app.data.db.PromptModuleEntity

const val DEFAULT_ASSISTANT_ID = "assistant-default"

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
        moduleIds: List<String>
    ): String {
        val overrideTrimmed = conversationOverride.trim()
        if (overrideTrimmed.isNotEmpty()) return overrideTrimmed
        if (assistant == null) return ""
        val orderedModules = moduleIds.mapNotNull { moduleMap[it] }
        return assemble(assistant.corePrompt, orderedModules)
    }
}
