package dev.onlychat.app.ui.settings

/**
 * In-memory instant search registry for all Settings items across the 7 categorized pages.
 * Matches Chinese titles/subtitles, English/API terms, aliases, and pinyin initials.
 */
data class SettingsSearchEntry(
    val id: String,
    val title: String,
    val subtitle: String,
    val categoryTitle: String,
    val route: String,
    val focusKey: String,
    val keywords: List<String> = emptyList()
)

object SettingsRoutes {
    const val HUB = "settings"
    const val MODELS = "settings/models"
    const val APPEARANCE = "settings/appearance"
    const val CHAT_CONTEXT = "settings/chat_context"
    const val DISPLAY_DEBUG = "settings/display_debug"
    const val DATA_INDEX = "settings/data_index"
    const val REMOTE_SYNC = "settings/remote_sync"
    const val USAGE_STATS = "settings/usage_stats"
    const val ABOUT = "settings/about"
    const val ASSISTANTS = "assistants"
    const val PROVIDERS = "providers"
    const val IMPORT = "import"
    const val FONT_ONBOARDING = "font_onboarding"

    fun withFocus(baseRoute: String, focusKey: String?): String {
        if (focusKey.isNullOrBlank()) return baseRoute
        return "$baseRoute?focus=$focusKey"
    }
}

