package dev.onlychat.app.data.db

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

data class MessageNodeWithVariants(
    @Embedded val node: MessageNodeEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "nodeId"
    )
    val variants: List<MessageVariantEntity>
)

@Dao
interface ProviderDao {
    @Query("SELECT * FROM providers ORDER BY sortOrder ASC, name ASC")
    fun observeAll(): Flow<List<ProviderEntity>>

    @Query("SELECT * FROM providers ORDER BY sortOrder ASC, name ASC")
    suspend fun getAll(): List<ProviderEntity>

    @Query("SELECT * FROM providers WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ProviderEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(provider: ProviderEntity)

    @Query("DELETE FROM providers WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("SELECT COUNT(*) FROM providers")
    suspend fun count(): Int
}

@Dao
interface ModelPresetDao {
    @Query("SELECT * FROM model_presets ORDER BY isFavorite DESC, displayName ASC")
    fun observeAll(): Flow<List<ModelPresetEntity>>

    @Query("SELECT * FROM model_presets WHERE providerId = :providerId ORDER BY isFavorite DESC, displayName ASC")
    fun observeByProvider(providerId: String): Flow<List<ModelPresetEntity>>

    @Query("SELECT * FROM model_presets WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ModelPresetEntity?

    @Query("SELECT * FROM model_presets WHERE providerId = :providerId AND baseModelId = :baseModelId LIMIT 1")
    suspend fun findByProviderAndModel(providerId: String, baseModelId: String): ModelPresetEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(model: ModelPresetEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(models: List<ModelPresetEntity>)

    @Query("DELETE FROM model_presets WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface PromptModuleDao {
    @Query("SELECT * FROM prompt_modules ORDER BY sortOrder ASC, updatedAt DESC")
    fun observeAll(): Flow<List<PromptModuleEntity>>

    @Query("SELECT * FROM prompt_modules ORDER BY sortOrder ASC, updatedAt DESC")
    suspend fun getAll(): List<PromptModuleEntity>

    @Query("SELECT * FROM prompt_modules WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): PromptModuleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(module: PromptModuleEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(modules: List<PromptModuleEntity>)

    @Query("DELETE FROM prompt_modules WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("SELECT COUNT(*) FROM prompt_modules")
    suspend fun count(): Int
}

@Dao
interface AssistantDao {
    @Query("SELECT * FROM assistants ORDER BY isDefault DESC, sortOrder ASC, updatedAt DESC")
    fun observeAll(): Flow<List<AssistantEntity>>

    @Query("SELECT * FROM assistants ORDER BY isDefault DESC, sortOrder ASC, updatedAt DESC")
    suspend fun getAll(): List<AssistantEntity>

    @Query("SELECT * FROM assistants WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): AssistantEntity?

    @Query("SELECT * FROM assistants WHERE sourceApp = :sourceApp AND externalId = :externalId LIMIT 1")
    suspend fun findByExternalId(sourceApp: String, externalId: String): AssistantEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(assistant: AssistantEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(assistants: List<AssistantEntity>)

    @Query("DELETE FROM assistants WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("SELECT COUNT(*) FROM assistants")
    suspend fun count(): Int
}

@Dao
interface ConversationDao {
    @Query(
        """
        SELECT id, title, preview, isPinned, updatedAt, assistantId, activeProviderId, activeModelId
        FROM conversations
        ORDER BY isPinned DESC, updatedAt DESC
        """
    )
    fun observeSummaries(): Flow<List<ConversationSummary>>

    @Query(
        """
        SELECT DISTINCT c.id, c.title, c.preview, c.isPinned, c.updatedAt, c.assistantId, c.activeProviderId, c.activeModelId
        FROM conversations c
        LEFT JOIN message_variants v ON v.conversationId = c.id
        LEFT JOIN message_variants_fts fts ON fts.rowid = v.rowid
        WHERE c.title LIKE '%' || :query || '%' OR fts.plainText MATCH :ftsQuery
        ORDER BY c.isPinned DESC, c.updatedAt DESC
        LIMIT 100
        """
    )
    suspend fun searchSummaries(query: String, ftsQuery: String): List<ConversationSummary>

    @Query("SELECT * FROM conversations WHERE id = :id LIMIT 1")
    fun observeById(id: String): Flow<ConversationEntity?>

    @Query("SELECT * FROM conversations WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ConversationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(conversation: ConversationEntity)

    @Update
    suspend fun update(conversation: ConversationEntity)

    @Query("UPDATE conversations SET title = :title, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateTitle(id: String, title: String, updatedAt: Long)

    @Query("UPDATE conversations SET preview = :preview, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updatePreview(id: String, preview: String, updatedAt: Long)

    @Query("UPDATE conversations SET isPinned = :pinned WHERE id = :id")
    suspend fun setPinned(id: String, pinned: Boolean)

    @Query("UPDATE conversations SET policyOverrideJson = :policyJson, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updatePolicy(id: String, policyJson: String, updatedAt: Long)

    @Query("UPDATE conversations SET activeProviderId = :providerId, activeModelId = :modelId, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateActiveModel(id: String, providerId: String?, modelId: String?, updatedAt: Long)

    @Query("UPDATE conversations SET assistantId = :assistantId, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateAssistant(id: String, assistantId: String, updatedAt: Long)

    @Query("UPDATE conversations SET assistantId = :toAssistantId WHERE assistantId = :fromAssistantId")
    suspend fun reassignAssistant(fromAssistantId: String, toAssistantId: String)

    @Query("SELECT * FROM conversations WHERE sourceApp = :sourceApp AND externalId = :externalId LIMIT 1")
    suspend fun findByExternalId(sourceApp: String, externalId: String): ConversationEntity?

    @Query("SELECT externalId FROM conversations WHERE sourceApp = :sourceApp AND externalId IS NOT NULL")
    suspend fun getAllExternalIds(sourceApp: String): List<String>

    @Query("SELECT contentHash FROM conversations WHERE contentHash IS NOT NULL")
    suspend fun getAllContentHashes(): List<String>

    @Query("DELETE FROM conversations WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface MessageDao {
    @Transaction
    @Query("SELECT * FROM message_nodes WHERE conversationId = :conversationId ORDER BY nodeIndex ASC")
    fun observeNodesWithVariants(conversationId: String): Flow<List<MessageNodeWithVariants>>

    @Transaction
    @Query("SELECT * FROM message_nodes WHERE conversationId = :conversationId ORDER BY nodeIndex ASC")
    suspend fun getNodesWithVariants(conversationId: String): List<MessageNodeWithVariants>

    @Query("SELECT COALESCE(MAX(nodeIndex), -1) FROM message_nodes WHERE conversationId = :conversationId")
    suspend fun getMaxNodeIndex(conversationId: String): Int

    @Query("SELECT COALESCE(MAX(variantIndex), -1) FROM message_variants WHERE nodeId = :nodeId")
    suspend fun getMaxVariantIndex(nodeId: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNode(node: MessageNodeEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNodes(nodes: List<MessageNodeEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVariant(variant: MessageVariantEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVariants(variants: List<MessageVariantEntity>)

    @Update
    suspend fun updateVariant(variant: MessageVariantEntity)

    @Query("UPDATE message_nodes SET selectedVariantIndex = :selectedIndex WHERE id = :nodeId")
    suspend fun selectVariant(nodeId: String, selectedIndex: Int)

    @Query("UPDATE message_nodes SET isBookmarked = :bookmarked WHERE id = :nodeId")
    suspend fun setBookmarked(nodeId: String, bookmarked: Boolean)

    @Query("SELECT * FROM message_nodes WHERE id = :id LIMIT 1")
    suspend fun getNodeById(id: String): MessageNodeEntity?

    @Query("SELECT * FROM message_variants WHERE id = :id LIMIT 1")
    suspend fun getVariantById(id: String): MessageVariantEntity?

    @Query("DELETE FROM message_nodes WHERE id = :nodeId")
    suspend fun deleteNode(nodeId: String)

    @Query("DELETE FROM message_nodes WHERE conversationId = :conversationId")
    suspend fun deleteAllNodesForConversation(conversationId: String)

    @Query("DELETE FROM message_nodes WHERE conversationId = :conversationId AND nodeIndex > :afterIndex")
    suspend fun deleteNodesAfter(conversationId: String, afterIndex: Int)
}
