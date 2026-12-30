package dev.onlychat.app.data.repository

import androidx.room.useReaderConnection
import dev.onlychat.app.data.db.OnlyChatDatabase
import dev.onlychat.app.data.model.MessageUsage
import dev.onlychat.app.data.model.ModelSnapshot
import dev.onlychat.app.data.model.ProviderType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.ceil

sealed class StatsTimeRange {
    data object Today : StatsTimeRange()
    data object Last7Days : StatsTimeRange()
    data object Last30Days : StatsTimeRange()
    data object AllTime : StatsTimeRange()
    data class Custom(val startMillis: Long, val endMillis: Long) : StatsTimeRange()

    fun resolveBounds(nowMillis: Long = System.currentTimeMillis()): Pair<Long?, Long?> {
        val todayStart = startOfDay(nowMillis)
        val todayEnd = endOfDay(nowMillis)
        val dayMs = 86_400_000L
        return when (this) {
            Today -> todayStart to todayEnd
            Last7Days -> (todayStart - 6L * dayMs) to todayEnd
            Last30Days -> (todayStart - 29L * dayMs) to todayEnd
            AllTime -> null to null
            is Custom -> startOfDay(minOf(startMillis, endMillis)) to endOfDay(maxOf(startMillis, endMillis))
        }
    }

    fun chartTitle(): String = when (this) {
        Today -> "今日分时段活跃"
        Last7Days -> "近 7 日活跃趋势"
        Last30Days -> "近 30 日活跃趋势"
        AllTime -> "全周期活跃趋势"
        is Custom -> {
            val fmt = SimpleDateFormat("MM/dd", Locale.getDefault())
            val lo = minOf(startMillis, endMillis)
            val hi = maxOf(startMillis, endMillis)
            "${fmt.format(Date(lo))} ~ ${fmt.format(Date(hi))} 活跃趋势"
        }
    }

