package dev.onlychat.app.data.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.util.concurrent.ConcurrentHashMap

sealed interface MinThinkingSpec {
    data class GeminiBudget(val budget: Int) : MinThinkingSpec
    data class GeminiLevel(val level: String) : MinThinkingSpec
    data class OpenRouterEffort(val effort: String) : MinThinkingSpec
    data class NanoGptEffort(val effort: String) : MinThinkingSpec
    /** Omit thinking/reasoning parameter entirely when provider rejects all explicit levels. */
    data object Omit : MinThinkingSpec

    fun shortLabel(): String = when (this) {
        is GeminiBudget -> if (budget == 0) "关闭 (budget=0)" else "最低 (budget=$budget)"
        is GeminiLevel -> "level=$level"
        is OpenRouterEffort -> if (effort == "none") "关闭 (none)" else "effort=$effort"
        is NanoGptEffort -> if (effort == "none") "关闭 (none)" else "effort=$effort"
        Omit -> "默认（省略参数）"
    }
}

interface ThinkingCacheStore {
    fun load(): String
    fun save(json: String)
}

@Serializable
data class LearnedThinkingEntry(
    val type: String,
    val value: String,
    val learnedAtMs: Long
)

/**
 * Resolves the lowest safe thinking/reasoning setting for 2026 models AND provides
 * an ordered auto-fallback chain (off -> minimal -> low -> omit) when upstream APIs
 * reject a level with HTTP 400/422.
 *
 * Learned overrides are keyed by `(providerId, baseModelId)`, persisted via [ThinkingCacheStore],
 * expire automatically after [TTL_MS] (14 days), and are invalidated when provider/model configs change.
 */
object ThinkingCapabilityRegistry {

    const val TTL_MS: Long = 14L * 86_400_000L

    internal var clock: () -> Long = System::currentTimeMillis

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val mapSerializer = MapSerializer(String.serializer(), LearnedThinkingEntry.serializer())
    private val learnedSpecs = ConcurrentHashMap<String, LearnedThinkingEntry>()

    @Volatile
    private var store: ThinkingCacheStore? = null

    fun attachStore(cacheStore: ThinkingCacheStore) {
        store = cacheStore
        reloadFromStore()
    }

    internal fun detachStoreForTest() {
        store = null
        clock = System::currentTimeMillis
    }

    private fun reloadFromStore() {
        val raw = store?.load().orEmpty()
        learnedSpecs.clear()
        if (raw.isBlank()) return
        val parsed = runCatching { json.decodeFromString(mapSerializer, raw) }.getOrNull() ?: return
        val now = clock()
        var pruned = false
        for ((key, entry) in parsed) {
            if (isExpired(entry, now)) {
                pruned = true
            } else if (decodeSpec(entry) != null) {
                learnedSpecs[key] = entry
            } else {
                pruned = true
            }
        }
        if (pruned) {
            persistToStore()
        }
    }

    private fun persistToStore() {
        val currentStore = store ?: return
        val snapshot = learnedSpecs.toMap()
        val encoded = if (snapshot.isEmpty()) "" else json.encodeToString(mapSerializer, snapshot)
        currentStore.save(encoded)
    }

    private fun isExpired(entry: LearnedThinkingEntry, nowMs: Long): Boolean {
        return nowMs - entry.learnedAtMs > TTL_MS
    }

    private fun cacheKey(providerId: String, baseModelId: String): String {
        return "${providerId.trim()}:${baseModelId.trim().lowercase()}"
    }

    private fun encodeSpec(spec: MinThinkingSpec, nowMs: Long): LearnedThinkingEntry = when (spec) {
        is MinThinkingSpec.GeminiBudget -> LearnedThinkingEntry("gemini_budget", spec.budget.toString(), nowMs)
        is MinThinkingSpec.GeminiLevel -> LearnedThinkingEntry("gemini_level", spec.level, nowMs)
        is MinThinkingSpec.OpenRouterEffort -> LearnedThinkingEntry("or_effort", spec.effort, nowMs)
        is MinThinkingSpec.NanoGptEffort -> LearnedThinkingEntry("ng_effort", spec.effort, nowMs)
        MinThinkingSpec.Omit -> LearnedThinkingEntry("omit", "", nowMs)
    }

