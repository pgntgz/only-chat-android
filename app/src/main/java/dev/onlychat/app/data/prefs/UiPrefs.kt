package dev.onlychat.app.data.prefs

import android.content.Context
import dev.onlychat.app.ui.theme.M3EPaletteStyle
import dev.onlychat.app.ui.theme.M3EShapePreset
import dev.onlychat.app.ui.theme.SettingsIconStyle
import dev.onlychat.app.ui.theme.UiContrastLevel
import dev.onlychat.app.ui.theme.UiShapeStyle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

enum class ThemeMode(val label: String) {
    SYSTEM("跟随系统"),
    LIGHT("浅色"),
    DARK("深色")
}

enum class AuxThinkingMode(val label: String) {
    AUTO_MIN("自动最低"),
    OFF("关闭思考"),
    LOW("低思考"),
    OMIT("默认不传")
}

enum class StreamingAnimationStyle(val label: String, val description: String) {
    TYPEWRITER("平滑打字机", "按帧平滑输出文字"),
    SOFT_FADE("柔光渐显", "新段落柔和淡入"),
    INSTANT("即时直出", "收到即刻上屏");

    companion object {
        fun fromStored(raw: String?): StreamingAnimationStyle = when (raw) {
            TYPEWRITER.name -> TYPEWRITER
            SOFT_FADE.name -> SOFT_FADE
            INSTANT.name, "LOGO_SPIN", "NONE" -> INSTANT
            else -> TYPEWRITER
        }
    }
}

enum class StreamingIndicatorSkin(val label: String, val description: String) {
    M3E_MORPH("几何形变", "多边形连续形变动效"),
    BRAND_SPIN("图标旋转", "旋转当前模型或服务商图标"),
    BRAND_PULSE("图标呼吸", "当前模型图标柔和脉冲"),
    ORBIT_RING("轨道光环", "主题色双弧旋转"),
    MINIMAL_DOTS("三点律动", "三点依次起伏"),
    TERMINAL_CURSOR("终端光标", "等宽方块光标 ▍ 闪烁"),
    NONE("关闭", "静态显示")
}

enum class PostStreamScrollMode(val label: String, val description: String) {
    STAY_BOTTOM("停在底部", "结束后停留在回复末尾"),
    SCROLL_TO_REPLY_TOP("回到回复顶端", "结束后滚回本条回复开头"),
    NO_EXTRA_SCROLL("原地停留", "结束后不做额外滚动")
}

enum class ChatBackgroundStyle(
    val label: String,
    val description: String,
    val previewBg: Long,
    val previewFg: Long,
    val previewBubble: Long
) {
    FOLLOW_THEME("跟随主题", "使用当前主题底色", 0xFF1A1C22, 0xFFE6E6EC, 0xFF2B2E38),
    PURE_BLACK("纯黑", "OLED 纯黑底色", 0xFF000000, 0xFFF2F2F5, 0xFF1C1C22),
    HIGH_CONTRAST_DARK("暗夜高对比", "深炭灰底配柔白字", 0xFF101114, 0xFFF4F5F7, 0xFF1E2026),
    HIGH_CONTRAST_LIGHT("纸墨高对比", "暖米纸底配深墨字", 0xFFFAF7F0, 0xFF141414, 0xFFECE7DC),
    SLATE_READER("护眼墨灰", "深岩灰低对比阅读底", 0xFF171B20, 0xFFEAEFF2, 0xFF232930),
    CUSTOM_IMAGE("自定义图片", "从相册选图并调节遮罩", 0xFF263238, 0xFFF4F5F7, 0xCC1F222A)
}

enum class AppColorPreset(
    val label: String,
    val description: String,
    val swatchPrimary: Long,
    val swatchSurfaceDark: Long,
    val swatchSurfaceLight: Long
) {
    DYNAMIC("动态取色", "跟随系统壁纸", 0xFF5250C4, 0xFF141418, 0xFFF7F7FA),
    INDIGO("静谧靛蓝", "低饱和靛蓝", 0xFF6B6CE6, 0xFF13131A, 0xFFF6F6FB),
    WARM_PAPER("暖纸阅读", "米纸 / 暖灰", 0xFFB87948, 0xFF1A1612, 0xFFF8F3EC),
    SLATE_INK("深邃墨蓝", "偏冷灰蓝", 0xFF5B87B0, 0xFF11161C, 0xFFF2F5F8),
    SAGE("苔绿护眼", "柔和青灰绿", 0xFF5C8D73, 0xFF121815, 0xFFF2F6F3),
    DUSK_ROSE("暮光雾紫", "灰粉与晚霞紫", 0xFF9E6B8A, 0xFF191317, 0xFFF8F2F5)
}

enum class HomeShortcutId(val label: String, val defaultShape: M3EShapePreset) {
    PROVIDERS("服务商", M3EShapePreset.CLOVER_4),
    ASSISTANTS("角色", M3EShapePreset.COOKIE_9),
    STATS("统计", M3EShapePreset.ARCH),
    SETTINGS("设置", M3EShapePreset.SOFT_BURST),
    SEARCH("搜索", M3EShapePreset.GEM),
    RESEARCH("研究", M3EShapePreset.SUNNY),
    SYNC("同步", M3EShapePreset.PILL),
    BACKUP("备份", M3EShapePreset.COOKIE_6),
    SEARCH_SETTINGS("联网", M3EShapePreset.SLANTED),
    FONTS("字体", M3EShapePreset.SQUARE)
}

enum class HomeShortcutLayout(val label: String, val columns: Int) {
    ROW_4("每行 4 列", 4),
    GRID_2("每行 2 列", 2),
    GRID_3("每行 3 列", 3)
}

data class CompactPromptPreset(
    val id: String,
    val name: String,
    val description: String,
    val prompt: String
)

object CompactPromptPresets {
    val STANDARD = CompactPromptPreset(
        id = "standard",
        name = "标准要点摘要",
        description = "保留核心结论、决策、待办与关键上下文",
        prompt = """请将以上对话内容压缩为一份高密度、结构化的上下文摘要，供后续对话继续使用。要求：
1. 保留用户的核心目标、明确约束、偏好设置与重要背景事实。
2. 总结已经得出的结论、解决方案或关键信息。
3. 保留尚未解决的问题与下一步计划。
4. 剔除寒暄、重复内容与无关细节，使用简洁清晰的条目输出。"""
    )

    val TECHNICAL = CompactPromptPreset(
        id = "technical",
        name = "技术 / 代码状态",
        description = "重点保留架构决策、文件路径、报错与代码改动",
        prompt = """请将以上技术讨论压缩为精确的工程状态摘要，供后续继续排查或开发使用。要求：
1. 明确项目环境、技术栈、关键文件路径、类名与配置参数。
2. 列出已确认的根因、已尝试过的方案及其结果。
3. 保留关键代码片段、接口契约、报错信息与约束条件。
4. 清晰列出当前状态与待完成任务。"""
    )

    val NARRATIVE = CompactPromptPreset(
        id = "narrative",
        name = "剧情 / 设定连续性",
        description = "保留人物状态、关系、时间线、伏笔与核心设定",
        prompt = """请将以上对话内容压缩为连贯的剧情与状态摘要，确保后续对话能够无缝衔接。要求：
1. 保留所有关键角色设定、当前状态、情绪与人际关系变化。
2. 按时间顺序概括已发生的关键事件、地点转移与重要约定。
3. 保留未揭晓的伏笔、物品状态与世界观硬性规则。
4. 保持客观准确，不编造未出现的情节。"""
    )

