package dev.onlychat.app.data.websearch

import dev.onlychat.app.data.model.CitationSource

enum class WebSearchMode(val label: String, val shortLabel: String, val description: String) {
    OFF("关闭", "搜索关", "不执行联网搜索"),
    PROVIDER_NATIVE("平台原生", "原生搜索", "使用 Google / OpenRouter / NanoGPT 原生联网能力"),
    APP_BUILTIN("应用内置", "内置搜索", "由应用前置检索并将参考来源注入本轮消息，兼容全部模型且不破坏缓存")
}

enum class WebSearchEngine(
    val label: String,
    val defaultBaseUrl: String,
    val requiresApiKey: Boolean,
    val description: String
) {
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
        label = "Exa",
        defaultBaseUrl = "https://api.exa.ai/search",
        requiresApiKey = true,
        description = "语义检索，适合学术论文、技术文档与深度研究"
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
    val engine: WebSearchEngine = WebSearchEngine.SEARXNG,
    val baseUrl: String = "",
    val apiKey: String = "",
    val maxResults: Int = 5,
    val rewriteQueryWithAux: Boolean = true
) {
    val effectiveEndpoint: String
        get() = baseUrl.trim().ifBlank { engine.defaultBaseUrl }

    fun isReady(): Boolean {
        if (engine.requiresApiKey && apiKey.isBlank()) return false
        if (engine == WebSearchEngine.SEARXNG && baseUrl.isBlank()) return false
        return true
    }
}

data class WebSearchResponse(
    val engine: WebSearchEngine,
    val queries: List<String>,
    val results: List<CitationSource>
)
