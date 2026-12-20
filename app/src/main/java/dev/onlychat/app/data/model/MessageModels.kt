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
}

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
    val actualProvider: String? = null,
    val errorMessage: String? = null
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
