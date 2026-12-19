package dev.onlychat.app

import dev.onlychat.app.data.db.AssistantEntity
import dev.onlychat.app.data.db.PromptModuleEntity
import dev.onlychat.app.data.model.PromptAssembler
import org.junit.Assert.assertEquals
import org.junit.Test

class PromptAssemblerTest {

    @Test
    fun assemble_ordersCoreThenModulesAndSkipsBlanks() {
        val modules = listOf(
            PromptModuleEntity(id = "m1", name = "中文", content = "仅用简体中文"),
            PromptModuleEntity(id = "m2", name = "空", content = "   "),
            PromptModuleEntity(id = "m3", name = "简洁", content = "直接给结论")
        )
        val result = PromptAssembler.assemble("你是助手。", modules)
        assertEquals("你是助手。\n\n仅用简体中文\n\n直接给结论", result)
    }

    @Test
    fun resolveEffectivePrompt_prefersConversationOverride() {
        val assistant = AssistantEntity(
            id = "a1",
            name = "翻译",
            corePrompt = "你是翻译官",
            moduleIdsJson = """["m1"]"""
        )
        val moduleMap = mapOf(
            "m1" to PromptModuleEntity(id = "m1", name = "中文", content = "仅用简体中文")
        )

        val inherited = PromptAssembler.resolveEffectivePrompt("", assistant, moduleMap, listOf("m1"))
        assertEquals("你是翻译官\n\n仅用简体中文", inherited)

        val overridden = PromptAssembler.resolveEffectivePrompt("临时覆写指令", assistant, moduleMap, listOf("m1"))
        assertEquals("临时覆写指令", overridden)
    }

    @Test
    fun resolveEffectivePrompt_handlesMissingModuleIdsGracefully() {
        val assistant = AssistantEntity(
            id = "a1",
            name = "代码",
            corePrompt = "你是资深工程师"
        )
        val result = PromptAssembler.resolveEffectivePrompt("", assistant, emptyMap(), listOf("deleted-mod"))
        assertEquals("你是资深工程师", result)
    }
}
