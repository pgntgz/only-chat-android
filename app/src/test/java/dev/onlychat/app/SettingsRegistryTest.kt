package dev.onlychat.app

import dev.onlychat.app.ui.settings.SettingsRegistry
import dev.onlychat.app.ui.settings.SettingsRoutes
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsRegistryTest {

    @Test
    fun findsSettingsByChineseEnglishAndPinyinInitials() {
        assertTrue(SettingsRegistry.filter("盘古").any { it.id == "pangu_spacing" })
        assertTrue(SettingsRegistry.filter("pgzb").any { it.id == "pangu_spacing" })
        assertTrue(SettingsRegistry.filter("fts5").any { it.id == "fts_index" })
        assertTrue(SettingsRegistry.filter("sarasa").any { it.id == "fonts" })
        assertTrue(SettingsRegistry.filter("oled").any { it.id == "pure_black" })
        assertTrue(SettingsRegistry.filter("api key").any { it.id == "providers" })
        assertTrue(SettingsRegistry.filter("agpl").any { it.id == "license" })
        assertTrue(SettingsRegistry.filter("导入").any { it.id == "import_history" })
        assertTrue(SettingsRegistry.filter("   ").isEmpty())
    }

    @Test
    fun allEntriesHaveValidUniqueIdsAndRoutes() {
        val validRoutes = setOf(
            SettingsRoutes.MODELS,
            SettingsRoutes.SEARCH_RESEARCH,
            SettingsRoutes.APPEARANCE,
            SettingsRoutes.STYLE_TYPOGRAPHY,
            SettingsRoutes.CHAT_CONTEXT,
            SettingsRoutes.DISPLAY_DEBUG,
            SettingsRoutes.DATA_INDEX,
            SettingsRoutes.REMOTE_SYNC,
            SettingsRoutes.USAGE_STATS,
            SettingsRoutes.ABOUT,
            SettingsRoutes.ASSISTANTS
        )
        val ids = HashSet<String>()
        for (e in SettingsRegistry.ALL) {
            assertTrue("Duplicate id: ${e.id}", ids.add(e.id))
            assertTrue("Unexpected route: ${e.route}", e.route in validRoutes)
            assertFalse("Blank title for ${e.id}", e.title.isBlank())
        }
    }
}
