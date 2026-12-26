package dev.onlychat.app.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
sealed interface MessagePart {
    val metadataJson: String?

    @Serializable
    @SerialName("text")
    data class Text(
        val text: String,
        override val metadataJson: String? = null
    ) : MessagePart

    @Serializable
    @SerialName("reasoning")
    data class Reasoning(
        val text: String,
        val durationMs: Long? = null,
        override val metadataJson: String? = null
    ) : MessagePart

    @Serializable
    @SerialName("error")
    data class Error(
        val message: String,
        override val metadataJson: String? = null
    ) : MessagePart

    @Serializable
    @SerialName("attachment")
    data class Attachment(
        val uriPath: String,
        val displayName: String,
        val mimeType: String,
        val sizeBytes: Long = 0L,
        val isImage: Boolean = false,
        override val metadataJson: String? = null
    ) : MessagePart

    @Serializable
    @SerialName("blocked")
    data class Blocked(
        val reasonCode: String,
        val providerLabel: String = "",
        val stage: String = "",
        val detail: String? = null,
        val categories: List<String> = emptyList(),
        override val metadataJson: String? = null
    ) : MessagePart

    @Serializable
    @SerialName("citations")
    data class Citations(
        val queries: List<String> = emptyList(),
        val sources: List<CitationSource> = emptyList(),
        val engine: String = "",
        override val metadataJson: String? = null
    ) : MessagePart

    @Serializable
    @SerialName("research_log")
    data class ResearchLog(
        val rounds: Int = 1,
        val backendLabel: String = "",
        val steps: List<ResearchLogStep> = emptyList(),
        val totalSources: Int = 0,
        override val metadataJson: String? = null
    ) : MessagePart
}

@Serializable
data class ResearchLogStep(
    val round: Int,
    val action: String,
    val detail: String
)

@Serializable
data class CitationSource(
    val title: String,
    val url: String,
    val snippet: String = ""
)

@Serializable
data class ModelSnapshot(
    val providerType: ProviderType,
    val providerName: String,
    val baseModelId: String,
    val effectiveModelId: String
)

@Serializable
data class MessageUsage(
    val promptTokens: Int? = null,
    val completionTokens: Int? = null,
    val cachedTokens: Int? = null,
    val cacheCreationTokens: Int? = null,
    val reasoningTokens: Int? = null,
    val totalTokens: Int? = null,
    val ttftMs: Long? = null,
    val totalMs: Long? = null,
    val actualProvider: String? = null
)

@Serializable
data class WireTrace(
    val url: String,
    val method: String = "POST",
    val requestHeaders: Map<String, String> = emptyMap(),
    val requestBody: String = "",
    val responseStatus: Int? = null,
    val responseHeaders: Map<String, String>? = null,
    val actualProvider: String? = null,
    val finishReason: String? = null,
    val promptFeedbackJson: String? = null,
    val safetyRatingsJson: String? = null,
    val groundingSummaryJson: String? = null,
    val rawResponseTail: String? = null,
    val errorMessage: String? = null,
    val usage: MessageUsage? = null
)

object MessageRole {
    const val USER = "user"
    const val ASSISTANT = "assistant"
    const val SYSTEM = "system"
}

object VariantStatus {
    const val STREAMING = "streaming"
    const val SUCCESS = "success"
    const val ERROR = "error"
    const val STOPPED = "stopped"
}
