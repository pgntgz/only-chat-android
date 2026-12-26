package dev.onlychat.app.data.websearch

import dev.onlychat.app.data.model.CitationSource
import dev.onlychat.app.data.model.ResearchLogStep
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

data class ResearchProgress(
    val round: Int,
    val maxRounds: Int,
    val statusText: String,
    val sourcesFound: Int
)

data class ResearchOutcome(
    val roundsExecuted: Int,
    val backendLabel: String,
    val steps: List<ResearchLogStep>,
    val queries: List<String>,
    val sources: List<CitationSource>,
    val referenceBlock: String
)

/**
 * Strictly isolated, finite-step Deep Research pipeline (no local MCP, no arbitrary tool loops).
 *
 * Flow:
 * 1. Plan initial 1–3 focused search queries from the user's question + recent context.
 * 2. Execute queries concurrently via [WebSearchClient] (DuckDuckGo / Wikipedia / Remote Research MCP /
 *    SearXNG / Tavily / Exa / Brave / Bocha) and deduplicate citations.
 * 3. Optionally fetch clean plain-text excerpts from top unread URLs (respecting anti-bot/robots boundaries).
 * 4. Reflect on evidence sufficiency; if gaps remain and `round < maxRounds`, run follow-up queries.
 * 5. Return a structured evidence block to be synthesized by the user's chosen Main Model in streaming mode.
 */