    companion object {
        fun startOfDay(ts: Long): Long = Calendar.getInstance().apply {
            timeInMillis = ts
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        fun endOfDay(ts: Long): Long = Calendar.getInstance().apply {
            timeInMillis = ts
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }.timeInMillis
    }
}

data class DailyActivityStat(
    val dayLabel: String,
    val messageCount: Int
)

data class ModelUsageStat(
    val modelName: String,
    val baseModelId: String,
    val providerType: ProviderType?,
    val providerName: String,
    val replyCount: Int,
    val totalTokens: Long
)

data class RoleUsageStat(
    val assistantId: String,
    val name: String,
    val avatarPath: String?,
    val conversationCount: Int,
    val messageCount: Int
)

data class UsageStatsSnapshot(
    val totalConversations: Int = 0,
    val totalUserMessages: Int = 0,
    val totalAssistantReplies: Int = 0,
    val totalPromptTokens: Long = 0L,
    val totalCompletionTokens: Long = 0L,
    val totalCachedTokens: Long = 0L,
    val totalReasoningTokens: Long = 0L,
    val activeDaysInRange: Int = 0,
    val chartTitle: String = "活跃趋势",
    val dailyActivity: List<DailyActivityStat> = emptyList(),
    val topModels: List<ModelUsageStat> = emptyList(),
    val topRoles: List<RoleUsageStat> = emptyList()
) {
    val totalTokens: Long get() = totalPromptTokens + totalCompletionTokens
    val totalMessages: Int get() = totalUserMessages + totalAssistantReplies
    // Legacy aliases kept for compatibility
    val activeDaysLast7: Int get() = activeDaysInRange
    val messagesLast7Days: Int get() = totalMessages
}

object UsageStatsLoader {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    suspend fun load(
        database: OnlyChatDatabase,
        range: StatsTimeRange = StatsTimeRange.Last7Days
    ): UsageStatsSnapshot = withContext(Dispatchers.IO) {
        val (startBound, endBound) = range.resolveBounds()

        // 1. Conversation -> Assistant map & Assistant metadata
        data class AssistantMeta(val id: String, val name: String, val avatarPath: String?)
        val assistantsById = HashMap<String, AssistantMeta>()
        val convToAssistant = HashMap<String, String>()
        var allConversationsCount = 0

        database.useReaderConnection { conn ->
            conn.usePrepared("SELECT `id`, `name`, `avatarPath` FROM `assistants`") { s ->
                while (s.step()) {
                    val id = s.getText(0)
                    assistantsById[id] = AssistantMeta(
                        id = id,
                        name = s.getText(1),
                        avatarPath = if (s.isNull(2)) null else s.getText(2)
                    )
                }
            }
            conn.usePrepared("SELECT `id`, `assistantId` FROM `conversations`") { s ->
                while (s.step()) {
                    allConversationsCount++
                    convToAssistant[s.getText(0)] = s.getText(1)
                }
            }
        }

        // 2. Scan messages inside [startBound, endBound]
        var userCount = 0
        var assistantCount = 0
        var promptTokens = 0L
        var completionTokens = 0L
        var cachedTokens = 0L
        var reasoningTokens = 0L
        val touchedConvIds = HashSet<String>()
        val activeDayKeys = HashSet<Long>()
        val timestampsInRange = ArrayList<Long>()

        data class ModelAcc(
            val modelName: String,
            val baseModelId: String,
            val providerType: ProviderType?,
            val providerName: String,
            var replies: Int = 0,
            var tokens: Long = 0L
        )
        data class RoleAcc(
            val assistantId: String,
            val convIds: HashSet<String> = HashSet(),
            var msgCount: Int = 0
        )

        val modelAccMap = LinkedHashMap<String, ModelAcc>()
        val roleAccMap = LinkedHashMap<String, RoleAcc>()

        val sql = if (startBound != null && endBound != null) {
            "SELECT `conversationId`, `role`, `createdAt`, `modelSnapshotJson`, `usageJson` FROM `message_variants` WHERE `createdAt` >= ? AND `createdAt` <= ?"
        } else {
            "SELECT `conversationId`, `role`, `createdAt`, `modelSnapshotJson`, `usageJson` FROM `message_variants`"
        }

        database.useReaderConnection { conn ->
            conn.usePrepared(sql) { s ->
                if (startBound != null && endBound != null) {
                    s.bindLong(1, startBound)
                    s.bindLong(2, endBound)
                }
                while (s.step()) {
                    val convId = s.getText(0)
                    val role = s.getText(1)
                    val createdAt = s.getLong(2)

                    touchedConvIds.add(convId)
                    if (createdAt > 0L) {
                        timestampsInRange.add(createdAt)
                        activeDayKeys.add(StatsTimeRange.startOfDay(createdAt))
                    }
                    if (role == "user") userCount++ else if (role == "assistant") assistantCount++

                    convToAssistant[convId]?.let { astId ->
                        val rAcc = roleAccMap.getOrPut(astId) { RoleAcc(astId) }
                        rAcc.convIds.add(convId)
                        rAcc.msgCount++
                    }

                    val usage = if (s.isNull(4)) null else {
                        runCatching { json.decodeFromString<MessageUsage>(s.getText(4)) }.getOrNull()
                    }
                    var rowTotalTokens = 0L
                    if (usage != null) {
                        val p = (usage.promptTokens ?: 0).toLong().coerceAtLeast(0L)
                        val c = (usage.completionTokens ?: 0).toLong().coerceAtLeast(0L)
                        val t = (usage.totalTokens ?: 0).toLong().coerceAtLeast(0L)
                        val effectiveTotal = if (p + c > 0L) p + c else t
                        promptTokens += p
                        completionTokens += if (c > 0L) c else (effectiveTotal - p).coerceAtLeast(0L)
                        cachedTokens += (usage.cachedTokens ?: 0).toLong().coerceAtLeast(0L)
                        reasoningTokens += (usage.reasoningTokens ?: 0).toLong().coerceAtLeast(0L)
                        rowTotalTokens = effectiveTotal
                    }

                    if (role == "assistant" && !s.isNull(3)) {
                        val snap = runCatching { json.decodeFromString<ModelSnapshot>(s.getText(3)) }.getOrNull()
                        if (snap != null) {
                            val key = "${snap.providerName}:${snap.baseModelId}"
                            val acc = modelAccMap.getOrPut(key) {
                                ModelAcc(
                                    modelName = snap.baseModelId.substringAfterLast('/').ifBlank { snap.baseModelId },
                                    baseModelId = snap.baseModelId,
                                    providerType = snap.providerType,
                                    providerName = snap.providerName
                                )
                            }
                            acc.replies++
                            acc.tokens += rowTotalTokens
                        }
                    }
                }
            }
        }

        val trendStats = buildTrendBuckets(range, startBound, endBound, timestampsInRange)

        val topModels = modelAccMap.values
            .sortedWith(compareByDescending<ModelAcc> { it.replies }.thenByDescending { it.tokens })
            .take(6)
            .map {
                ModelUsageStat(
                    modelName = it.modelName,
                    baseModelId = it.baseModelId,
                    providerType = it.providerType,
                    providerName = it.providerName,
                    replyCount = it.replies,
                    totalTokens = it.tokens
                )
            }

        val topRoles = roleAccMap.values
            .sortedWith(compareByDescending<RoleAcc> { it.msgCount }.thenByDescending { it.convIds.size })
            .take(6)
            .mapNotNull { acc ->
                val meta = assistantsById[acc.assistantId] ?: return@mapNotNull null
                RoleUsageStat(
                    assistantId = meta.id,
                    name = meta.name,
                    avatarPath = meta.avatarPath,
                    conversationCount = acc.convIds.size,
                    messageCount = acc.msgCount
                )
            }

        val effectiveConversations = if (range == StatsTimeRange.AllTime && touchedConvIds.isEmpty()) {
            allConversationsCount
        } else {
            touchedConvIds.size
        }

        UsageStatsSnapshot(
            totalConversations = effectiveConversations,
            totalUserMessages = userCount,
            totalAssistantReplies = assistantCount,
            totalPromptTokens = promptTokens,
            totalCompletionTokens = completionTokens,
            totalCachedTokens = cachedTokens,
            totalReasoningTokens = reasoningTokens,
            activeDaysInRange = activeDayKeys.size,
            chartTitle = range.chartTitle(),
            dailyActivity = trendStats,
            topModels = topModels,
            topRoles = topRoles
        )
    }

