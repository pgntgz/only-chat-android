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
    val activeDaysLast7: Int = 0,
    val messagesLast7Days: Int = 0,
    val dailyActivity: List<DailyActivityStat> = emptyList(),
    val topModels: List<ModelUsageStat> = emptyList(),
    val topRoles: List<RoleUsageStat> = emptyList()
) {
    val totalTokens: Long get() = totalPromptTokens + totalCompletionTokens
    val totalMessages: Int get() = totalUserMessages + totalAssistantReplies
}

object UsageStatsLoader {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    suspend fun load(database: OnlyChatDatabase): UsageStatsSnapshot = withContext(Dispatchers.IO) {
        val totalConversations = database.useReaderConnection { conn ->
            conn.usePrepared("SELECT COUNT(*) FROM `conversations`") { s ->
                if (s.step()) s.getLong(0).toInt() else 0
            }
        }

        val roleCounts = database.useReaderConnection { conn ->
            conn.usePrepared(
                """
                SELECT a.id, a.name, a.avatarPath,
                       COUNT(DISTINCT c.id) AS convCnt,
                       COUNT(v.id) AS msgCnt
                FROM assistants a
                LEFT JOIN conversations c ON c.assistantId = a.id
                LEFT JOIN message_variants v ON v.conversationId = c.id
                GROUP BY a.id
                ORDER BY msgCnt DESC, convCnt DESC
                LIMIT 6
                """.trimIndent()
            ) { s ->
                buildList {
                    while (s.step()) {
                        val convCnt = s.getLong(3).toInt()
                        val msgCnt = s.getLong(4).toInt()
                        if (convCnt > 0 || msgCnt > 0) {
                            add(
                                RoleUsageStat(
                                    assistantId = s.getText(0),
                                    name = s.getText(1),
                                    avatarPath = if (s.isNull(2)) null else s.getText(2),
                                    conversationCount = convCnt,
                                    messageCount = msgCnt
                                )
                            )
                        }
                    }
                }
            }
        }

        val dayStarts = buildLast7DayStarts()
        val sevenDaysAgo = dayStarts.first()
        val dailyCounts = IntArray(7)

        var userCount = 0
        var assistantCount = 0
        var promptTokens = 0L
        var completionTokens = 0L
        var cachedTokens = 0L
        var reasoningTokens = 0L

        data class ModelAcc(
            val modelName: String,
            val baseModelId: String,
            val providerType: ProviderType?,
            val providerName: String,
            var replies: Int = 0,
            var tokens: Long = 0L
        )
        val modelAccMap = LinkedHashMap<String, ModelAcc>()

        database.useReaderConnection { conn ->
            conn.usePrepared(
                "SELECT `role`, `createdAt`, `modelSnapshotJson`, `usageJson` FROM `message_variants`"
            ) { s ->
                while (s.step()) {
                    val role = s.getText(0)
                    val createdAt = s.getLong(1)
                    if (role == "user") userCount++ else if (role == "assistant") assistantCount++

                    if (createdAt >= sevenDaysAgo) {
                        val bucket = ((createdAt - sevenDaysAgo) / 86_400_000L).toInt().coerceIn(0, 6)
                        dailyCounts[bucket]++
                    }

                    val usage = if (s.isNull(3)) null else {
                        runCatching { json.decodeFromString<MessageUsage>(s.getText(3)) }.getOrNull()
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

                    if (role == "assistant" && !s.isNull(2)) {
                        val snap = runCatching { json.decodeFromString<ModelSnapshot>(s.getText(2)) }.getOrNull()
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

        val dayFmt = SimpleDateFormat("MM/dd", Locale.getDefault())
        val dailyStats = dayStarts.mapIndexed { idx, ts ->
            DailyActivityStat(dayLabel = dayFmt.format(Date(ts)), messageCount = dailyCounts[idx])
        }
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

        UsageStatsSnapshot(
            totalConversations = totalConversations,
            totalUserMessages = userCount,
            totalAssistantReplies = assistantCount,
            totalPromptTokens = promptTokens,
            totalCompletionTokens = completionTokens,
            totalCachedTokens = cachedTokens,
            totalReasoningTokens = reasoningTokens,
            activeDaysLast7 = dailyCounts.count { it > 0 },
            messagesLast7Days = dailyCounts.sum(),
            dailyActivity = dailyStats,
            topModels = topModels,
            topRoles = roleCounts
        )
    }

    private fun buildLast7DayStarts(): List<Long> {
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val todayStart = cal.timeInMillis
        return (6 downTo 0).map { offset -> todayStart - offset * 86_400_000L }
    }
}