class ResearchPipeline(
    private val searchClient: WebSearchClient
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    suspend fun run(
        userQuestion: String,
        recentContextSummary: String,
        searchConfig: WebSearchConfig,
        settings: ResearchSettings,
        runPlannerLlm: suspend (prompt: String, maxTokens: Int) -> Result<String>,
        onProgress: (ResearchProgress) -> Unit
    ): ResearchOutcome = coroutineScope {
        val maxRounds = settings.maxRounds.coerceIn(2, 5)
        val steps = mutableListOf<ResearchLogStep>()
        val allQueries = linkedSetOf<String>()
        val allSources = linkedMapOf<String, CitationSource>()
        val pageExcerpts = linkedMapOf<String, String>()
        var roundsDone = 0

        // Step 1: Plan initial queries
        onProgress(ResearchProgress(1, maxRounds, "正在拆解研究问题与检索词…", 0))
        val initialPlanPrompt = buildString {
            appendLine("你是一个严谨的研究规划助手。请把用户的提问拆解为 1 到 3 条精准、互补的搜索引擎检索词。")
            appendLine("严格只输出一个 JSON 对象，不要解释，格式为：{\"queries\": [\"词1\", \"词2\"]}")
            if (recentContextSummary.isNotBlank()) {
                appendLine()
                appendLine("最近上下文：")
                appendLine(recentContextSummary.take(800))
            }
            appendLine()
            appendLine("用户问题：${userQuestion.take(600)}")
        }
        val plannedRaw = runPlannerLlm(initialPlanPrompt, 256).getOrNull()
        var currentQueries = parseQueriesJson(plannedRaw)
            .ifEmpty { listOf(userQuestion.trim().take(120)) }
            .take(3)

        steps += ResearchLogStep(
            round = 1,
            action = "拆解检索词",
            detail = currentQueries.joinToString(" · ")
        )

        for (round in 1..maxRounds) {
            ensureActive()
            roundsDone = round
            val freshQueries = currentQueries.filter { it.isNotBlank() && it !in allQueries }.take(3)
            if (freshQueries.isEmpty()) break

            onProgress(
                ResearchProgress(
                    round = round,
                    maxRounds = maxRounds,
                    statusText = "第 $round/$maxRounds 轮：正在检索「${freshQueries.first().take(24)}」…",
                    sourcesFound = allSources.size
                )
            )

            // Concurrent search across queries in this round
            val roundResults = freshQueries.map { q ->
                allQueries += q
                async { q to searchClient.search(searchConfig, q) }
            }.awaitAll()

            var addedThisRound = 0
            val roundNewUrls = mutableListOf<String>()
            val roundErrors = mutableListOf<String>()
            for ((q, res) in roundResults) {
                res.onSuccess { list ->
                    for (src in list) {
                        if (src.url.isNotBlank() && !allSources.containsKey(src.url)) {
                            allSources[src.url] = src
                            roundNewUrls += src.url
                            addedThisRound++
                        }
                    }
                }.onFailure { err ->
                    roundErrors += "「$q」失败: ${err.message?.take(60) ?: "未知错误"}"
                }
            }
            steps += ResearchLogStep(
                round = round,
                action = "执行检索（${searchConfig.engine.label}）",
                detail = buildString {
                    append("新增 $addedThisRound 条来源（累计 ${allSources.size} 条）")
                    if (roundErrors.isNotEmpty()) append(" · ${roundErrors.first()}")
                }
            )

            // Optional lightweight webpage excerpt reading (max 2 pages/round, 4 pages total)
            if (settings.fetchWebPages && pageExcerpts.size < 4 && roundNewUrls.isNotEmpty()) {
                val urlsToRead = roundNewUrls
                    .filter { it.startsWith("http") && !it.contains("mcp.local") && !pageExcerpts.containsKey(it) }
                    .take((4 - pageExcerpts.size).coerceAtMost(2))
                if (urlsToRead.isNotEmpty()) {
                    onProgress(
                        ResearchProgress(
                            round = round,
                            maxRounds = maxRounds,
                            statusText = "第 $round/$maxRounds 轮：正在读取 ${urlsToRead.size} 篇参考正文…",
                            sourcesFound = allSources.size
                        )
                    )
                    val fetched = urlsToRead.map { url ->
                        async { url to searchClient.fetchPageExcerpt(url) }
                    }.awaitAll()
                    var readCount = 0
                    for ((url, excerpt) in fetched) {
                        if (!excerpt.isNullOrBlank()) {
                            pageExcerpts[url] = excerpt
                            readCount++
                        }
                    }
                    if (readCount > 0) {
                        steps += ResearchLogStep(
                            round = round,
                            action = "深读网页正文",
                            detail = "成功提取 $readCount 篇网页正文节选"
                        )
                    }
                }
            }

            if (round >= maxRounds) break

            // Step 3: Reflect whether gathered evidence is sufficient or needs follow-up
            onProgress(
                ResearchProgress(
                    round = round,
                    maxRounds = maxRounds,
                    statusText = "第 $round/$maxRounds 轮：正在评估资料完整性（已收集 ${allSources.size} 条）…",
                    sourcesFound = allSources.size
                )
            )
            val evidenceDigest = allSources.values.take(12).mapIndexed { idx, s ->
                "[${idx + 1}] ${s.title}: ${s.snippet.take(220)}"
            }.joinToString("\n")

            val reflectPrompt = buildString {
                appendLine("请评估目前收集到的资料是否足以完整、准确、多角度回答用户问题。")
                appendLine("严格只输出 JSON 对象，格式：{\"sufficient\": true/false, \"reason\": \"一句话理由\", \"next_queries\": [\"补充词1\", \"补充词2\"]}")
                appendLine("要求：如果已有资料足够回答，把 sufficient 设为 true 且 next_queries 为空数组；如果缺少关键数据/最新进展/对比视角，设 sufficient 为 false 并给出 1~2 条与之前不同的补充检索词。")
                appendLine()
                appendLine("用户问题：${userQuestion.take(500)}")
                appendLine("已执行检索词：${allQueries.joinToString(" / ")}")
                appendLine("当前资料摘要：")
                appendLine(evidenceDigest.ifBlank { "（尚未检索到有效资料）" })
            }
            val reflectRaw = runPlannerLlm(reflectPrompt, 256).getOrNull()
            val reflection = parseReflectionJson(reflectRaw)
            if (reflection == null || reflection.sufficient || reflection.nextQueries.isEmpty()) {
                steps += ResearchLogStep(
                    round = round,
                    action = "证据评估完成",
                    detail = reflection?.reason?.ifBlank { "资料已覆盖核心问题，进入综合撰写" }
                        ?: "资料已就绪，进入综合撰写"
                )
                break
            }
            steps += ResearchLogStep(
                round = round,
                action = "发现信息缺口，安排补搜",
                detail = buildString {
                    if (reflection.reason.isNotBlank()) append("${reflection.reason} → ")
                    append(reflection.nextQueries.joinToString(" · "))
                }
            )
            currentQueries = reflection.nextQueries.take(2)
        }

        val cappedSources = allSources.values.take(16).toList()
        val refBlock = WebSearchClient.formatReferenceBlock(
            queries = allQueries.toList(),
            sources = cappedSources,
            pageExcerpts = pageExcerpts,
            isDeepResearch = true
        )

        onProgress(
            ResearchProgress(
                round = roundsDone.coerceAtLeast(1),
                maxRounds = maxRounds,
                statusText = "检索完成（共 ${cappedSources.size} 条来源），主模型正在综合撰写…",
                sourcesFound = cappedSources.size
            )
        )

        ResearchOutcome(
            roundsExecuted = roundsDone.coerceAtLeast(1),
            backendLabel = searchConfig.engine.label,
            steps = steps,
            queries = allQueries.toList(),
            sources = cappedSources,
            referenceBlock = refBlock
        )
    }

    internal data class ReflectionDecision(
        val sufficient: Boolean,
        val reason: String,
        val nextQueries: List<String>
    )

    internal fun parseQueriesJson(raw: String?): List<String> {
        val obj = extractFirstJsonObject(raw) ?: return emptyList()
        val arr = obj["queries"] as? JsonArray ?: return emptyList()
        return arr.mapNotNull { it.jsonPrimitive.contentOrNull?.trim()?.takeIf { s -> s.isNotEmpty() } }
            .distinct()
    }

    internal fun parseReflectionJson(raw: String?): ReflectionDecision? {
        val obj = extractFirstJsonObject(raw) ?: return null
        val sufficient = obj["sufficient"]?.jsonPrimitive?.booleanOrNull ?: true
        val reason = obj["reason"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
        val next = (obj["next_queries"] as? JsonArray)
            ?.mapNotNull { it.jsonPrimitive.contentOrNull?.trim()?.takeIf { s -> s.isNotEmpty() } }
            ?.distinct()
            .orEmpty()
        return ReflectionDecision(sufficient, reason, next)
    }

    private fun extractFirstJsonObject(raw: String?): JsonObject? {
        if (raw.isNullOrBlank()) return null
        val start = raw.indexOf('{')
        val end = raw.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        val candidate = raw.substring(start, end + 1)
        return runCatching { json.parseToJsonElement(candidate).jsonObject }.getOrNull()
    }
}