    val ALL = listOf(STANDARD, TECHNICAL, NARRATIVE)
}

class UiPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("ui_prefs", Context.MODE_PRIVATE)

    private val _themeMode = MutableStateFlow(
        runCatching {
            ThemeMode.valueOf(prefs.getString(KEY_THEME_MODE, ThemeMode.SYSTEM.name) ?: ThemeMode.SYSTEM.name)
        }.getOrDefault(ThemeMode.SYSTEM)
    )
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    private val _dynamicColor = MutableStateFlow(prefs.getBoolean(KEY_DYNAMIC_COLOR, true))
    val dynamicColor: StateFlow<Boolean> = _dynamicColor.asStateFlow()

    private val _colorPreset = MutableStateFlow(
        runCatching {
            val saved = prefs.getString(KEY_COLOR_PRESET, null)
            if (saved != null) AppColorPreset.valueOf(saved)
            else if (prefs.getBoolean(KEY_DYNAMIC_COLOR, true)) AppColorPreset.DYNAMIC else AppColorPreset.INDIGO
        }.getOrDefault(AppColorPreset.DYNAMIC)
    )
    val colorPreset: StateFlow<AppColorPreset> = _colorPreset.asStateFlow()

    private val _customFontFile = MutableStateFlow(prefs.getString(KEY_CUSTOM_FONT_FILE, "").orEmpty())
    val customFontFile: StateFlow<String> = _customFontFile.asStateFlow()

    private val _customFontLabel = MutableStateFlow(prefs.getString(KEY_CUSTOM_FONT_LABEL, "").orEmpty())
    val customFontLabel: StateFlow<String> = _customFontLabel.asStateFlow()

    // v1.0.0 dual-track font & modern Chinese typography prefs
    private val _uiFontId = MutableStateFlow(
        prefs.getString(KEY_UI_FONT_ID, null)?.takeIf { it.isNotBlank() }
            ?: prefs.getString(KEY_CUSTOM_FONT_FILE, "").orEmpty().let { legacy ->
                if (legacy.isNotBlank()) "custom:$legacy" else "system"
            }
    )
    val uiFontId: StateFlow<String> = _uiFontId.asStateFlow()

    private val _uiFontLabel = MutableStateFlow(
        prefs.getString(KEY_UI_FONT_LABEL, null)?.takeIf { it.isNotBlank() }
            ?: prefs.getString(KEY_CUSTOM_FONT_LABEL, "").orEmpty().ifBlank { "系统默认" }
    )
    val uiFontLabel: StateFlow<String> = _uiFontLabel.asStateFlow()

    private val _codeFontId = MutableStateFlow(
        prefs.getString(KEY_CODE_FONT_ID, "system_mono").orEmpty().ifBlank { "system_mono" }
    )
    val codeFontId: StateFlow<String> = _codeFontId.asStateFlow()

    private val _codeFontLabel = MutableStateFlow(
        prefs.getString(KEY_CODE_FONT_LABEL, "系统等宽").orEmpty().ifBlank { "系统等宽" }
    )
    val codeFontLabel: StateFlow<String> = _codeFontLabel.asStateFlow()

    private val _panguSpacingEnabled = MutableStateFlow(prefs.getBoolean(KEY_PANGU_SPACING, true))
    val panguSpacingEnabled: StateFlow<Boolean> = _panguSpacingEnabled.asStateFlow()

    private val _punctuationCompressionEnabled = MutableStateFlow(prefs.getBoolean(KEY_PUNCT_COMPRESSION, true))
    val punctuationCompressionEnabled: StateFlow<Boolean> = _punctuationCompressionEnabled.asStateFlow()

    private val _codeLigaturesEnabled = MutableStateFlow(prefs.getBoolean(KEY_CODE_LIGATURES, true))
    val codeLigaturesEnabled: StateFlow<Boolean> = _codeLigaturesEnabled.asStateFlow()

    private val _fontOnboardingCompleted = MutableStateFlow(prefs.getBoolean(KEY_FONT_ONBOARDING_DONE, false))
    val fontOnboardingCompleted: StateFlow<Boolean> = _fontOnboardingCompleted.asStateFlow()

    private val _ftsIndexVersion = MutableStateFlow(prefs.getInt(KEY_FTS_INDEX_VERSION, 0))
    val ftsIndexVersion: StateFlow<Int> = _ftsIndexVersion.asStateFlow()

    private val _wireTraceVacuumVersion = MutableStateFlow(prefs.getInt(KEY_WIRE_TRACE_VACUUM_VERSION, 0))
    val wireTraceVacuumVersion: StateFlow<Int> = _wireTraceVacuumVersion.asStateFlow()

    private val _learnedThinkingCacheJson = MutableStateFlow(
        prefs.getString(KEY_LEARNED_THINKING_CACHE, "").orEmpty()
    )
    val learnedThinkingCacheJson: StateFlow<String> = _learnedThinkingCacheJson.asStateFlow()

    private val _pureBlack = MutableStateFlow(prefs.getBoolean(KEY_PURE_BLACK, false))
    val pureBlack: StateFlow<Boolean> = _pureBlack.asStateFlow()

    private val _paletteStyle = MutableStateFlow(
        runCatching {
            M3EPaletteStyle.valueOf(prefs.getString(KEY_PALETTE_STYLE, M3EPaletteStyle.EXPRESSIVE.name) ?: M3EPaletteStyle.EXPRESSIVE.name)
        }.getOrDefault(M3EPaletteStyle.EXPRESSIVE)
    )
    val paletteStyle: StateFlow<M3EPaletteStyle> = _paletteStyle.asStateFlow()

    private val _contrastLevel = MutableStateFlow(
        runCatching {
            UiContrastLevel.valueOf(prefs.getString(KEY_CONTRAST_LEVEL, UiContrastLevel.STANDARD.name) ?: UiContrastLevel.STANDARD.name)
        }.getOrDefault(UiContrastLevel.STANDARD)
    )
    val contrastLevel: StateFlow<UiContrastLevel> = _contrastLevel.asStateFlow()

    /** 0L means use colorPreset / dynamic wallpaper; non-zero ARGB overrides the seed color directly. */
    private val _customSeedArgb = MutableStateFlow(prefs.getLong(KEY_CUSTOM_SEED_ARGB, 0L))
    val customSeedArgb: StateFlow<Long> = _customSeedArgb.asStateFlow()

    private val _defaultAvatarShape = MutableStateFlow(
        runCatching {
            M3EShapePreset.valueOf(prefs.getString(KEY_DEFAULT_AVATAR_SHAPE, M3EShapePreset.COOKIE_9.name) ?: M3EShapePreset.COOKIE_9.name)
        }.getOrDefault(M3EShapePreset.COOKIE_9)
    )
    val defaultAvatarShape: StateFlow<M3EShapePreset> = _defaultAvatarShape.asStateFlow()

    private val _uiShapeStyle = MutableStateFlow(
        runCatching {
            UiShapeStyle.valueOf(prefs.getString(KEY_UI_SHAPE_STYLE, UiShapeStyle.EXPRESSIVE.name) ?: UiShapeStyle.EXPRESSIVE.name)
        }.getOrDefault(UiShapeStyle.EXPRESSIVE)
    )
    val uiShapeStyle: StateFlow<UiShapeStyle> = _uiShapeStyle.asStateFlow()

    private val _expressiveMotion = MutableStateFlow(prefs.getBoolean(KEY_EXPRESSIVE_MOTION, true))
    val expressiveMotion: StateFlow<Boolean> = _expressiveMotion.asStateFlow()

    private val _assistantDynamicColor = MutableStateFlow(prefs.getBoolean(KEY_ASSISTANT_DYNAMIC_COLOR, false))
    val assistantDynamicColor: StateFlow<Boolean> = _assistantDynamicColor.asStateFlow()

    private val _assistantShapeOverrides = MutableStateFlow(
        decodeShapeOverrides(prefs.getString(KEY_ASSISTANT_SHAPE_OVERRIDES, "").orEmpty())
    )
    val assistantShapeOverrides: StateFlow<Map<String, M3EShapePreset>> = _assistantShapeOverrides.asStateFlow()

    private val _settingsIconStyle = MutableStateFlow(
        runCatching {
            SettingsIconStyle.valueOf(
                prefs.getString(KEY_SETTINGS_ICON_STYLE, SettingsIconStyle.UNIFIED_TONAL.name)
                    ?: SettingsIconStyle.UNIFIED_TONAL.name
            )
        }.getOrDefault(SettingsIconStyle.UNIFIED_TONAL)
    )
    val settingsIconStyle: StateFlow<SettingsIconStyle> = _settingsIconStyle.asStateFlow()

    private val _settingsUnifiedShape = MutableStateFlow(
        runCatching {
            M3EShapePreset.valueOf(
                prefs.getString(KEY_SETTINGS_UNIFIED_SHAPE, M3EShapePreset.CIRCLE.name)
                    ?: M3EShapePreset.CIRCLE.name
            )
        }.getOrDefault(M3EShapePreset.CIRCLE)
    )
    val settingsUnifiedShape: StateFlow<M3EShapePreset> = _settingsUnifiedShape.asStateFlow()

    private val _homeShortcutShapes = MutableStateFlow(
        decodeHomeShortcutShapes(prefs.getString(KEY_HOME_SHORTCUT_SHAPES, "").orEmpty())
    )
    val homeShortcutShapes: StateFlow<List<M3EShapePreset>> = _homeShortcutShapes.asStateFlow()

    private val _homeShortcuts = MutableStateFlow(
        decodeHomeShortcuts(prefs.getString(KEY_HOME_SHORTCUT_IDS, "").orEmpty())
    )
    val homeShortcuts: StateFlow<List<HomeShortcutId>> = _homeShortcuts.asStateFlow()

    private val _homeShortcutLayout = MutableStateFlow(
        runCatching {
            HomeShortcutLayout.valueOf(
                prefs.getString(KEY_HOME_SHORTCUT_LAYOUT, HomeShortcutLayout.ROW_4.name)
                    ?: HomeShortcutLayout.ROW_4.name
            )
        }.getOrDefault(HomeShortcutLayout.ROW_4)
    )
    val homeShortcutLayout: StateFlow<HomeShortcutLayout> = _homeShortcutLayout.asStateFlow()

    private val _homeShortcutShapeMap = MutableStateFlow(
        decodeShortcutShapeMap(prefs.getString(KEY_HOME_SHORTCUT_SHAPE_MAP, "").orEmpty())
    )
    val homeShortcutShapeMap: StateFlow<Map<HomeShortcutId, M3EShapePreset>> = _homeShortcutShapeMap.asStateFlow()

    private val _haptics = MutableStateFlow(prefs.getBoolean(KEY_HAPTICS, true))
    val haptics: StateFlow<Boolean> = _haptics.asStateFlow()

    private val _fontScale = MutableStateFlow(prefs.getFloat(KEY_FONT_SCALE, 1.0f).coerceIn(0.85f, 1.30f))
    val fontScale: StateFlow<Float> = _fontScale.asStateFlow()

    private val _enterToSend = MutableStateFlow(prefs.getBoolean(KEY_ENTER_TO_SEND, false))
    val enterToSend: StateFlow<Boolean> = _enterToSend.asStateFlow()

    private val _autoScrollStreaming = MutableStateFlow(prefs.getBoolean(KEY_AUTO_SCROLL, true))
    val autoScrollStreaming: StateFlow<Boolean> = _autoScrollStreaming.asStateFlow()

    private val _streamingAnimStyle = MutableStateFlow(
        StreamingAnimationStyle.fromStored(prefs.getString(KEY_STREAMING_ANIM_STYLE, StreamingAnimationStyle.TYPEWRITER.name))
    )
    val streamingAnimStyle: StateFlow<StreamingAnimationStyle> = _streamingAnimStyle.asStateFlow()

    private val _streamingIndicatorSkin = MutableStateFlow(
        runCatching {
            val saved = prefs.getString(KEY_STREAMING_INDICATOR_SKIN, null)
            if (saved != null) {
                StreamingIndicatorSkin.valueOf(saved)
            } else if (prefs.getString(KEY_STREAMING_ANIM_STYLE, null) == "NONE") {
                StreamingIndicatorSkin.NONE
            } else {
                StreamingIndicatorSkin.BRAND_SPIN
            }
        }.getOrDefault(StreamingIndicatorSkin.BRAND_SPIN)
    )
    val streamingIndicatorSkin: StateFlow<StreamingIndicatorSkin> = _streamingIndicatorSkin.asStateFlow()

    private val _postStreamScrollMode = MutableStateFlow(
        runCatching {
            PostStreamScrollMode.valueOf(
                prefs.getString(KEY_POST_STREAM_SCROLL_MODE, PostStreamScrollMode.STAY_BOTTOM.name)
                    ?: PostStreamScrollMode.STAY_BOTTOM.name
            )
        }.getOrDefault(PostStreamScrollMode.STAY_BOTTOM)
    )
    val postStreamScrollMode: StateFlow<PostStreamScrollMode> = _postStreamScrollMode.asStateFlow()

    private val _showUsageBar = MutableStateFlow(prefs.getBoolean(KEY_SHOW_USAGE_BAR, true))
    val showUsageBar: StateFlow<Boolean> = _showUsageBar.asStateFlow()

    private val _showDetailedMetrics = MutableStateFlow(prefs.getBoolean(KEY_SHOW_DETAILED_METRICS, false))
    val showDetailedMetrics: StateFlow<Boolean> = _showDetailedMetrics.asStateFlow()

    /** Max historical turns sent per request; 0 = unlimited. */
    private val _contextTurnLimit = MutableStateFlow(prefs.getInt(KEY_CONTEXT_TURN_LIMIT, 0).coerceAtLeast(0))
    val contextTurnLimit: StateFlow<Int> = _contextTurnLimit.asStateFlow()

    /** Max estimated context tokens sent per request; 0 = unlimited. */
    private val _contextTokenLimit = MutableStateFlow(prefs.getInt(KEY_CONTEXT_TOKEN_LIMIT, 0).coerceAtLeast(0))
    val contextTokenLimit: StateFlow<Int> = _contextTokenLimit.asStateFlow()

    /** Stepwise batch trimming (+4 turn buffer) to preserve KV prompt cache prefix stability. */
    private val _cacheFriendlyTrimming = MutableStateFlow(prefs.getBoolean(KEY_CACHE_FRIENDLY_TRIMMING, true))
    val cacheFriendlyTrimming: StateFlow<Boolean> = _cacheFriendlyTrimming.asStateFlow()

    // v1.2.0 / v1.3.0 Built-in lightweight Web Search + Isolated Deep Research & Single Remote MCP
    private val _webSearchMode = MutableStateFlow(prefs.getString(KEY_WEB_SEARCH_MODE, "OFF").orEmpty().ifBlank { "OFF" })
    val webSearchMode: StateFlow<String> = _webSearchMode.asStateFlow()

    private val _webSearchEngine = MutableStateFlow(prefs.getString(KEY_WEB_SEARCH_ENGINE, "GOOGLE_GROUNDING").orEmpty().ifBlank { "GOOGLE_GROUNDING" })
    val webSearchEngine: StateFlow<String> = _webSearchEngine.asStateFlow()

    private val _webSearchBaseUrl = MutableStateFlow(prefs.getString(KEY_WEB_SEARCH_BASE_URL, "").orEmpty())
    val webSearchBaseUrl: StateFlow<String> = _webSearchBaseUrl.asStateFlow()

    private val _webSearchApiKey = MutableStateFlow(prefs.getString(KEY_WEB_SEARCH_API_KEY, "").orEmpty())
    val webSearchApiKey: StateFlow<String> = _webSearchApiKey.asStateFlow()

    private val _webSearchGoogleCx = MutableStateFlow(prefs.getString(KEY_WEB_SEARCH_GOOGLE_CX, "").orEmpty())
    val webSearchGoogleCx: StateFlow<String> = _webSearchGoogleCx.asStateFlow()

    private val _webSearchMaxResults = MutableStateFlow(prefs.getInt(KEY_WEB_SEARCH_MAX_RESULTS, 5).coerceIn(3, 10))
    val webSearchMaxResults: StateFlow<Int> = _webSearchMaxResults.asStateFlow()

    private val _webSearchRewriteQuery = MutableStateFlow(prefs.getBoolean(KEY_WEB_SEARCH_REWRITE_QUERY, true))
    val webSearchRewriteQuery: StateFlow<Boolean> = _webSearchRewriteQuery.asStateFlow()

    private val _researchMaxRounds = MutableStateFlow(prefs.getInt(KEY_RESEARCH_MAX_ROUNDS, 3).coerceIn(2, 5))
    val researchMaxRounds: StateFlow<Int> = _researchMaxRounds.asStateFlow()

    private val _researchFetchPages = MutableStateFlow(prefs.getBoolean(KEY_RESEARCH_FETCH_PAGES, true))
    val researchFetchPages: StateFlow<Boolean> = _researchFetchPages.asStateFlow()

    private val _researchUseAuxPlanner = MutableStateFlow(prefs.getBoolean(KEY_RESEARCH_USE_AUX_PLANNER, true))
    val researchUseAuxPlanner: StateFlow<Boolean> = _researchUseAuxPlanner.asStateFlow()

    private val _remoteMcpUrl = MutableStateFlow(
        prefs.getString(KEY_REMOTE_MCP_URL, "https://mcp.exa.ai/mcp").orEmpty().ifBlank { "https://mcp.exa.ai/mcp" }
    )
    val remoteMcpUrl: StateFlow<String> = _remoteMcpUrl.asStateFlow()

    private val _remoteMcpAuthHeader = MutableStateFlow(prefs.getString(KEY_REMOTE_MCP_AUTH, "").orEmpty())
    val remoteMcpAuthHeader: StateFlow<String> = _remoteMcpAuthHeader.asStateFlow()

    private val _remoteMcpToolName = MutableStateFlow(prefs.getString(KEY_REMOTE_MCP_TOOL, "").orEmpty())
    val remoteMcpToolName: StateFlow<String> = _remoteMcpToolName.asStateFlow()

    private val _compactPrompt = MutableStateFlow(
        prefs.getString(KEY_COMPACT_PROMPT, null)?.takeIf { it.isNotBlank() }
            ?: CompactPromptPresets.STANDARD.prompt
    )
    val compactPrompt: StateFlow<String> = _compactPrompt.asStateFlow()

    /** Optional dedicated cheap/fast model preset ID for auto-title generation and lightweight tasks. Empty = use active model. */
    private val _auxModelId = MutableStateFlow(prefs.getString(KEY_AUX_MODEL_ID, "").orEmpty())
    val auxModelId: StateFlow<String> = _auxModelId.asStateFlow()

    private val _auxThinkingMode = MutableStateFlow(
        runCatching {
            AuxThinkingMode.valueOf(prefs.getString(KEY_AUX_THINKING_MODE, AuxThinkingMode.AUTO_MIN.name) ?: AuxThinkingMode.AUTO_MIN.name)
        }.getOrDefault(AuxThinkingMode.AUTO_MIN)
    )
    val auxThinkingMode: StateFlow<AuxThinkingMode> = _auxThinkingMode.asStateFlow()

    private val _autoTitleEnabled = MutableStateFlow(prefs.getBoolean(KEY_AUTO_TITLE_ENABLED, true))
    val autoTitleEnabled: StateFlow<Boolean> = _autoTitleEnabled.asStateFlow()

    private val _chatBackgroundStyle = MutableStateFlow(
        runCatching {
            val raw = prefs.getString(KEY_CHAT_BG_STYLE, ChatBackgroundStyle.FOLLOW_THEME.name)
                ?: ChatBackgroundStyle.FOLLOW_THEME.name
            ChatBackgroundStyle.valueOf(raw)
        }.getOrDefault(ChatBackgroundStyle.FOLLOW_THEME)
    )
    val chatBackgroundStyle: StateFlow<ChatBackgroundStyle> = _chatBackgroundStyle.asStateFlow()

    private val _chatBackgroundImagePath = MutableStateFlow(
        prefs.getString(KEY_CHAT_BG_IMAGE_PATH, "").orEmpty()
    )
    val chatBackgroundImagePath: StateFlow<String> = _chatBackgroundImagePath.asStateFlow()

    private val _chatBackgroundDim = MutableStateFlow(
        prefs.getFloat(KEY_CHAT_BG_DIM, 0.58f).coerceIn(0.15f, 0.85f)
    )
    val chatBackgroundDim: StateFlow<Float> = _chatBackgroundDim.asStateFlow()

    private val _chatBackgroundBlur = MutableStateFlow(
        prefs.getFloat(KEY_CHAT_BG_BLUR, 0f).coerceIn(0f, 20f)
    )
    val chatBackgroundBlur: StateFlow<Float> = _chatBackgroundBlur.asStateFlow()

    private val _searchHistory = MutableStateFlow(loadSearchHistory())
    val searchHistory: StateFlow<List<String>> = _searchHistory.asStateFlow()

    private fun loadSearchHistory(): List<String> {
        val raw = prefs.getString(KEY_SEARCH_HISTORY, "").orEmpty()
        if (raw.isBlank()) return emptyList()
        return raw.split("\u001F").filter { it.isNotBlank() }.take(MAX_SEARCH_HISTORY)
    }

    private fun saveSearchHistory(list: List<String>) {
        val capped = list.take(MAX_SEARCH_HISTORY)
        _searchHistory.value = capped
        prefs.edit().putString(KEY_SEARCH_HISTORY, capped.joinToString("\u001F")).apply()
    }

    fun setThemeMode(mode: ThemeMode) {
        _themeMode.value = mode
        prefs.edit().putString(KEY_THEME_MODE, mode.name).apply()
    }

    fun setDynamicColor(enabled: Boolean) {
        _dynamicColor.value = enabled
        val nextPreset = if (enabled) AppColorPreset.DYNAMIC else {
            if (_colorPreset.value == AppColorPreset.DYNAMIC) AppColorPreset.INDIGO else _colorPreset.value
        }
        _colorPreset.value = nextPreset
        prefs.edit()
            .putBoolean(KEY_DYNAMIC_COLOR, enabled)
            .putString(KEY_COLOR_PRESET, nextPreset.name)
            .apply()
    }

    fun setColorPreset(preset: AppColorPreset) {
        _colorPreset.value = preset
        val isDynamic = preset == AppColorPreset.DYNAMIC
        _dynamicColor.value = isDynamic
        prefs.edit()
            .putString(KEY_COLOR_PRESET, preset.name)
            .putBoolean(KEY_DYNAMIC_COLOR, isDynamic)
            .apply()
    }

    fun setCustomFont(fileName: String, label: String) {
        _customFontFile.value = fileName
        _customFontLabel.value = label
        val id = if (fileName.isNotBlank()) "custom:$fileName" else "system"
        _uiFontId.value = id
        _uiFontLabel.value = label.ifBlank { "系统默认" }
        prefs.edit()
            .putString(KEY_CUSTOM_FONT_FILE, fileName)
            .putString(KEY_CUSTOM_FONT_LABEL, label)
            .putString(KEY_UI_FONT_ID, id)
            .putString(KEY_UI_FONT_LABEL, label.ifBlank { "系统默认" })
            .apply()
    }

    fun clearCustomFont() {
        _customFontFile.value = ""
        _customFontLabel.value = ""
        _uiFontId.value = "system"
        _uiFontLabel.value = "系统默认"
        prefs.edit()
            .remove(KEY_CUSTOM_FONT_FILE)
            .remove(KEY_CUSTOM_FONT_LABEL)
            .putString(KEY_UI_FONT_ID, "system")
            .putString(KEY_UI_FONT_LABEL, "系统默认")
            .apply()
    }

    fun setUiFont(fontId: String, label: String) {
        val cleanId = fontId.ifBlank { "system" }
        val cleanLabel = label.ifBlank { "系统默认" }
        _uiFontId.value = cleanId
        _uiFontLabel.value = cleanLabel
        val editor = prefs.edit()
            .putString(KEY_UI_FONT_ID, cleanId)
            .putString(KEY_UI_FONT_LABEL, cleanLabel)
        if (cleanId.startsWith("custom:")) {
            val file = cleanId.removePrefix("custom:")
            _customFontFile.value = file
            _customFontLabel.value = cleanLabel
            editor.putString(KEY_CUSTOM_FONT_FILE, file)
            editor.putString(KEY_CUSTOM_FONT_LABEL, cleanLabel)
        } else {
            _customFontFile.value = ""
            _customFontLabel.value = ""
            editor.remove(KEY_CUSTOM_FONT_FILE)
            editor.remove(KEY_CUSTOM_FONT_LABEL)
        }
        editor.apply()
    }

    fun setCodeFont(fontId: String, label: String) {
        val cleanId = fontId.ifBlank { "system_mono" }
        val cleanLabel = label.ifBlank { "系统等宽" }
        _codeFontId.value = cleanId
        _codeFontLabel.value = cleanLabel
        prefs.edit()
            .putString(KEY_CODE_FONT_ID, cleanId)
            .putString(KEY_CODE_FONT_LABEL, cleanLabel)
            .apply()
    }

    fun setPanguSpacingEnabled(enabled: Boolean) {
        _panguSpacingEnabled.value = enabled
        prefs.edit().putBoolean(KEY_PANGU_SPACING, enabled).apply()
    }

    fun setPunctuationCompressionEnabled(enabled: Boolean) {
        _punctuationCompressionEnabled.value = enabled
        prefs.edit().putBoolean(KEY_PUNCT_COMPRESSION, enabled).apply()
    }

    fun setCodeLigaturesEnabled(enabled: Boolean) {
        _codeLigaturesEnabled.value = enabled
        prefs.edit().putBoolean(KEY_CODE_LIGATURES, enabled).apply()
    }

    fun setFontOnboardingCompleted(completed: Boolean) {
        _fontOnboardingCompleted.value = completed
        prefs.edit().putBoolean(KEY_FONT_ONBOARDING_DONE, completed).apply()
    }

    fun setFtsIndexVersion(version: Int) {
        _ftsIndexVersion.value = version
        prefs.edit().putInt(KEY_FTS_INDEX_VERSION, version).apply()
    }

    fun setPureBlack(enabled: Boolean) {
        _pureBlack.value = enabled
        prefs.edit().putBoolean(KEY_PURE_BLACK, enabled).apply()
    }

    fun setHaptics(enabled: Boolean) {
        _haptics.value = enabled
        prefs.edit().putBoolean(KEY_HAPTICS, enabled).apply()
    }

    fun setFontScale(scale: Float) {
        val clamped = scale.coerceIn(0.85f, 1.30f)
        _fontScale.value = clamped
        prefs.edit().putFloat(KEY_FONT_SCALE, clamped).apply()
    }

    fun setEnterToSend(enabled: Boolean) {
        _enterToSend.value = enabled
        prefs.edit().putBoolean(KEY_ENTER_TO_SEND, enabled).apply()
    }

    fun setAutoScrollStreaming(enabled: Boolean) {
        _autoScrollStreaming.value = enabled
        prefs.edit().putBoolean(KEY_AUTO_SCROLL, enabled).apply()
    }

    fun setShowUsageBar(enabled: Boolean) {
        _showUsageBar.value = enabled
        prefs.edit().putBoolean(KEY_SHOW_USAGE_BAR, enabled).apply()
    }

    fun setShowDetailedMetrics(enabled: Boolean) {
        _showDetailedMetrics.value = enabled
        prefs.edit().putBoolean(KEY_SHOW_DETAILED_METRICS, enabled).apply()
    }

    fun setContextTurnLimit(limit: Int) {
        val v = limit.coerceAtLeast(0)
        _contextTurnLimit.value = v
        prefs.edit().putInt(KEY_CONTEXT_TURN_LIMIT, v).apply()
    }

    fun setContextTokenLimit(limit: Int) {
        val v = limit.coerceAtLeast(0)
        _contextTokenLimit.value = v
        prefs.edit().putInt(KEY_CONTEXT_TOKEN_LIMIT, v).apply()
    }

    fun setCompactPrompt(prompt: String) {
        val value = prompt.ifBlank { CompactPromptPresets.STANDARD.prompt }
        _compactPrompt.value = value
        prefs.edit().putString(KEY_COMPACT_PROMPT, value).apply()
    }

    fun setAuxModelId(modelPresetId: String) {
        _auxModelId.value = modelPresetId
        prefs.edit().putString(KEY_AUX_MODEL_ID, modelPresetId).apply()
    }

    fun setAuxThinkingMode(mode: AuxThinkingMode) {
        _auxThinkingMode.value = mode
        prefs.edit().putString(KEY_AUX_THINKING_MODE, mode.name).apply()
    }

    fun setAutoTitleEnabled(enabled: Boolean) {
        _autoTitleEnabled.value = enabled
        prefs.edit().putBoolean(KEY_AUTO_TITLE_ENABLED, enabled).apply()
    }

    fun setChatBackgroundStyle(style: ChatBackgroundStyle) {
        _chatBackgroundStyle.value = style
        prefs.edit().putString(KEY_CHAT_BG_STYLE, style.name).apply()
    }

    fun setChatBackgroundImagePath(path: String) {
        _chatBackgroundImagePath.value = path
        prefs.edit().putString(KEY_CHAT_BG_IMAGE_PATH, path).apply()
    }

    fun setChatBackgroundDim(dim: Float) {
        val clamped = dim.coerceIn(0.15f, 0.85f)
        _chatBackgroundDim.value = clamped
        prefs.edit().putFloat(KEY_CHAT_BG_DIM, clamped).apply()
    }

    fun setChatBackgroundBlur(blur: Float) {
        val clamped = blur.coerceIn(0f, 20f)
        _chatBackgroundBlur.value = clamped
        prefs.edit().putFloat(KEY_CHAT_BG_BLUR, clamped).apply()
    }

    fun addSearchHistory(query: String) {
        val cleaned = query.trim()
        if (cleaned.isEmpty()) return
        val next = listOf(cleaned) + _searchHistory.value.filterNot { it.equals(cleaned, ignoreCase = true) }
        saveSearchHistory(next)
    }

    fun removeSearchHistory(query: String) {
        saveSearchHistory(_searchHistory.value.filterNot { it == query })
    }

    fun clearSearchHistory() {
        saveSearchHistory(emptyList())
    }

    fun setWireTraceVacuumVersion(version: Int) {
        _wireTraceVacuumVersion.value = version
        prefs.edit().putInt(KEY_WIRE_TRACE_VACUUM_VERSION, version).apply()
    }

    fun getLearnedThinkingCacheJson(): String = _learnedThinkingCacheJson.value

    fun setLearnedThinkingCacheJson(json: String) {
        _learnedThinkingCacheJson.value = json
        prefs.edit().putString(KEY_LEARNED_THINKING_CACHE, json).apply()
    }

    fun setCacheFriendlyTrimming(enabled: Boolean) {
        _cacheFriendlyTrimming.value = enabled
        prefs.edit().putBoolean(KEY_CACHE_FRIENDLY_TRIMMING, enabled).apply()
    }

    fun setWebSearchMode(mode: String) {
        _webSearchMode.value = mode
        prefs.edit().putString(KEY_WEB_SEARCH_MODE, mode).apply()
    }

    fun setWebSearchEngine(engine: String) {
        _webSearchEngine.value = engine
        prefs.edit().putString(KEY_WEB_SEARCH_ENGINE, engine).apply()
    }

    fun setWebSearchBaseUrl(url: String) {
        val clean = url.trim()
        _webSearchBaseUrl.value = clean
        prefs.edit().putString(KEY_WEB_SEARCH_BASE_URL, clean).apply()
    }

    fun setWebSearchApiKey(key: String) {
        val clean = key.trim()
        _webSearchApiKey.value = clean
        prefs.edit().putString(KEY_WEB_SEARCH_API_KEY, clean).apply()
    }

    fun setWebSearchGoogleCx(cx: String) {
        val clean = cx.trim()
        _webSearchGoogleCx.value = clean
        prefs.edit().putString(KEY_WEB_SEARCH_GOOGLE_CX, clean).apply()
    }

    fun setStreamingAnimStyle(style: StreamingAnimationStyle) {
        _streamingAnimStyle.value = style
        prefs.edit().putString(KEY_STREAMING_ANIM_STYLE, style.name).apply()
    }

    fun setStreamingIndicatorSkin(skin: StreamingIndicatorSkin) {
        _streamingIndicatorSkin.value = skin
        prefs.edit().putString(KEY_STREAMING_INDICATOR_SKIN, skin.name).apply()
    }

    fun setPostStreamScrollMode(mode: PostStreamScrollMode) {
        _postStreamScrollMode.value = mode
        prefs.edit().putString(KEY_POST_STREAM_SCROLL_MODE, mode.name).apply()
    }

    fun setWebSearchMaxResults(max: Int) {
        val clamped = max.coerceIn(3, 10)
        _webSearchMaxResults.value = clamped
        prefs.edit().putInt(KEY_WEB_SEARCH_MAX_RESULTS, clamped).apply()
    }

    fun setWebSearchRewriteQuery(enabled: Boolean) {
        _webSearchRewriteQuery.value = enabled
        prefs.edit().putBoolean(KEY_WEB_SEARCH_REWRITE_QUERY, enabled).apply()
    }

    fun setResearchMaxRounds(rounds: Int) {
        val clamped = rounds.coerceIn(2, 5)
        _researchMaxRounds.value = clamped
        prefs.edit().putInt(KEY_RESEARCH_MAX_ROUNDS, clamped).apply()
    }

    fun setResearchFetchPages(enabled: Boolean) {
        _researchFetchPages.value = enabled
        prefs.edit().putBoolean(KEY_RESEARCH_FETCH_PAGES, enabled).apply()
    }

    fun setResearchUseAuxPlanner(enabled: Boolean) {
        _researchUseAuxPlanner.value = enabled
        prefs.edit().putBoolean(KEY_RESEARCH_USE_AUX_PLANNER, enabled).apply()
    }

    fun setRemoteMcpUrl(url: String) {
        val clean = url.trim()
        _remoteMcpUrl.value = clean
        prefs.edit().putString(KEY_REMOTE_MCP_URL, clean).apply()
    }

    fun setRemoteMcpAuthHeader(auth: String) {
        val clean = auth.trim()
        _remoteMcpAuthHeader.value = clean
        prefs.edit().putString(KEY_REMOTE_MCP_AUTH, clean).apply()
    }

    fun setRemoteMcpToolName(toolName: String) {
        val clean = toolName.trim()
        _remoteMcpToolName.value = clean
        prefs.edit().putString(KEY_REMOTE_MCP_TOOL, clean).apply()
    }

    fun setPaletteStyle(style: M3EPaletteStyle) {
        _paletteStyle.value = style
        prefs.edit().putString(KEY_PALETTE_STYLE, style.name).apply()
    }

    fun setContrastLevel(level: UiContrastLevel) {
        _contrastLevel.value = level
        prefs.edit().putString(KEY_CONTRAST_LEVEL, level.name).apply()
    }

    fun setCustomSeedArgb(argb: Long) {
        _customSeedArgb.value = argb
        prefs.edit().putLong(KEY_CUSTOM_SEED_ARGB, argb).apply()
    }

    fun setDefaultAvatarShape(preset: M3EShapePreset) {
        _defaultAvatarShape.value = preset
        prefs.edit().putString(KEY_DEFAULT_AVATAR_SHAPE, preset.name).apply()
    }

    fun setUiShapeStyle(style: UiShapeStyle) {
        _uiShapeStyle.value = style
        prefs.edit().putString(KEY_UI_SHAPE_STYLE, style.name).apply()
    }

    fun setExpressiveMotion(enabled: Boolean) {
        _expressiveMotion.value = enabled
        prefs.edit().putBoolean(KEY_EXPRESSIVE_MOTION, enabled).apply()
    }

    fun setAssistantDynamicColor(enabled: Boolean) {
        _assistantDynamicColor.value = enabled
        prefs.edit().putBoolean(KEY_ASSISTANT_DYNAMIC_COLOR, enabled).apply()
    }

    fun setAssistantShapeOverride(assistantId: String, preset: M3EShapePreset?) {
        val updated = _assistantShapeOverrides.value.toMutableMap()
        if (preset == null) updated.remove(assistantId) else updated[assistantId] = preset
        _assistantShapeOverrides.value = updated
        val encoded = runCatching {
            Json.encodeToString(updated.mapValues { it.value.name })
        }.getOrDefault("")
        prefs.edit().putString(KEY_ASSISTANT_SHAPE_OVERRIDES, encoded).apply()
    }

    fun setSettingsIconStyle(style: SettingsIconStyle) {
        _settingsIconStyle.value = style
        prefs.edit().putString(KEY_SETTINGS_ICON_STYLE, style.name).apply()
    }

    fun setSettingsUnifiedShape(preset: M3EShapePreset) {
        _settingsUnifiedShape.value = preset
        prefs.edit().putString(KEY_SETTINGS_UNIFIED_SHAPE, preset.name).apply()
    }

    fun setHomeShortcutShape(index: Int, preset: M3EShapePreset) {
        if (index !in 0..3) return
        val updated = _homeShortcutShapes.value.toMutableList()
        while (updated.size < 4) updated.add(DEFAULT_HOME_SHORTCUT_SHAPES[updated.size])
        updated[index] = preset
        _homeShortcutShapes.value = updated.toList()
        val encoded = updated.joinToString(",") { it.name }
        prefs.edit().putString(KEY_HOME_SHORTCUT_SHAPES, encoded).apply()
    }

    private fun decodeHomeShortcutShapes(raw: String): List<M3EShapePreset> {
        if (raw.isBlank()) return DEFAULT_HOME_SHORTCUT_SHAPES
        val parts = raw.split(",").mapNotNull { name ->
            runCatching { M3EShapePreset.valueOf(name.trim()) }.getOrNull()
        }
        return if (parts.size == 4) parts else DEFAULT_HOME_SHORTCUT_SHAPES
    }

    fun setHomeShortcuts(items: List<HomeShortcutId>) {
        val cleaned = items.distinct().take(8).ifEmpty { DEFAULT_HOME_SHORTCUT_IDS }
        _homeShortcuts.value = cleaned
        prefs.edit().putString(KEY_HOME_SHORTCUT_IDS, cleaned.joinToString(",") { it.name }).apply()
    }

    fun setHomeShortcutLayout(layout: HomeShortcutLayout) {
        _homeShortcutLayout.value = layout
        prefs.edit().putString(KEY_HOME_SHORTCUT_LAYOUT, layout.name).apply()
    }

    fun setShortcutShape(id: HomeShortcutId, preset: M3EShapePreset) {
        val updated = _homeShortcutShapeMap.value.toMutableMap()
        updated[id] = preset
        _homeShortcutShapeMap.value = updated
        val encoded = runCatching {
            Json.encodeToString(updated.mapKeys { it.key.name }.mapValues { it.value.name })
        }.getOrDefault("")
        prefs.edit().putString(KEY_HOME_SHORTCUT_SHAPE_MAP, encoded).apply()
    }

    fun cycleShortcutShape(id: HomeShortcutId): M3EShapePreset {
        val current = _homeShortcutShapeMap.value[id] ?: id.defaultShape
        val all = M3EShapePreset.entries
        val next = all[(all.indexOf(current) + 1) % all.size]
        setShortcutShape(id, next)
        return next
    }

    private fun decodeHomeShortcuts(raw: String): List<HomeShortcutId> {
        if (raw.isBlank()) return DEFAULT_HOME_SHORTCUT_IDS
        val parsed = raw.split(",").mapNotNull { name ->
            runCatching { HomeShortcutId.valueOf(name.trim()) }.getOrNull()
        }.distinct().take(8)
        return parsed.ifEmpty { DEFAULT_HOME_SHORTCUT_IDS }
    }

    private fun decodeShortcutShapeMap(raw: String): Map<HomeShortcutId, M3EShapePreset> {
        val base = HomeShortcutId.entries.associateWith { it.defaultShape }.toMutableMap()
        // Migrate legacy 4-slot shapes if map has not been written yet
        if (raw.isBlank()) {
            val legacy = _homeShortcutShapes.value
            DEFAULT_HOME_SHORTCUT_IDS.forEachIndexed { idx, id ->
                legacy.getOrNull(idx)?.let { base[id] = it }
            }
            return base
        }
        runCatching {
            Json.decodeFromString<Map<String, String>>(raw).forEach { (k, v) ->
                val id = runCatching { HomeShortcutId.valueOf(k) }.getOrNull()
                val shape = runCatching { M3EShapePreset.valueOf(v) }.getOrNull()
                if (id != null && shape != null) base[id] = shape
            }
        }
        return base
    }

    private fun decodeShapeOverrides(raw: String): Map<String, M3EShapePreset> {
        if (raw.isBlank()) return emptyMap()
        return runCatching {
            Json.decodeFromString<Map<String, String>>(raw).mapNotNull { (k, v) ->
                runCatching { M3EShapePreset.valueOf(v) }.getOrNull()?.let { k to it }
            }.toMap()
        }.getOrDefault(emptyMap())
    }

    fun snapshotOcbPrefs(): dev.onlychat.app.data.backup.OcbPrefsRecord =
        dev.onlychat.app.data.backup.OcbPrefsRecord(
            themeMode = _themeMode.value.name,
            colorPreset = _colorPreset.value.name,
            uiFontId = _uiFontId.value,
            uiFontLabel = _uiFontLabel.value,
            codeFontId = _codeFontId.value,
            codeFontLabel = _codeFontLabel.value,
            panguSpacingEnabled = _panguSpacingEnabled.value,
            punctuationCompressionEnabled = _punctuationCompressionEnabled.value,
            codeLigaturesEnabled = _codeLigaturesEnabled.value,
            pureBlack = _pureBlack.value,
            haptics = _haptics.value,
            fontScale = _fontScale.value,
            enterToSend = _enterToSend.value,
            autoScrollStreaming = _autoScrollStreaming.value,
            showUsageBar = _showUsageBar.value,
            showDetailedMetrics = _showDetailedMetrics.value,
            contextTurnLimit = _contextTurnLimit.value,
            contextTokenLimit = _contextTokenLimit.value,
            compactPrompt = _compactPrompt.value,
            auxThinkingMode = _auxThinkingMode.value.name,
            autoTitleEnabled = _autoTitleEnabled.value,
            chatBackgroundStyle = _chatBackgroundStyle.value.name,
            chatBackgroundDim = _chatBackgroundDim.value,
            chatBackgroundBlur = _chatBackgroundBlur.value
        )

    fun applyOcbPrefs(record: dev.onlychat.app.data.backup.OcbPrefsRecord) {
        runCatching { ThemeMode.valueOf(record.themeMode) }.getOrNull()?.let(::setThemeMode)
        runCatching { AppColorPreset.valueOf(record.colorPreset) }.getOrNull()?.let(::setColorPreset)
        setUiFont(record.uiFontId, record.uiFontLabel)
        setCodeFont(record.codeFontId, record.codeFontLabel)
        setPanguSpacingEnabled(record.panguSpacingEnabled)
        setPunctuationCompressionEnabled(record.punctuationCompressionEnabled)
        setCodeLigaturesEnabled(record.codeLigaturesEnabled)
        setPureBlack(record.pureBlack)
        setHaptics(record.haptics)
        setFontScale(record.fontScale)
        setEnterToSend(record.enterToSend)
        setAutoScrollStreaming(record.autoScrollStreaming)
        setShowUsageBar(record.showUsageBar)
        setShowDetailedMetrics(record.showDetailedMetrics)
        setContextTurnLimit(record.contextTurnLimit)
        setContextTokenLimit(record.contextTokenLimit)
        if (record.compactPrompt.isNotBlank()) setCompactPrompt(record.compactPrompt)
        runCatching { AuxThinkingMode.valueOf(record.auxThinkingMode) }.getOrNull()?.let(::setAuxThinkingMode)
        setAutoTitleEnabled(record.autoTitleEnabled)
        runCatching { ChatBackgroundStyle.valueOf(record.chatBackgroundStyle) }.getOrNull()?.let(::setChatBackgroundStyle)
        setChatBackgroundDim(record.chatBackgroundDim)
        setChatBackgroundBlur(record.chatBackgroundBlur)
    }

    private companion object {
        const val MAX_SEARCH_HISTORY = 10
        const val KEY_THEME_MODE = "theme_mode"
        const val KEY_DYNAMIC_COLOR = "dynamic_color"
        const val KEY_COLOR_PRESET = "color_preset"
        const val KEY_CUSTOM_FONT_FILE = "custom_font_file"
        const val KEY_CUSTOM_FONT_LABEL = "custom_font_label"
        const val KEY_UI_FONT_ID = "ui_font_id"
        const val KEY_UI_FONT_LABEL = "ui_font_label"
        const val KEY_CODE_FONT_ID = "code_font_id"
        const val KEY_CODE_FONT_LABEL = "code_font_label"
        const val KEY_PANGU_SPACING = "pangu_spacing_enabled"
        const val KEY_PUNCT_COMPRESSION = "punctuation_compression_enabled"
        const val KEY_CODE_LIGATURES = "code_ligatures_enabled"
        const val KEY_FONT_ONBOARDING_DONE = "font_onboarding_completed"
        const val KEY_FTS_INDEX_VERSION = "fts_index_version"
        const val KEY_WIRE_TRACE_VACUUM_VERSION = "wire_trace_vacuum_version"
        const val KEY_LEARNED_THINKING_CACHE = "learned_thinking_cache_json"
        const val KEY_PURE_BLACK = "pure_black"
        const val KEY_HAPTICS = "haptics"
        const val KEY_FONT_SCALE = "font_scale"
        const val KEY_ENTER_TO_SEND = "enter_to_send"
        const val KEY_AUTO_SCROLL = "auto_scroll_streaming"
        const val KEY_STREAMING_ANIM_STYLE = "streaming_anim_style"
        const val KEY_STREAMING_INDICATOR_SKIN = "streaming_indicator_skin"
        const val KEY_POST_STREAM_SCROLL_MODE = "post_stream_scroll_mode"
        const val KEY_SHOW_USAGE_BAR = "show_usage_bar"
        const val KEY_SHOW_DETAILED_METRICS = "show_detailed_metrics"
        const val KEY_CONTEXT_TURN_LIMIT = "context_turn_limit"
        const val KEY_CONTEXT_TOKEN_LIMIT = "context_token_limit"
        const val KEY_CACHE_FRIENDLY_TRIMMING = "cache_friendly_trimming"
        const val KEY_WEB_SEARCH_MODE = "web_search_mode"
        const val KEY_WEB_SEARCH_ENGINE = "web_search_engine"
        const val KEY_WEB_SEARCH_BASE_URL = "web_search_base_url"
        const val KEY_WEB_SEARCH_API_KEY = "web_search_api_key"
        const val KEY_WEB_SEARCH_GOOGLE_CX = "web_search_google_cx"
        const val KEY_WEB_SEARCH_MAX_RESULTS = "web_search_max_results"
        const val KEY_WEB_SEARCH_REWRITE_QUERY = "web_search_rewrite_query"
        const val KEY_RESEARCH_MAX_ROUNDS = "research_max_rounds"
        const val KEY_RESEARCH_FETCH_PAGES = "research_fetch_pages"
        const val KEY_RESEARCH_USE_AUX_PLANNER = "research_use_aux_planner"
        const val KEY_REMOTE_MCP_URL = "remote_mcp_url"
        const val KEY_REMOTE_MCP_AUTH = "remote_mcp_auth_header"
        const val KEY_REMOTE_MCP_TOOL = "remote_mcp_tool_name"
        const val KEY_COMPACT_PROMPT = "compact_prompt"
        const val KEY_AUX_MODEL_ID = "aux_model_id"
        const val KEY_AUX_THINKING_MODE = "aux_thinking_mode"
        const val KEY_AUTO_TITLE_ENABLED = "auto_title_enabled"
        const val KEY_CHAT_BG_STYLE = "chat_bg_style"
        const val KEY_CHAT_BG_IMAGE_PATH = "chat_bg_image_path"
        const val KEY_CHAT_BG_DIM = "chat_bg_dim"
        const val KEY_CHAT_BG_BLUR = "chat_bg_blur"
        const val KEY_SEARCH_HISTORY = "search_history"
        const val KEY_PALETTE_STYLE = "m3e_palette_style"
        const val KEY_CONTRAST_LEVEL = "m3e_contrast_level"
        const val KEY_CUSTOM_SEED_ARGB = "m3e_custom_seed_argb"
        const val KEY_DEFAULT_AVATAR_SHAPE = "m3e_default_avatar_shape"
        const val KEY_UI_SHAPE_STYLE = "m3e_ui_shape_style"
        const val KEY_EXPRESSIVE_MOTION = "m3e_expressive_motion"
        const val KEY_ASSISTANT_DYNAMIC_COLOR = "m3e_assistant_dynamic_color"
        const val KEY_ASSISTANT_SHAPE_OVERRIDES = "m3e_assistant_shape_overrides"
        const val KEY_SETTINGS_ICON_STYLE = "m3e_settings_icon_style"
        const val KEY_SETTINGS_UNIFIED_SHAPE = "m3e_settings_unified_shape"
        const val KEY_HOME_SHORTCUT_SHAPES = "m3e_home_shortcut_shapes"
        const val KEY_HOME_SHORTCUT_IDS = "m3e_home_shortcut_ids"
        const val KEY_HOME_SHORTCUT_LAYOUT = "m3e_home_shortcut_layout"
        const val KEY_HOME_SHORTCUT_SHAPE_MAP = "m3e_home_shortcut_shape_map"
        val DEFAULT_HOME_SHORTCUT_IDS = listOf(
            HomeShortcutId.PROVIDERS,
            HomeShortcutId.ASSISTANTS,
            HomeShortcutId.STATS,
            HomeShortcutId.SETTINGS
        )
        val DEFAULT_HOME_SHORTCUT_SHAPES = listOf(
            M3EShapePreset.CLOVER_4,
            M3EShapePreset.COOKIE_9,
            M3EShapePreset.ARCH,
            M3EShapePreset.SOFT_BURST
        )
    }
}
