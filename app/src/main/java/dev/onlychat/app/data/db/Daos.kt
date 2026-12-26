package dev.onlychat.app.data.db

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RawQuery
import androidx.room.Relation
import androidx.room.RoomRawQuery
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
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

    @Upsert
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

    @Query("SELECT * FROM model_presets ORDER BY isFavorite DESC, displayName ASC")
    suspend fun getAll(): List<ModelPresetEntity>

    @Query("SELECT * FROM model_presets WHERE providerId = :providerId ORDER BY isFavorite DESC, displayName ASC")
    suspend fun getByProvider(providerId: String): List<ModelPresetEntity>

    @Query("SELECT * FROM model_presets WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ModelPresetEntity?

    @Query("SELECT * FROM model_presets WHERE providerId = :providerId AND baseModelId = :baseModelId LIMIT 1")
    suspend fun findByProviderAndModel(providerId: String, baseModelId: String): ModelPresetEntity?

    @Upsert
    suspend fun upsert(model: ModelPresetEntity)

    @Upsert
    suspend fun upsertAll(models: List<ModelPresetEntity>)

    @Query("UPDATE model_presets SET isFavorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: String, favorite: Boolean)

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

    @Upsert
    suspend fun upsert(module: PromptModuleEntity)

    @Upsert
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

    @Upsert
    suspend fun upsert(assistant: AssistantEntity)

    @Upsert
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
        SELECT id, title, preview, isPinned, updatedAt, assistantId, activeProviderId, activeModelId, isResearchMode
        FROM conversations
        ORDER BY isPinned DESC, updatedAt DESC
        """
    )
    fun observeSummaries(): Flow<List<ConversationSummary>>

    @Query(
        """
        SELECT c.id, c.title, c.preview, c.isPinned, c.updatedAt, c.assistantId, c.activeProviderId, c.activeModelId,
               (
                   SELECT v.plainText
                   FROM message_variants v
                   WHERE v.conversationId = c.id
                     AND v.plainText LIKE :pattern ESCAPE '\'
                   LIMIT 1
               ) AS matchedText
        FROM conversations c
        WHERE (:assistantId IS NULL OR c.assistantId = :assistantId)
          AND (
              c.title LIKE :pattern ESCAPE '\'
              OR c.preview LIKE :pattern ESCAPE '\'
              OR c.id IN (
                  SELECT DISTINCT v2.conversationId
                  FROM message_variants v2
                  WHERE v2.plainText LIKE :pattern ESCAPE '\'
              )
          )
        ORDER BY c.isPinned DESC, c.updatedAt DESC
        LIMIT 150
        """
    )
    suspend fun searchConversationsV2(pattern: String, assistantId: String?): List<SearchMatchRow>

    @RawQuery
    suspend fun searchConversationsRaw(query: RoomRawQuery): List<SearchMatchRow>

    @Query("SELECT * FROM conversations WHERE id IN (:ids)")
    suspend fun getByIds(ids: List<String>): List<ConversationEntity>

    @Query("SELECT id, assistantId, title FROM conversations")
    suspend fun getAllForIndex(): List<ConversationIndexRow>

    @Query("SELECT COUNT(*) FROM conversations")
    suspend fun count(): Int

    @Query("SELECT * FROM conversations WHERE id = :id LIMIT 1")
    fun observeById(id: String): Flow<ConversationEntity?>

    @Query("SELECT * FROM conversations WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ConversationEntity?

    @Upsert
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

    @Query("UPDATE conversations SET promptOverrideJson = :promptOverrideJson, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updatePromptOverride(id: String, promptOverrideJson: String, updatedAt: Long)

    @Query("UPDATE conversations SET isResearchMode = :isResearchMode, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateResearchMode(id: String, isResearchMode: Boolean, updatedAt: Long)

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

    @Upsert
    suspend fun insertNode(node: MessageNodeEntity)

    @Upsert
    suspend fun insertNodes(nodes: List<MessageNodeEntity>)

    @Upsert
    suspend fun insertVariant(variant: MessageVariantEntity)

    @Upsert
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

    @Query("UPDATE message_variants SET status = :newStatus WHERE LOWER(status) = 'streaming'")
    suspend fun recoverStaleStreamingVariants(newStatus: String = "stopped"): Int

    @Query("SELECT COUNT(*) FROM message_variants WHERE plainText != ''")
    suspend fun countIndexableVariants(): Int

    @Query(
        """
        SELECT v.id AS variantId, v.nodeId AS nodeId, v.conversationId AS conversationId,
               c.assistantId AS assistantId, v.plainText AS plainText
        FROM message_variants v
        INNER JOIN conversations c ON c.id = v.conversationId
        WHERE v.plainText != ''
          AND v.id > :afterVariantId
        ORDER BY v.id ASC
        LIMIT :limit
        """
    )
    suspend fun getVariantsForIndexAfter(afterVariantId: String, limit: Int): List<VariantIndexRow>

    @Query("SELECT id, nodeId, conversationId, plainText FROM message_variants WHERE id IN (:ids)")
    suspend fun getVariantsByIds(ids: List<String>): List<VariantSnippetRow>

    @Query("SELECT id FROM message_nodes WHERE conversationId = :conversationId AND nodeIndex > :afterIndex")
    suspend fun getNodeIdsAfter(conversationId: String, afterIndex: Int): List<String>

    @Query("SELECT id FROM message_variants WHERE nodeId = :nodeId")
    suspend fun getVariantIdsByNode(nodeId: String): List<String>

    @Query("SELECT id FROM message_variants WHERE nodeId IN (:nodeIds)")
    suspend fun getVariantIdsByNodes(nodeIds: List<String>): List<String>
}

@Dao
interface SyncTombstoneDao {
    @Query("SELECT * FROM sync_tombstones")
    fun observeAll(): Flow<List<SyncTombstoneEntity>>

    @Query("SELECT * FROM sync_tombstones")
    suspend fun getAll(): List<SyncTombstoneEntity>

    @Upsert
    suspend fun upsert(tombstone: SyncTombstoneEntity)

    @Query("DELETE FROM sync_tombstones WHERE entityType = :entityType AND entityId = :entityId")
    suspend fun delete(entityType: String, entityId: String)

    @Query("DELETE FROM sync_tombstones WHERE deletedAt < :cutoffMs")
    suspend fun deleteOlderThan(cutoffMs: Long)
}

data class ConversationIndexRow(
    val id: String,
    val assistantId: String,
    val title: String
)

data class VariantIndexRow(
    val variantId: String,
    val nodeId: String,
    val conversationId: String,
    val assistantId: String,
    val plainText: String
)

data class VariantSnippetRow(
    val id: String,
    val nodeId: String,
    val conversationId: String,
    val plainText: String
)