object SettingsRegistry {
    val ALL: List<SettingsSearchEntry> = listOf(
        // 1. 模型与服务商
        SettingsSearchEntry(
            id = "providers",
            title = "服务商与模型",
            subtitle = "管理 API Key、基础地址、模型拉取与收藏",
            categoryTitle = "模型与服务商",
            route = SettingsRoutes.MODELS,
            focusKey = "providers",
            keywords = listOf("api", "key", "provider", "openrouter", "nanogpt", "gemini", "google", "ai studio", "model", "fws", "mx", "my")
        ),
        SettingsSearchEntry(
            id = "aux_model",
            title = "辅助快速模型",
            subtitle = "指定用于自动标题与角色简介的廉价快速模型",
            categoryTitle = "模型与服务商",
            route = SettingsRoutes.MODELS,
            focusKey = "aux_model",
            keywords = listOf("aux", "fast", "cheap", "title", "fzmx", "zhmx", "bt", "辅助", "杂活", "标题")
        ),
        SettingsSearchEntry(
            id = "aux_thinking",
            title = "辅助模型思考档位与测试",
            subtitle = "自动最低 / 关闭思考 / 低思考 / 默认不传",
            categoryTitle = "模型与服务商",
            route = SettingsRoutes.MODELS,
            focusKey = "aux_thinking",
            keywords = listOf("thinking", "reasoning", "low", "off", "test", "sk", "cs", "思考", "连通", "测试")
        ),
        SettingsSearchEntry(
            id = "reset_min_thinking",
            title = "重置自动最低思考缓存",
            subtitle = "清除各模型已自动探测的最低思考档位记录",
            categoryTitle = "模型与服务商",
            route = SettingsRoutes.MODELS,
            focusKey = "reset_min_thinking",
            keywords = listOf("reset", "cache", "thinking", "czsk", "思考缓存", "重置")
        ),

        // 2. 角色与提示词
        SettingsSearchEntry(
            id = "assistants",
            title = "角色与提示词模块",
            subtitle = "管理角色预设、可复用模块与排版协议",
            categoryTitle = "角色与提示词",
            route = SettingsRoutes.ASSISTANTS,
            focusKey = "",
            keywords = listOf("role", "assistant", "persona", "prompt", "module", "tavern", "callout", "js", "tsc", "角色", "提示词", "酒馆", "模块")
        ),

        // 3. 外观与排版
        SettingsSearchEntry(
            id = "theme_mode",
            title = "主题模式",
            subtitle = "跟随系统 / 浅色 / 深色",
            categoryTitle = "外观与排版",
            route = SettingsRoutes.APPEARANCE,
            focusKey = "theme_mode",
            keywords = listOf("theme", "light", "dark", "system", "zt", "ss", "qs", "浅色", "深色", "夜间")
        ),
        SettingsSearchEntry(
            id = "color_preset",
            title = "配色方案",
            subtitle = "动态取色与多套低饱和护眼预设",
            categoryTitle = "外观与排版",
            route = SettingsRoutes.APPEARANCE,
            focusKey = "color_preset",
            keywords = listOf("color", "dynamic", "palette", "material you", "ps", "dtqs", "配色", "动态取色", "颜色")
        ),
        SettingsSearchEntry(
            id = "chat_bg",
            title = "聊天阅读背景",
            subtitle = "纯黑、纸墨高对比、护眼墨灰与自定义图片",
            categoryTitle = "外观与排版",
            route = SettingsRoutes.APPEARANCE,
            focusKey = "chat_bg",
            keywords = listOf("background", "wallpaper", "image", "blur", "dim", "oled", "bj", "tp", "纸墨", "护眼", "背景", "模糊", "遮罩")
        ),
        SettingsSearchEntry(
            id = "pure_black",
            title = "纯黑背景（OLED）",
            subtitle = "深色模式下使用纯粹黑色界面底色",
            categoryTitle = "外观与排版",
            route = SettingsRoutes.APPEARANCE,
            focusKey = "pure_black",
            keywords = listOf("oled", "amoled", "black", "ch", "纯黑")
        ),
        SettingsSearchEntry(
            id = "fonts",
            title = "双轨现代字体（正文与代码）",
            subtitle = "更纱黑体 Sarasa / 思源 / 文泉驿 / 本地导入",
            categoryTitle = "外观与排版",
            route = SettingsRoutes.APPEARANCE,
            focusKey = "fonts",
            keywords = listOf("font", "sarasa", "noto", "source han", "wqy", "mono", "ttf", "otf", "zt", "gsh", "sy", "wqy", "字体", "更纱", "思源", "文泉驿", "等宽")
        ),
        SettingsSearchEntry(
            id = "font_onboarding",
            title = "重新打开字体与排版引导",
            subtitle = "查看现代排版预览并下载官方字体套装",
            categoryTitle = "外观与排版",
            route = SettingsRoutes.APPEARANCE,
            focusKey = "font_onboarding",
            keywords = listOf("onboarding", "guide", "wizard", "zt", "yd", "引导", "向导")
        ),
        SettingsSearchEntry(
            id = "font_scale",
            title = "全局字体大小",
            subtitle = "按百分比缩放全应用文字大小（85% ~ 130%）",
            categoryTitle = "外观与排版",
            route = SettingsRoutes.APPEARANCE,
            focusKey = "font_scale",
            keywords = listOf("size", "scale", "zoom", "zh", "dx", "字号", "大小", "缩放")
        ),
        SettingsSearchEntry(
            id = "pangu_spacing",
            title = "盘古之白（纯视觉）",
            subtitle = "中西文与数字间自动留白，绝不污染复制文本",
            categoryTitle = "外观与排版",
            route = SettingsRoutes.APPEARANCE,
            focusKey = "pangu_spacing",
            keywords = listOf("pangu", "spacing", "cjk", "copywriting", "pgzb", "kb", "盘古", "留白", "排版")
        ),
        SettingsSearchEntry(
            id = "punct_compression",
            title = "标点挤压（OpenType chws）",
            subtitle = "优化连续全角标点与行尾标点间距",
            categoryTitle = "外观与排版",
            route = SettingsRoutes.APPEARANCE,
            focusKey = "punct_compression",
            keywords = listOf("punctuation", "chws", "halt", "opentype", "bdjy", "标点", "挤压")
        ),
        SettingsSearchEntry(
            id = "code_ligatures",
            title = "代码连字（calt / liga）",
            subtitle = "在 Sarasa Mono 等支持字体中合并编程符号",
            categoryTitle = "外观与排版",
            route = SettingsRoutes.APPEARANCE,
            focusKey = "code_ligatures",
            keywords = listOf("ligature", "calt", "liga", "code", "dmlz", "连字", "代码")
        ),
        SettingsSearchEntry(
            id = "haptics",
            title = "触感反馈",
            subtitle = "发送、滑块、切换与长按震动反馈",
            categoryTitle = "外观与排版",
            route = SettingsRoutes.APPEARANCE,
            focusKey = "haptics",
            keywords = listOf("haptic", "vibration", "zd", "cg", "震动", "触感")
        ),

        // 4. 对话与上下文
        SettingsSearchEntry(
            id = "enter_to_send",
            title = "回车直接发送",
            subtitle = "键盘发送键立即发出消息（适合外接键盘）",
            categoryTitle = "对话与上下文",
            route = SettingsRoutes.CHAT_CONTEXT,
            focusKey = "enter_to_send",
            keywords = listOf("enter", "send", "keyboard", "hc", "fs", "回车", "发送")
        ),
        SettingsSearchEntry(
            id = "auto_scroll",
            title = "流式输出自动跟随",
            subtitle = "生成时保持贴底，触碰或上滑立即停止自动跟随",
            categoryTitle = "对话与上下文",
            route = SettingsRoutes.CHAT_CONTEXT,
            focusKey = "auto_scroll",
            keywords = listOf("scroll", "stream", "follow", "ls", "gd", "跟随", "滚动", "流式")
        ),
        SettingsSearchEntry(
            id = "streaming_skin",
            title = "思考与流式指示器小皮肤",
            subtitle = "模型图标旋转 / 品牌星芒呼吸 / 轨道光环 / 三点波浪 / 终端光标",
            categoryTitle = "对话与上下文",
            route = SettingsRoutes.CHAT_CONTEXT,
            focusKey = "streaming_skin",
            keywords = listOf("skin", "indicator", "spin", "pulse", "cursor", "logo", "thinking", "pf", "tb", "皮肤", "小皮肤", "指示器", "旋转", "图标", "思考")
        ),
        SettingsSearchEntry(
            id = "streaming_anim",
            title = "正文流式吐字方式",
            subtitle = "平滑打字机 / 柔光渐显 / 即时直出（独立于图标皮肤）",
            categoryTitle = "对话与上下文",
            route = SettingsRoutes.CHAT_CONTEXT,
            focusKey = "streaming_anim",
            keywords = listOf("animation", "typewriter", "fade", "instant", "dh", "dx", "动画", "动效", "打字机", "吐字", "直出")
        ),
        SettingsSearchEntry(
            id = "post_stream_scroll",
            title = "输出完成后滚动",
            subtitle = "选择停留在底部、自动回到本条回复顶端或原地停留",
            categoryTitle = "对话与上下文",
            route = SettingsRoutes.CHAT_CONTEXT,
            focusKey = "post_stream_scroll",
            keywords = listOf("scroll", "top", "bottom", "finish", "dd", "gd", "顶端", "顶部", "回顶", "滚动")
        ),
        SettingsSearchEntry(
            id = "auto_title",
            title = "自动生成对话标题",
            subtitle = "首轮回复结束后总结简短中文标题",
            categoryTitle = "对话与上下文",
            route = SettingsRoutes.CHAT_CONTEXT,
            focusKey = "auto_title",
            keywords = listOf("title", "auto", "bt", "zd", "标题")
        ),
        SettingsSearchEntry(
            id = "context_turn_limit",
            title = "默认历史轮数上限",
            subtitle = "限制每次请求携带的最近对话轮数",
            categoryTitle = "对话与上下文",
            route = SettingsRoutes.CHAT_CONTEXT,
            focusKey = "context_turn_limit",
            keywords = listOf("context", "turn", "limit", "history", "ls", "sxw", "轮数", "上下文")
        ),
        SettingsSearchEntry(
            id = "context_token_limit",
            title = "上下文大小上限（估算 Token）",
            subtitle = "按估算 Token 数裁剪过早的历史消息",
            categoryTitle = "对话与上下文",
            route = SettingsRoutes.CHAT_CONTEXT,
            focusKey = "context_token_limit",
            keywords = listOf("token", "context", "window", "limit", "dx", "sxw", "大小", "窗口")
        ),
        SettingsSearchEntry(
            id = "cache_friendly_trimming",
            title = "缓存友好阶梯裁剪",
            subtitle = "按批次裁剪历史轮数，保护 Prompt Cache 前缀稳定",
            categoryTitle = "对话与上下文",
            route = SettingsRoutes.CHAT_CONTEXT,
            focusKey = "cache_friendly_trimming",
            keywords = listOf("cache", "prompt cache", "kv", "trim", "hc", "缓存", "裁剪", "前缀")
        ),
        SettingsSearchEntry(
            id = "web_search_config",
            title = "联网搜索与深度研究（Google / 远程 MCP）",
            subtitle = "配置 Google Grounding / Google CSE / Serper / 远程研究 MCP / Wikipedia 等检索后端",
            categoryTitle = "对话与上下文",
            route = SettingsRoutes.CHAT_CONTEXT,
            focusKey = "web_search_config",
            keywords = listOf("search", "web", "google", "cse", "serper", "grounding", "mcp", "research", "duckduckgo", "wikipedia", "searxng", "tavily", "exa", "brave", "bocha", "lwss", "yj", "谷歌", "联网", "搜索", "研究", "深度研究", "远程", "博查")
        ),
        SettingsSearchEntry(
            id = "compact_prompt",
            title = "上下文压缩提示词",
            subtitle = "自定义摘要模板（标准 / 技术 / 剧情）",
            categoryTitle = "对话与上下文",
            route = SettingsRoutes.CHAT_CONTEXT,
            focusKey = "compact_prompt",
            keywords = listOf("compact", "summary", "prompt", "ys", "zy", "压缩", "摘要")
        ),

        // 5. 信息与调试显示
        SettingsSearchEntry(
            id = "usage_bar",
            title = "显示用量与缓存栏",
            subtitle = "默认展示上传 ↑ / 缓存 / 下载 ↓ Token 数",
            categoryTitle = "信息与调试显示",
            route = SettingsRoutes.DISPLAY_DEBUG,
            focusKey = "usage_bar",
            keywords = listOf("usage", "token", "cache", "bar", "yl", "hc", "用量", "缓存", "额度")
        ),
        SettingsSearchEntry(
            id = "detailed_metrics",
            title = "显示扩展指标",
            subtitle = "额外展示实际路由节点、首字延迟与总耗时",
            categoryTitle = "信息与调试显示",
            route = SettingsRoutes.DISPLAY_DEBUG,
            focusKey = "detailed_metrics",
            keywords = listOf("metrics", "ttft", "latency", "provider", "route", "wire", "zb", "ys", "耗时", "节点", "路由", "指标")
        ),

        // 6. 数据与搜索索引 / 远端同步
        SettingsSearchEntry(
            id = "remote_sync",
            title = "远端同步（WebDAV / S3 / Syncthing）",
            subtitle = "配置零知识端到端加密跨设备增量同步",
            categoryTitle = "远端同步",
            route = SettingsRoutes.REMOTE_SYNC,
            focusKey = "remote_sync",
            keywords = listOf("sync", "webdav", "s3", "r2", "cloudflare", "syncthing", "cloud", "tb", "远端", "同步", "云")
        ),
        SettingsSearchEntry(
            id = "sync_now",
            title = "立即同步",
            subtitle = "测试连接并立即执行一次增量远端同步",
            categoryTitle = "远端同步",
            route = SettingsRoutes.REMOTE_SYNC,
            focusKey = "sync_now",
            keywords = listOf("sync", "now", "push", "pull", "ljtb", "立即同步")
        ),
        SettingsSearchEntry(
            id = "sync_auto",
            title = "后台自动增量同步",
            subtitle = "WorkManager 防抖冷却与仅 Wi-Fi 约束",
            categoryTitle = "远端同步",
            route = SettingsRoutes.REMOTE_SYNC,
            focusKey = "sync_auto",
            keywords = listOf("auto", "sync", "workmanager", "wifi", "zdtb", "自动同步")
        ),
        SettingsSearchEntry(
            id = "usage_stats",
            title = "使用统计",
            subtitle = "查看对话数、Token 消耗、近 7 日活跃与常用模型排行",
            categoryTitle = "数据与搜索索引",
            route = SettingsRoutes.USAGE_STATS,
            focusKey = "",
            keywords = listOf("stats", "usage", "token", "analytics", "chart", "tj", "sy", "统计", "用量", "排行")
        ),
        SettingsSearchEntry(
            id = "ocb_export",
            title = "导出 OnlyChat 备份（OCB v2）",
            subtitle = "流式导出 .onlychat.ocbe 加密或 .onlychat.zip 明文备份",
            categoryTitle = "数据与搜索索引",
            route = SettingsRoutes.DATA_INDEX,
            focusKey = "ocb_export",
            keywords = listOf("export", "backup", "ocb", "ocbe", "encrypt", "argon2", "dc", "bf", "jm", "导出", "备份", "加密")
        ),
        SettingsSearchEntry(
            id = "ocb_restore",
            title = "恢复 OnlyChat 备份",
            subtitle = "校验 SHA-256 并单事务原子恢复 .onlychat.ocbe / .zip",
            categoryTitle = "数据与搜索索引",
            route = SettingsRoutes.DATA_INDEX,
            focusKey = "ocb_restore",
            keywords = listOf("restore", "import", "ocb", "ocbe", "backup", "hf", "dr", "bf", "恢复", "还原", "备份")
        ),
        SettingsSearchEntry(
            id = "import_history",
            title = "导入历史记录",
            subtitle = "流式导入 Cherry Studio 与 RikkaHub 备份",
            categoryTitle = "数据与搜索索引",
            route = SettingsRoutes.DATA_INDEX,
            focusKey = "import_history",
            keywords = listOf("import", "backup", "cherry", "rikkahub", "zip", "dr", "bf", "导入", "备份")
        ),
        SettingsSearchEntry(
            id = "fts_index",
            title = "FTS5 搜索索引与重建",
            subtitle = "查看原生 SQLite FTS5 索引进度并一键重建",
            categoryTitle = "数据与搜索索引",
            route = SettingsRoutes.DATA_INDEX,
            focusKey = "fts_index",
            keywords = listOf("fts", "fts5", "sqlite", "index", "search", "rebuild", "sy", "ss", "cj", "索引", "搜索", "重建")
        ),
        SettingsSearchEntry(
            id = "cache_manage",
            title = "字体与附件缓存管理",
            subtitle = "查看占用空间并清理未使用的缓存文件",
            categoryTitle = "数据与搜索索引",
            route = SettingsRoutes.DATA_INDEX,
            focusKey = "cache_manage",
            keywords = listOf("cache", "storage", "clean", "font", "attachment", "hc", "ql", "缓存", "空间", "清理")
        ),
        SettingsSearchEntry(
            id = "db_vacuum",
            title = "清理数据库残留页 (VACUUM)",
            subtitle = "物理擦除旧版请求日志空闲页并整理数据库",
            categoryTitle = "数据与搜索索引",
            route = SettingsRoutes.DATA_INDEX,
            focusKey = "db_vacuum",
            keywords = listOf("vacuum", "sqlite", "wal", "checkpoint", "clean", "wipe", "security", "sjk", "ql", "数据库", "清理", "擦除", "残留")
        ),

        // 7. 关于与许可
        SettingsSearchEntry(
            id = "version",
            title = "版本信息",
            subtitle = "OnlyChat 版本号与构建信息",
            categoryTitle = "关于与许可",
            route = SettingsRoutes.ABOUT,
            focusKey = "version",
            keywords = listOf("version", "about", "bb", "gy", "版本", "关于")
        ),
        SettingsSearchEntry(
            id = "license",
            title = "开源协议与字体授权",
            subtitle = "GNU AGPL-3.0-or-later 与 SIL OFL 字体清单",
            categoryTitle = "关于与许可",
            route = SettingsRoutes.ABOUT,
            focusKey = "license",
            keywords = listOf("license", "agpl", "gpl", "ofl", "foss", "xk", "xy", "开源", "协议", "授权")
        )
    )

    fun filter(query: String): List<SettingsSearchEntry> {
        val cleaned = query.trim().lowercase()
        if (cleaned.isEmpty()) return emptyList()
        val parts = cleaned.split(Regex("\\s+")).filter { it.isNotEmpty() }
        return ALL.filter { entry ->
            val haystack = buildString {
                append(entry.title.lowercase()).append(' ')
                append(entry.subtitle.lowercase()).append(' ')
                append(entry.categoryTitle.lowercase()).append(' ')
                entry.keywords.forEach { append(it.lowercase()).append(' ') }
            }
            parts.all { p -> haystack.contains(p) }
        }
    }
}
