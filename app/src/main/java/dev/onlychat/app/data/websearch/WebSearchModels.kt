package dev.onlychat.app.data.websearch

import dev.onlychat.app.data.model.CitationSource

enum class WebSearchMode(val label: String, val shortLabel: String, val description: String) {
    OFF("关闭", "搜索关", "不执行联网搜索"),
    PROVIDER_NATIVE("平台原生", "原生搜索", "使用 Google / OpenRouter / NanoGPT 原生联网能力"),
    APP_BUILTIN("单次搜索", "单次搜索", "由应用前置单次检索并将参考来源注入本轮消息，兼容全部模型且不破坏缓存"),
    DEEP_RESEARCH("深度研究", "深度研究", "隔离的多步连续搜索与交叉验证流水线，支持 Google 检索或单个远程研究 MCP")
}

enum class WebSearchEngine(
    val label: String,
    val defaultBaseUrl: String,
    val requiresApiKey: Boolean,
    val description: String
) {
    GOOGLE_GROUNDING(
        label = "Google 搜索 (AI Studio)",
        defaultBaseUrl = "https://generativelanguage.googleapis.com/v1beta",
        requiresApiKey = false,
        description = "直接复用已配置的 Google AI Studio 密钥，通过官方 Gemini Google Search Grounding 获取真实 Google 实时结果与来源链接，零验证码，可喂给任意主模型"
    ),
    GOOGLE_CSE(
        label = "Google CSE (官方 API)",
        defaultBaseUrl = "https://www.googleapis.com/customsearch/v1",
        requiresApiKey = true,
        description = "Google Programmable Search 官方 JSON API（需填写 API Key 与搜索引擎 ID cx，每日免费 100 次）"
    ),
    SERPER(
        label = "Serper (Google SERP)",
        defaultBaseUrl = "https://google.serper.dev/search",
        requiresApiKey = true,
        description = "直出 Google 网页搜索结果、知识图谱与精选摘要，稳定快速（注册送 2500 次）"
    ),
    REMOTE_MCP(
        label = "远程研究 MCP",
        defaultBaseUrl = "https://mcp.exa.ai/mcp",
        requiresApiKey = false,
        description = "连接单个远程 Streamable HTTP MCP 搜索端点（如 Exa 公共 MCP 或自建搜索 MCP），仅限只读研究，绝不执行本地工具"
    ),
    WIKIPEDIA(
        label = "Wikipedia (免 Key)",
        defaultBaseUrl = "https://zh.wikipedia.org/w/api.php",
        requiresApiKey = false,
        description = "官方开放 JSON 接口，零门槛稳定查百科与技术词条（自动按中英文切换站点）"
    ),
    SEARXNG(
        label = "SearXNG (自建)",
        defaultBaseUrl = "https://searx.be",
        requiresApiKey = false,
        description = "开源元搜索引擎，填写自建或公共实例地址（需开启 JSON 输出），无需 API Key"
    ),
    TAVILY(
        label = "Tavily",
        defaultBaseUrl = "https://api.tavily.com/search",
        requiresApiKey = true,
        description = "专为 LLM 研究优化，返回高密度干净正文摘要"
    ),
    EXA(
        label = "Exa API",
        defaultBaseUrl = "https://api.exa.ai/search",
        requiresApiKey = true,
        description = "语义检索 API，适合学术论文、技术文档与深度研究"
    ),
    BRAVE(
        label = "Brave Search",
        defaultBaseUrl = "https://api.search.brave.com/res/v1/web/search",
        requiresApiKey = true,
        description = "独立网页索引，隐私友好"
    ),
    BOCHA(
        label = "博查 (Bocha)",
        defaultBaseUrl = "https://api.bochaai.com/v1/web-search",
        requiresApiKey = true,
        description = "中文互联网检索友好，返回摘要与发布时间"
    ),
    DUCKDUCKGO(
        label = "DuckDuckGo (免 Key)",
        defaultBaseUrl = "https://html.duckduckgo.com/html/",
        requiresApiKey = false,
        description = "免 API Key，但在代理 / VPN IP 下极易触发 202 限流，建议优先选用 Google 搜索或远程 MCP"
    )
}

data class WebSearchConfig(
    val engine: WebSearchEngine = WebSearchEngine.GOOGLE_GROUNDING,
    val baseUrl: String = "",
    val apiKey: String = "",
    val maxResults: Int = 5,
    val rewriteQueryWithAux: Boolean = true,
    // Google CSE Search Engine ID (cx)
    val googleCx: String = "",
    // Auto-injected from configured Google AI Studio provider (used by GOOGLE_GROUNDING)
    val googleStudioApiKey: String = "",
    val googleStudioBaseUrl: String = "",
    val googleGroundingModel: String = "gemini-2.5-flash",
    // Remote Research MCP fields (used when engine == REMOTE_MCP)
    val mcpUrl: String = WebSearchEngine.REMOTE_MCP.defaultBaseUrl,
    val mcpAuthHeader: String = "",
    val mcpToolName: String = ""
) {
    val effectiveGoogleApiKey: String
        get() = apiKey.trim().ifBlank { googleStudioApiKey.trim() }

    val effectiveEndpoint: String
        get() = when (engine) {
            WebSearchEngine.REMOTE_MCP -> mcpUrl.trim().ifBlank { engine.defaultBaseUrl }
            WebSearchEngine.GOOGLE_GROUNDING -> baseUrl.trim()
                .ifBlank { googleStudioBaseUrl.trim() }
                .ifBlank { engine.defaultBaseUrl }
            else -> baseUrl.trim().ifBlank { engine.defaultBaseUrl }
        }

    fun isReady(): Boolean {
        if (engine == WebSearchEngine.GOOGLE_GROUNDING) return effectiveGoogleApiKey.isNotBlank()
        if (engine == WebSearchEngine.GOOGLE_CSE) return apiKey.isNotBlank() && googleCx.isNotBlank()
        if (engine.requiresApiKey && apiKey.isBlank()) return false
        if (engine == WebSearchEngine.SEARXNG && baseUrl.isBlank()) return false
        if (engine == WebSearchEngine.REMOTE_MCP && effectiveEndpoint.isBlank()) return false
        return true
    }
}

data class ResearchSettings(
    val maxRounds: Int = 3,
    val fetchWebPages: Boolean = true,
    val useAuxForPlanning: Boolean = true
)

data class RemoteMcpTool(
    val name: String,
    val description: String = "",
    val queryParamName: String = "query",
    val limitParamName: String? = null
)

data class WebSearchResponse(
    val engine: WebSearchEngine,
    val queries: List<String>,
    val results: List<CitationSource>
)
