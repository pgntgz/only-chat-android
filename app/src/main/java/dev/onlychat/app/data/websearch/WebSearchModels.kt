package dev.onlychat.app.data.websearch

import dev.onlychat.app.data.model.CitationSource

enum class WebSearchMode(val label: String, val shortLabel: String, val description: String) {
    OFF("关闭", "搜索关", "不执行联网搜索"),
    PROVIDER_NATIVE("平台原生", "原生搜索", "使用 Google / OpenRouter / NanoGPT 原生联网能力"),
    APP_BUILTIN("单次搜索", "单次搜索", "由应用前置单次检索并将参考来源注入本轮消息，兼容全部模型且不破坏缓存"),
    DEEP_RESEARCH("深度研究", "深度研究", "隔离的多步连续搜索与交叉验证流水线，支持免 Key 检索或单个远程研究 MCP")
}

enum class WebSearchEngine(
    val label: String,
    val defaultBaseUrl: String,
    val requiresApiKey: Boolean,
    val description: String
) {
    DUCKDUCKGO(
        label = "DuckDuckGo (免 Key)",
        defaultBaseUrl = "https://html.duckduckgo.com/html/",
        requiresApiKey = false,
        description = "免注册、免 API Key 即开即用（若偶发限流可切换维基百科或远程研究 MCP）"
    ),
    WIKIPEDIA(
        label = "Wikipedia (免 Key)",
        defaultBaseUrl = "https://zh.wikipedia.org/w/api.php",
        requiresApiKey = false,
        description = "官方开放 JSON 接口，零门槛稳定查百科与技术词条（自动按中英文切换站点）"
    ),
    REMOTE_MCP(
        label = "远程研究 MCP",
        defaultBaseUrl = "https://mcp.exa.ai/mcp",
        requiresApiKey = false,
        description = "连接单个远程 Streamable HTTP MCP 搜索端点（如 Exa 公共 MCP 或自建搜索 MCP），仅限只读研究，绝不执行本地工具"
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
    )
}

data class WebSearchConfig(
    val engine: WebSearchEngine = WebSearchEngine.DUCKDUCKGO,
    val baseUrl: String = "",
    val apiKey: String = "",
    val maxResults: Int = 5,
    val rewriteQueryWithAux: Boolean = true,
    // Remote Research MCP fields (used when engine == REMOTE_MCP)
    val mcpUrl: String = WebSearchEngine.REMOTE_MCP.defaultBaseUrl,
    val mcpAuthHeader: String = "",
    val mcpToolName: String = ""
) {
    val effectiveEndpoint: String
        get() = when (engine) {
            WebSearchEngine.REMOTE_MCP -> mcpUrl.trim().ifBlank { engine.defaultBaseUrl }
            else -> baseUrl.trim().ifBlank { engine.defaultBaseUrl }
        }

    fun isReady(): Boolean {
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
