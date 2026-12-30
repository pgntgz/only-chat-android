package dev.onlychat.app.ui.theme

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.toPath
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon

/**
 * Curated semantic subset of the 35 official Material 3 Expressive [MaterialShapes].
 * Designed for high visual scannability (distinguishing roles, categories, and statuses
 * by silhouette) without turning the app noisy.
 */
enum class M3EShapePreset(val label: String) {
    CIRCLE("正圆"),
    COOKIE_9("九瓣曲奇"),
    CLOVER_4("四叶草"),
    SOFT_BURST("柔光星芒"),
    ARCH("圆顶拱门"),
    COOKIE_6("六瓣花饼"),
    GEM("切面宝石"),
    SUNNY("晴日花轮"),
    SLANTED("斜切方卡"),
    CLOVER_8("八瓣花朵"),
    PILL("饱满胶囊"),
    SQUARE("圆润方框"),
    HEART("柔心徽章"),
    GHOSTISH("云朵小幽"),
    FLOWER("绽放花瓣");

    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
    fun toPolygon(): RoundedPolygon = when (this) {
        CIRCLE -> MaterialShapes.Circle
        COOKIE_9 -> MaterialShapes.Cookie9Sided
        CLOVER_4 -> MaterialShapes.Clover4Leaf
        SOFT_BURST -> MaterialShapes.SoftBurst
        ARCH -> MaterialShapes.Arch
        COOKIE_6 -> MaterialShapes.Cookie6Sided
        GEM -> MaterialShapes.Gem
        SUNNY -> MaterialShapes.Sunny
        SLANTED -> MaterialShapes.Slanted
        CLOVER_8 -> MaterialShapes.Clover8Leaf
        PILL -> MaterialShapes.Pill
        SQUARE -> MaterialShapes.Square
        HEART -> MaterialShapes.Heart
        GHOSTISH -> MaterialShapes.Ghostish
        FLOWER -> MaterialShapes.Flower
    }

    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
    @Composable
    fun toComposeShape(): Shape = toPolygon().toShape()
}

enum class UiShapeStyle(val label: String, val subtitle: String) {
    EXPRESSIVE("饱满", "大圆角"),
    BALANCED("标准", "适中圆角"),
    CRISP("利落", "小圆角");

    fun toMaterialShapes(): Shapes = when (this) {
        EXPRESSIVE -> Shapes(
            extraSmall = RoundedCornerShape(6.dp),
            small = RoundedCornerShape(12.dp),
            medium = RoundedCornerShape(20.dp),
            large = RoundedCornerShape(28.dp),
            extraLarge = RoundedCornerShape(36.dp)
        )
        BALANCED -> Shapes(
            extraSmall = RoundedCornerShape(4.dp),
            small = RoundedCornerShape(8.dp),
            medium = RoundedCornerShape(16.dp),
            large = RoundedCornerShape(24.dp),
            extraLarge = RoundedCornerShape(32.dp)
        )
        CRISP -> Shapes(
            extraSmall = RoundedCornerShape(3.dp),
            small = RoundedCornerShape(6.dp),
            medium = RoundedCornerShape(10.dp),
            large = RoundedCornerShape(14.dp),
            extraLarge = RoundedCornerShape(18.dp)
        )
    }
}

/**
 * A Compose [Shape] driven by a live [Morph] between two normalized [RoundedPolygon]s.
 */
class MorphPolygonShape(
    private val morph: Morph,
    private val progress: Float
) : Shape {
    private val matrix = Matrix()

    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val path = morph.toPath(progress = progress.coerceIn(0f, 1f), path = Path())
        matrix.reset()
        matrix.scale(size.width, size.height)
        path.transform(matrix)
        return Outline.Generic(path)
    }
}

/**
 * Remembers an animated M3E [Shape] that springs smoothly between [start] and [end] polygons.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun rememberAnimatedMorphShape(
    start: RoundedPolygon,
    end: RoundedPolygon,
    morphed: Boolean,
    label: String = "m3eMorph"
): Shape {
    val morph = remember(start, end) { Morph(start = start, end = end) }
    val progress by animateFloatAsState(
        targetValue = if (morphed) 1f else 0f,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = label
    )
    return remember(morph, progress) { MorphPolygonShape(morph, progress) }
}

/**
 * crDroid-inspired Settings Hub icon style choices.
 * Default is [UNIFIED_TONAL] so the Settings Hub feels cohesive and refined rather than noisy.
 */
enum class SettingsIconStyle(val label: String, val subtitle: String) {
    UNIFIED_TONAL("统一纯色", "同一形状，统一色调"),
    COLORFUL_UNIFIED("多彩统一", "同一形状，分类配色"),
    MINIMAL_PLAIN("纯图标", "无背景底托"),
    OUTLINED_FRAME("线框", "统一几何描边"),
    EXPRESSIVE_VARIED("多彩百变", "每类不同形状与底色")
}

/**
 * Semantic M3E geometric icon medallion used across Home shortcuts, Settings Hub categories,
 * and Usage Stats KPI cards so users identify each domain by silhouette + tone in <50ms.
 */
@Composable
fun SemanticIconMedallion(
    iconRes: Int,
    shapePreset: M3EShapePreset,
    containerColor: Color,
    contentColor: Color,
    size: Dp = 40.dp,
    iconSize: Dp = 20.dp,
    modifier: Modifier = Modifier
) {
    val shape = shapePreset.toComposeShape()
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(containerColor),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(iconSize)
        )
    }
}

/**
 * Renders a Settings Hub category icon honoring the user's crDroid-style [SettingsIconStyle].
 */
@Composable
fun SettingsCategoryIcon(
    iconRes: Int,
    variedShape: M3EShapePreset,
    unifiedShape: M3EShapePreset,
    iconStyle: SettingsIconStyle,
    variedContainerColor: Color,
    variedContentColor: Color,
    size: Dp = 38.dp,
    iconSize: Dp = 19.dp,
    modifier: Modifier = Modifier
) {
    when (iconStyle) {
        SettingsIconStyle.MINIMAL_PLAIN -> {
            Box(
                modifier = modifier.size(size),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(23.dp)
                )
            }
        }
        SettingsIconStyle.OUTLINED_FRAME -> {
            val shape = unifiedShape.toComposeShape()
            Box(
                modifier = modifier
                    .size(size)
                    .clip(shape)
                    .border(
                        width = 1.2.dp,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                        shape = shape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(iconSize)
                )
            }
        }
        SettingsIconStyle.UNIFIED_TONAL -> {
            SemanticIconMedallion(
                iconRes = iconRes,
                shapePreset = unifiedShape,
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                size = size,
                iconSize = iconSize,
                modifier = modifier
            )
        }
        SettingsIconStyle.COLORFUL_UNIFIED -> {
            SemanticIconMedallion(
                iconRes = iconRes,
                shapePreset = unifiedShape,
                containerColor = variedContainerColor,
                contentColor = variedContentColor,
                size = size,
                iconSize = iconSize,
                modifier = modifier
            )
        }
        SettingsIconStyle.EXPRESSIVE_VARIED -> {
            SemanticIconMedallion(
                iconRes = iconRes,
                shapePreset = variedShape,
                containerColor = variedContainerColor,
                contentColor = variedContentColor,
                size = size,
                iconSize = iconSize,
                modifier = modifier
            )
        }
    }
}
