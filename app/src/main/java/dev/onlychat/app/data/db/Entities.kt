package dev.onlychat.app.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import dev.onlychat.app.data.model.DEFAULT_ASSISTANT_ID

@Entity(tableName = "prompt_modules")
data class PromptModuleEntity(
    @PrimaryKey val id: String,
    val name: String,
    val content: String,
    val description: String = "",
    val sortOrder: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "assistants",
    indices = [
        Index(value = ["sourceApp", "externalId"])
    ]
)
data class AssistantEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String = "",
    val corePrompt: String = "",
    val moduleIdsJson: String = "[]",
    val defaultProviderId: String? = null,
    val defaultModelId: String? = null,
    val defaultPolicyJson: String = "{}",
    val avatarPath: String? = null,
    val isDefault: Boolean = false,
    val sourceApp: String? = null,
    val externalId: String? = null,
    val sortOrder: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "providers")
data class ProviderEntity(
    @PrimaryKey val id: String,
    val name: String,
    val type: String, // ProviderType.name
    val baseUrl: String,
    val apiKey: String = "",
    val defaultPolicyJson: String = "{}",
    val enabled: Boolean = true,
    val sortOrder: Int = 0,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "model_presets",
    foreignKeys = [
        ForeignKey(
            entity = ProviderEntity::class,
            parentColumns = ["id"],
            childColumns = ["providerId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index("providerId"),
        Index(value = ["providerId", "baseModelId"], unique = true)
    ]
)
data class ModelPresetEntity(
    @PrimaryKey val id: String,
    val providerId: String,
    val baseModelId: String,
    val displayName: String,
    val defaultPolicyJson: String = "{}",
    val contextLength: Int? = null,
    val isFavorite: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "sync_tombstones",
    primaryKeys = ["entityType", "entityId"]
)
data class SyncTombstoneEntity(
    val entityType: String,
    val entityId: String,
    val deletedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "conversations",
    indices = [
        Index("updatedAt"),
        Index("assistantId"),
        Index(value = ["sourceApp", "externalId"])
    ]
)
data class ConversationEntity(
    @PrimaryKey val id: String,
    val title: String,
    val assistantId: String = DEFAULT_ASSISTANT_ID,
    val systemPrompt: String = "",
    val promptOverrideJson: String = "{}",
    val isResearchMode: Boolean = false,
    val activeProviderId: String? = null,
    val activeModelId: String? = null,
    val policyOverrideJson: String = "{}",
    val preview: String = "",
    val isPinned: Boolean = false,
    val sourceApp: String? = null,
    val externalId: String? = null,
    val contentHash: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "message_nodes",
    foreignKeys = [
        ForeignKey(
            entity = ConversationEntity::class,
            parentColumns = ["id"],
            childColumns = ["conversationId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["conversationId", "nodeIndex"])]
)
data class MessageNodeEntity(
    @PrimaryKey val id: String,
    val conversationId: String,
    val nodeIndex: Int,
    val selectedVariantIndex: Int = 0,
    val isBookmarked: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "message_variants",
    foreignKeys = [
        ForeignKey(
            entity = MessageNodeEntity::class,
            parentColumns = ["id"],
            childColumns = ["nodeId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["nodeId", "variantIndex"]),
        Index(value = ["conversationId"])
    ]
)
data class MessageVariantEntity(
    @PrimaryKey val id: String,
    val nodeId: String,
    val conversationId: String,
    val variantIndex: Int,
    val role: String, // user | assistant | system
    val partsJson: String = "[]",
    val plainText: String = "",
    val status: String = "success",
    val modelSnapshotJson: String? = null,
    val usageJson: String? = null,
    val wireTraceJson: String? = null,
    val isContextCheckpoint: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val finishedAt: Long? = null
)

data class ConversationSummary(
    val id: String,
    val title: String,
    val preview: String,
    val isPinned: Boolean,
    val updatedAt: Long,
    val assistantId: String,
    val activeProviderId: String?,
    val activeModelId: String?,
    val isResearchMode: Boolean = false
)

data class SearchMatchRow(
    val id: String,
    val title: String,
    val preview: String,
    val isPinned: Boolean,
    val updatedAt: Long,
    val assistantId: String,
    val activeProviderId: String?,
    val activeModelId: String?,
    val matchedText: String?
)
