package dev.onlychat.app

import androidx.compose.ui.graphics.Color
import dev.onlychat.app.data.repository.StatsTimeRange
import dev.onlychat.app.ui.settings.SettingsRegistry
import dev.onlychat.app.ui.settings.SettingsRoutes
import dev.onlychat.app.ui.theme.ExpressiveSeedCatalog
import dev.onlychat.app.ui.theme.M3EColorEngine
import dev.onlychat.app.ui.theme.M3EPaletteStyle
import dev.onlychat.app.ui.theme.M3EShapePreset
import dev.onlychat.app.ui.theme.SettingsIconStyle
import dev.onlychat.app.ui.theme.UiContrastLevel
import dev.onlychat.app.ui.theme.UiShapeStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V160M3EColorAndShapesTest {

    @Test
    fun allEightM3EPaletteStylesGenerateValidLightAndDarkSchemes() {
        val seed = Color(0xFF635BFF)
        for (style in M3EPaletteStyle.entries) {
            for (contrast in UiContrastLevel.entries) {
                val light = M3EColorEngine.buildColorScheme(
                    seedColor = seed,
                    isDark = false,
                    style = style,
                    contrast = contrast,
                    pureBlack = false
                )
                val dark = M3EColorEngine.buildColorScheme(
                    seedColor = seed,
                    isDark = true,
                    style = style,
                    contrast = contrast,
                    pureBlack = false
                )
                val oled = M3EColorEngine.buildColorScheme(
                    seedColor = seed,
                    isDark = true,
                    style = style,
                    contrast = contrast,
                    pureBlack = true
                )
                assertNotEquals("Light primary vs onPrimary for $style/$contrast", light.primary, light.onPrimary)
                assertNotEquals("Dark primary vs onPrimary for $style/$contrast", dark.primary, dark.onPrimary)
                assertNotEquals("Light surface vs onSurface for $style/$contrast", light.surface, light.onSurface)
                assertNotEquals("Dark surface vs onSurface for $style/$contrast", dark.surface, dark.onSurface)
                assertEquals(Color.Black, oled.surface)
                assertEquals(Color.Black, oled.background)
            }
        }
    }

    @Test
    fun expressiveAndMonochromeProduceDistinctTertiaryHues() {
        val seed = Color(0xFFFF6B4A)
        val expressive = M3EColorEngine.buildColorScheme(seed, isDark = false, style = M3EPaletteStyle.EXPRESSIVE)
        val vibrant = M3EColorEngine.buildColorScheme(seed, isDark = false, style = M3EPaletteStyle.VIBRANT)
        val mono = M3EColorEngine.buildColorScheme(seed, isDark = false, style = M3EPaletteStyle.MONOCHROME)

        assertNotEquals(expressive.tertiary, mono.tertiary)
        assertNotEquals(expressive.primaryContainer, mono.primaryContainer)
        assertNotEquals(expressive.tertiary, vibrant.tertiary)
    }

    @Test
    fun curatedSeedSwatchesAndShapePresetsAreComplete() {
        assertTrue(ExpressiveSeedCatalog.SWATCHES.size >= 12)
        assertEquals(ExpressiveSeedCatalog.SWATCHES.size, ExpressiveSeedCatalog.SWATCHES.map { it.id }.toSet().size)
        assertTrue(M3EShapePreset.entries.size >= 15)
        for (style in UiShapeStyle.entries) {
            val shapes = style.toMaterialShapes()
            assertTrue(shapes.large != shapes.extraSmall)
        }
    }

    @Test
    fun deterministicSeedForAssistantKeyIsStable() {
        val a = M3EColorEngine.deterministicSeedForKey("小蓝")
        val b = M3EColorEngine.deterministicSeedForKey("小蓝")
        assertEquals(a, b)
    }

    @Test
    fun statsTimeRangeBoundsAndOrderingAreConsistent() {
        val now = 1_760_000_000_000L
        val (todayStart, todayEnd) = StatsTimeRange.Today.resolveBounds(now)
        val (d7Start, d7End) = StatsTimeRange.Last7Days.resolveBounds(now)
        val (d30Start, d30End) = StatsTimeRange.Last30Days.resolveBounds(now)
        val (allStart, allEnd) = StatsTimeRange.AllTime.resolveBounds(now)

        assertNotNull(todayStart)
        assertNotNull(todayEnd)
        assertTrue(todayStart!! <= todayEnd!!)
        assertTrue(d7Start!! < todayStart)
        assertTrue(d30Start!! < d7Start)
        assertEquals(todayEnd, d7End)
        assertEquals(todayEnd, d30End)
        assertNull(allStart)
        assertNull(allEnd)

        // Swapped custom bounds auto-normalize so start <= end
        val (cStart, cEnd) = StatsTimeRange.Custom(now, now - 5 * 86_400_000L).resolveBounds(now)
        assertTrue(cStart!! < cEnd!!)
    }

    @Test
    fun crDroidIconStylesAndReorganizedSettingsRegistryAreValid() {
        assertEquals(5, SettingsIconStyle.entries.size)
        val iconHit = SettingsRegistry.filter("crdroid")
        assertTrue(iconHit.any { it.route == SettingsRoutes.STYLE_TYPOGRAPHY && it.focusKey == "settings_icon_style" })
        val searchHit = SettingsRegistry.filter("mcp")
        assertTrue(searchHit.any { it.route == SettingsRoutes.SEARCH_RESEARCH })
        val metricsHit = SettingsRegistry.filter("用量")
        assertTrue(metricsHit.any { it.route == SettingsRoutes.CHAT_CONTEXT && it.focusKey == "usage_bar" })
    }
}