    private fun decodeSpec(entry: LearnedThinkingEntry): MinThinkingSpec? = when (entry.type) {
        "gemini_budget" -> entry.value.toIntOrNull()?.let { MinThinkingSpec.GeminiBudget(it) }
        "gemini_level" -> entry.value.takeIf { it.isNotBlank() }?.let { MinThinkingSpec.GeminiLevel(it) }
        "or_effort" -> entry.value.takeIf { it.isNotBlank() }?.let { MinThinkingSpec.OpenRouterEffort(it) }
        "ng_effort" -> entry.value.takeIf { it.isNotBlank() }?.let { MinThinkingSpec.NanoGptEffort(it) }
        "omit" -> MinThinkingSpec.Omit
        else -> null
    }

    fun recordWorkingSpec(
        providerType: ProviderType,
        baseModelId: String,
        spec: MinThinkingSpec,
        providerId: String = providerType.name
    ) {
        val key = cacheKey(providerId, baseModelId)
        learnedSpecs[key] = encodeSpec(spec, clock())
        persistToStore()
    }

    fun invalidateForProvider(providerId: String) {
        val prefix = "${providerId.trim()}:"
        val removed = learnedSpecs.keys.filter { it.startsWith(prefix) }
        if (removed.isNotEmpty()) {
            removed.forEach { learnedSpecs.remove(it) }
            persistToStore()
        }
    }

    fun invalidateForModel(providerId: String, baseModelId: String) {
        val removed = learnedSpecs.remove(cacheKey(providerId, baseModelId))
        if (removed != null) {
            persistToStore()
        }
    }

    fun clearLearnedCache() {
        learnedSpecs.clear()
        persistToStore()
    }

    fun resolveMinThinking(
        providerType: ProviderType,
        baseModelId: String,
        providerId: String = providerType.name
    ): MinThinkingSpec {
        return fallbackChain(providerType, baseModelId, providerId).first()
    }

    /**
     * Ordered list of thinking specs to try when `autoMinThinking` is enabled.
     * - Known models that strictly require `low` (e.g. Gemini 4, Gemini 3/3.1 Pro, o1/o3/o4)
     *   start directly at `low` so we never waste a 400 round-trip sending `minimal` or `none`.
     * - All other models follow the strict cascade: off/none -> minimal -> low -> omit.
     * - If a previous call already discovered a working level for this (providerId, model) within TTL,
     *   start from that working level and keep any safer fallbacks after it.
     */
    fun fallbackChain(
        providerType: ProviderType,
        baseModelId: String,
        providerId: String = providerType.name
    ): List<MinThinkingSpec> {
        val id = baseModelId.trim().lowercase()
        val baseChain = when (providerType) {
            ProviderType.GOOGLE_AI_STUDIO -> geminiChain(id)
            ProviderType.OPENROUTER -> openRouterChain(id)
            ProviderType.NANOGPT -> nanoGptChain(id)
            ProviderType.OPENAI_COMPAT -> openAiCompatChain(id)
        }
        val key = cacheKey(providerId, id)
        val entry = learnedSpecs[key] ?: return baseChain
        if (isExpired(entry, clock())) {
            learnedSpecs.remove(key)
            persistToStore()
            return baseChain
        }
        val learned = decodeSpec(entry) ?: run {
            learnedSpecs.remove(key)
            persistToStore()
            return baseChain
        }
        val idx = baseChain.indexOf(learned)
        return if (idx >= 0) baseChain.subList(idx, baseChain.size) else listOf(learned) + baseChain
    }

    private fun isGeminiLowMinimumModel(id: String): Boolean {
        return id.contains("gemini-4") ||
            id.contains("carbon") ||
            id.contains("neon") ||
            id.contains("hydrogen") ||
            id.contains("argon") ||
            id.contains("gemini-3.8") ||
            (id.contains("gemini-3") && id.contains("pro"))
    }

    private fun isGeminiMinimalSupportedFlash(id: String): Boolean {
        if (isGeminiLowMinimumModel(id)) return false
        return id.contains("flash-lite") ||
            id.contains("helium") ||
            (id.contains("gemini-3") && id.contains("flash"))
    }

    private fun isAlwaysThinkingLowModel(id: String): Boolean {
        return isGeminiLowMinimumModel(id) ||
            id.contains("gemini-2.5-pro") ||
            id.startsWith("openai/o1") || id.startsWith("o1-") || id == "o1" ||
            id.startsWith("openai/o3") || id.startsWith("o3-") || id == "o3" ||
            id.startsWith("openai/o4") || id.startsWith("o4-") || id == "o4"
    }