    private fun buildTrendBuckets(
        range: StatsTimeRange,
        startBound: Long?,
        endBound: Long?,
        timestamps: List<Long>
    ): List<DailyActivityStat> {
        val dayMs = 86_400_000L
        val now = System.currentTimeMillis()
        val effectiveStart: Long
        val effectiveEnd: Long

        when {
            startBound != null && endBound != null -> {
                effectiveStart = startBound
                effectiveEnd = endBound
            }
            timestamps.isNotEmpty() -> {
                val minTs = timestamps.minOrNull() ?: now
                val maxTs = timestamps.maxOrNull() ?: now
                effectiveStart = StatsTimeRange.startOfDay(minTs)
                effectiveEnd = StatsTimeRange.endOfDay(maxTs)
            }
            else -> {
                val todayStart = StatsTimeRange.startOfDay(now)
                effectiveStart = todayStart - 6L * dayMs
                effectiveEnd = StatsTimeRange.endOfDay(now)
            }
        }

        val spanMs = (effectiveEnd - effectiveStart).coerceAtLeast(1L)
        val spanDays = ((spanMs / dayMs).toInt() + 1).coerceAtLeast(1)

        // Single-day range -> 6 4-hour blocks (00h, 04h, 08h, 12h, 16h, 20h)
        if (range == StatsTimeRange.Today || spanDays <= 1) {
            val counts = IntArray(6)
            val blockMs = 4L * 3_600_000L
            for (ts in timestamps) {
                if (ts in effectiveStart..effectiveEnd) {
                    val idx = ((ts - effectiveStart) / blockMs).toInt().coerceIn(0, 5)
                    counts[idx]++
                }
            }
            return (0..5).map { idx ->
                DailyActivityStat(
                    dayLabel = String.format("%02d时", idx * 4),
                    messageCount = counts[idx]
                )
            }
        }

        // 2..10 days -> exact 1 bar per day
        val dayFmt = SimpleDateFormat("MM/dd", Locale.getDefault())
        if (spanDays <= 10) {
            val counts = IntArray(spanDays)
            for (ts in timestamps) {
                if (ts in effectiveStart..effectiveEnd) {
                    val idx = ((ts - effectiveStart) / dayMs).toInt().coerceIn(0, spanDays - 1)
                    counts[idx]++
                }
            }
            return (0 until spanDays).map { i ->
                val ts = effectiveStart + i * dayMs
                DailyActivityStat(dayLabel = dayFmt.format(Date(ts)), messageCount = counts[i])
            }
        }

        // > 10 days (e.g. 30D / AllTime / long Custom) -> 8 evenly spaced buckets
        val bucketCount = 8
        val bucketWidthMs = ceil(spanMs.toDouble() / bucketCount.toDouble()).toLong().coerceAtLeast(dayMs)
        val counts = IntArray(bucketCount)
        for (ts in timestamps) {
            if (ts in effectiveStart..effectiveEnd) {
                val idx = ((ts - effectiveStart) / bucketWidthMs).toInt().coerceIn(0, bucketCount - 1)
                counts[idx]++
            }
        }
        val labelFmt = if (spanDays > 180) SimpleDateFormat("yy/MM", Locale.getDefault()) else dayFmt
        return (0 until bucketCount).map { i ->
            val bucketStart = effectiveStart + i * bucketWidthMs
            DailyActivityStat(dayLabel = labelFmt.format(Date(bucketStart)), messageCount = counts[i])
        }
    }
}