    private fun geminiChain(id: String): List<MinThinkingSpec> = when {
        id.contains("gemini-2.5-pro") -> listOf(
            MinThinkingSpec.GeminiBudget(128),
            MinThinkingSpec.Omit
        )
        id.contains("gemini-2.5-flash") -> listOf(
            MinThinkingSpec.GeminiBudget(0),
            MinThinkingSpec.GeminiBudget(128),
            MinThinkingSpec.Omit
        )
        isGeminiLowMinimumModel(id) -> listOf(
            MinThinkingSpec.GeminiLevel("low"),
            MinThinkingSpec.Omit
        )
        isGeminiMinimalSupportedFlash(id) -> listOf(
            MinThinkingSpec.GeminiLevel("minimal"),
            MinThinkingSpec.GeminiLevel("low"),
            MinThinkingSpec.Omit
        )
        // Unknown Google model: try low directly instead of risking 400 on minimal
        else -> listOf(
            MinThinkingSpec.GeminiLevel("low"),
            MinThinkingSpec.Omit
        )
    }

    private fun openRouterChain(id: String): List<MinThinkingSpec> = when {
        isAlwaysThinkingLowModel(id) -> listOf(
            MinThinkingSpec.OpenRouterEffort("low"),
            MinThinkingSpec.Omit
        )
        id.contains("deepseek-r1") || id.contains("qwq") || id.contains("grok-3-mini") -> listOf(
            MinThinkingSpec.OpenRouterEffort("minimal"),
            MinThinkingSpec.OpenRouterEffort("low"),
            MinThinkingSpec.Omit
        )
        else -> listOf(
            MinThinkingSpec.OpenRouterEffort("none"),
            MinThinkingSpec.OpenRouterEffort("minimal"),
            MinThinkingSpec.OpenRouterEffort("low"),
            MinThinkingSpec.Omit
        )
    }

    private fun nanoGptChain(id: String): List<MinThinkingSpec> = when {
        isAlwaysThinkingLowModel(id) ||
            id.contains("deepseek-r1") || id.contains("qwq") || id.contains("grok-3-mini") -> listOf(
            MinThinkingSpec.NanoGptEffort("low"),
            MinThinkingSpec.Omit
        )
        else -> listOf(
            MinThinkingSpec.NanoGptEffort("none"),
            MinThinkingSpec.NanoGptEffort("low"),
            MinThinkingSpec.Omit
        )
    }

    private fun openAiCompatChain(id: String): List<MinThinkingSpec> = when {
        isAlwaysThinkingLowModel(id) -> listOf(
            MinThinkingSpec.OpenRouterEffort("low"),
            MinThinkingSpec.Omit
        )
        else -> listOf(
            MinThinkingSpec.OpenRouterEffort("none"),
            MinThinkingSpec.OpenRouterEffort("minimal"),
            MinThinkingSpec.OpenRouterEffort("low"),
            MinThinkingSpec.Omit
        )
    }

    /**
     * Heuristic check for whether an HTTP 400/422 error was caused by an unsupported
     * thinking/reasoning parameter level, warranting an automatic retry with the next
     * fallback spec in [fallbackChain].
     */
    fun isThinkingParamError(statusCode: Int?, errorMessage: String?): Boolean {
        if (statusCode != null && statusCode != 400 && statusCode != 422) return false
        val msg = errorMessage.orEmpty().lowercase()
        if (msg.isBlank()) return false
        return msg.contains("thinking") ||
            msg.contains("reasoning") ||
            msg.contains("effort") ||
            msg.contains("budget") ||
            msg.contains("minimal") ||
            msg.contains("invalid_argument") ||
            msg.contains("unsupported value") ||
            msg.contains("not supported")
    }

    fun describeMinThinking(
        providerType: ProviderType,
        baseModelId: String,
        providerId: String = providerType.name
    ): String {
        val chain = fallbackChain(providerType, baseModelId, providerId)
        val first = chain.first()
        val cascade = chain.joinToString(" → ") { it.shortLabel() }
        return "首选 ${first.shortLabel()}（自动降级链：$cascade）"
    }
}
