package dev.onlychat.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import dev.onlychat.app.data.model.DEFAULT_ASSISTANT_ID
import dev.onlychat.app.data.model.PolicyMerger
import kotlinx.coroutines.Dispatchers

@Database(
    entities = [
        PromptModuleEntity::class,
        AssistantEntity::class,
        ProviderEntity::class,
        ModelPresetEntity::class,
        ConversationEntity::class,
        MessageNodeEntity::class,
        MessageVariantEntity::class,
        SyncTombstoneEntity::class
    ],
    version = 8,
    exportSchema = true
)
abstract class OnlyChatDatabase : RoomDatabase() {
    abstract fun promptModuleDao(): PromptModuleDao
    abstract fun assistantDao(): AssistantDao
    abstract fun providerDao(): ProviderDao
    abstract fun modelPresetDao(): ModelPresetDao
    abstract fun conversationDao(): ConversationDao
    abstract fun messageDao(): MessageDao
    abstract fun syncTombstoneDao(): SyncTombstoneDao

    companion object {
        const val FTS_TABLE_NAME = "message_search_fts"
        const val FTS_MAP_TABLE_NAME = "fts_doc_map"

        val CREATE_FTS5_SQL = """
            CREATE VIRTUAL TABLE IF NOT EXISTS `$FTS_TABLE_NAME` USING fts5(
                variantId UNINDEXED,
                nodeId UNINDEXED,
                conversationId UNINDEXED,
                assistantId UNINDEXED,
                titleTokens,
                contentTokens,
                tokenize = 'unicode61 remove_diacritics 2'
            )
        """.trimIndent()

        val CREATE_FTS_MAP_SQL = listOf(
            """
            CREATE TABLE IF NOT EXISTS `$FTS_MAP_TABLE_NAME` (
                `docKey` TEXT NOT NULL PRIMARY KEY,
                `ftsRowId` INTEGER NOT NULL,
                `nodeId` TEXT NOT NULL,
                `conversationId` TEXT NOT NULL,
                `assistantId` TEXT NOT NULL
            )
            """.trimIndent(),
            "CREATE INDEX IF NOT EXISTS `index_fts_doc_map_nodeId` ON `$FTS_MAP_TABLE_NAME` (`nodeId`)",
            "CREATE INDEX IF NOT EXISTS `index_fts_doc_map_conversationId` ON `$FTS_MAP_TABLE_NAME` (`conversationId`)",
            "CREATE INDEX IF NOT EXISTS `index_fts_doc_map_assistantId` ON `$FTS_MAP_TABLE_NAME` (`assistantId`)"
        )

        val POPULATE_FTS_MAP_SQL = """
            INSERT OR REPLACE INTO `$FTS_MAP_TABLE_NAME`
                (`docKey`, `ftsRowId`, `nodeId`, `conversationId`, `assistantId`)
            SELECT `variantId`, `rowid`, `nodeId`, `conversationId`, `assistantId`
            FROM `$FTS_TABLE_NAME`
        """.trimIndent()

        val DROP_LEGACY_FTS4_SQL = listOf(
            "DROP TRIGGER IF EXISTS `room_fts_content_sync_message_variants_fts_BEFORE_UPDATE`",
            "DROP TRIGGER IF EXISTS `room_fts_content_sync_message_variants_fts_BEFORE_DELETE`",
            "DROP TRIGGER IF EXISTS `room_fts_content_sync_message_variants_fts_AFTER_UPDATE`",
            "DROP TRIGGER IF EXISTS `room_fts_content_sync_message_variants_fts_AFTER_INSERT`",
            "DROP TABLE IF EXISTS `message_variants_fts`"
        )

        val FTS_CREATE_CALLBACK = object : Callback() {
            override fun onCreate(connection: SQLiteConnection) {
                super.onCreate(connection)
                connection.execSQL(CREATE_FTS5_SQL)
                CREATE_FTS_MAP_SQL.forEach { connection.execSQL(it) }
            }

            override fun onOpen(connection: SQLiteConnection) {
                super.onOpen(connection)
                // Self-heal if table was missing on any edge-case database
                connection.execSQL(CREATE_FTS5_SQL)
                CREATE_FTS_MAP_SQL.forEach { connection.execSQL(it) }
            }
        }

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(connection: SQLiteConnection) {
                connection.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `prompt_modules` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `content` TEXT NOT NULL,
                        `description` TEXT NOT NULL,
                        `sortOrder` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                connection.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `assistants` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `description` TEXT NOT NULL,
                        `corePrompt` TEXT NOT NULL,
                        `moduleIdsJson` TEXT NOT NULL,
                        `defaultProviderId` TEXT,
                        `defaultModelId` TEXT,
                        `defaultPolicyJson` TEXT NOT NULL,
                        `isDefault` INTEGER NOT NULL,
                        `sourceApp` TEXT,
                        `externalId` TEXT,
                        `sortOrder` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                connection.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_assistants_sourceApp_externalId` ON `assistants` (`sourceApp`, `externalId`)"
                )
                connection.execSQL(
                    "ALTER TABLE `conversations` ADD COLUMN `assistantId` TEXT NOT NULL DEFAULT '$DEFAULT_ASSISTANT_ID'"
                )
                connection.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_conversations_assistantId` ON `conversations` (`assistantId`)"
                )
                val now = System.currentTimeMillis()
                connection.execSQL(
                    """
                    INSERT OR IGNORE INTO `assistants` (
                        `id`, `name`, `description`, `corePrompt`, `moduleIdsJson`,
                        `defaultProviderId`, `defaultModelId`, `defaultPolicyJson`,
                        `isDefault`, `sourceApp`, `externalId`, `sortOrder`, `createdAt`, `updatedAt`
                    ) VALUES (
                        '$DEFAULT_ASSISTANT_ID', '默认助手', '未归类对话的默认角色', '', '[]',
                        NULL, NULL, '{}', 1, NULL, NULL, 0, $now, $now
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(connection: SQLiteConnection) {
                connection.execSQL(
                    "ALTER TABLE `message_nodes` ADD COLUMN `isBookmarked` INTEGER NOT NULL DEFAULT 0"
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(connection: SQLiteConnection) {
                connection.execSQL(
                    "ALTER TABLE `assistants` ADD COLUMN `avatarPath` TEXT"
                )
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(connection: SQLiteConnection) {
                connection.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_message_variants_conversationId` ON `message_variants` (`conversationId`)"
                )
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(connection: SQLiteConnection) {
                DROP_LEGACY_FTS4_SQL.forEach { sql ->
                    connection.execSQL(sql)
                }
                connection.execSQL(CREATE_FTS5_SQL)
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(connection: SQLiteConnection) {
                // Step A: In-place redaction of historical wireTraceJson rows
                val traceUpdates = mutableListOf<Pair<String, String>>()
                val traceStmt = connection.prepare(
                    "SELECT `id`, `wireTraceJson` FROM `message_variants` WHERE `wireTraceJson` IS NOT NULL AND `wireTraceJson` != ''"
                )
                try {
                    while (traceStmt.step()) {
                        val id = traceStmt.getText(0)
                        val raw = traceStmt.getText(1)
                        val redacted = PolicyMerger.redactWireTraceJson(raw)
                        if (redacted != raw) {
                            traceUpdates += id to redacted
                        }
                    }
                } finally {
                    traceStmt.close()
                }
                if (traceUpdates.isNotEmpty()) {
                    val upd = connection.prepare("UPDATE `message_variants` SET `wireTraceJson` = ? WHERE `id` = ?")
                    try {
                        for ((id, redacted) in traceUpdates) {
                            upd.bindText(1, redacted)
                            upd.bindText(2, id)
                            upd.step()
                            upd.reset()
                        }
                    } finally {
                        upd.close()
                    }
                }

                // Step B: Deduplicate model_presets by (providerId, baseModelId) and remap references
                data class RawModelRow(
                    val id: String,
                    val providerId: String,
                    val baseModelId: String,
                    val isFavorite: Boolean,
                    val hasPolicy: Boolean
                )

                val refCounts = mutableMapOf<String, Int>()
                val convRefStmt = connection.prepare(
                    "SELECT `activeModelId`, COUNT(*) FROM `conversations` WHERE `activeModelId` IS NOT NULL GROUP BY `activeModelId`"
                )
                try {
                    while (convRefStmt.step()) {
                        val mid = convRefStmt.getText(0)
                        refCounts[mid] = (refCounts[mid] ?: 0) + convRefStmt.getLong(1).toInt()
                    }
                } finally {
                    convRefStmt.close()
                }
                val asstRefStmt = connection.prepare(
                    "SELECT `defaultModelId`, COUNT(*) FROM `assistants` WHERE `defaultModelId` IS NOT NULL GROUP BY `defaultModelId`"
                )
                try {
                    while (asstRefStmt.step()) {
                        val mid = asstRefStmt.getText(0)
                        refCounts[mid] = (refCounts[mid] ?: 0) + asstRefStmt.getLong(1).toInt()
                    }
                } finally {
                    asstRefStmt.close()
                }

                val allModels = mutableListOf<RawModelRow>()
                val modelStmt = connection.prepare(
                    "SELECT `id`, `providerId`, `baseModelId`, `isFavorite`, `defaultPolicyJson` FROM `model_presets`"
                )
                try {
                    while (modelStmt.step()) {
                        val id = modelStmt.getText(0)
                        val providerId = modelStmt.getText(1)
                        val baseModelId = modelStmt.getText(2)
                        val isFav = modelStmt.getLong(3) != 0L
                        val policy = modelStmt.getText(4).trim()
                        allModels += RawModelRow(
                            id = id,
                            providerId = providerId,
                            baseModelId = baseModelId,
                            isFavorite = isFav,
                            hasPolicy = policy.isNotEmpty() && policy != "{}"
                        )
                    }
                } finally {
                    modelStmt.close()
                }

                val remaps = mutableListOf<Pair<String, String>>() // loserId -> survivorId
                allModels.groupBy { it.providerId to it.baseModelId }.values
                    .filter { it.size > 1 }
                    .forEach { group ->
                        val sorted = group.sortedWith(
                            compareByDescending<RawModelRow> { it.isFavorite }
                                .thenByDescending { it.hasPolicy }
                                .thenByDescending { refCounts[it.id] ?: 0 }
                                .thenBy { it.id }
                        )
                        val survivor = sorted.first()
                        for (loser in sorted.drop(1)) {
                            remaps += loser.id to survivor.id
                        }
                    }

                if (remaps.isNotEmpty()) {
                    val remapConv = connection.prepare("UPDATE `conversations` SET `activeModelId` = ? WHERE `activeModelId` = ?")
                    try {
                        for ((loserId, survivorId) in remaps) {
                            remapConv.bindText(1, survivorId)
                            remapConv.bindText(2, loserId)
                            remapConv.step()
                            remapConv.reset()
                        }
                    } finally {
                        remapConv.close()
                    }
                    val remapAsst = connection.prepare("UPDATE `assistants` SET `defaultModelId` = ? WHERE `defaultModelId` = ?")
                    try {
                        for ((loserId, survivorId) in remaps) {
                            remapAsst.bindText(1, survivorId)
                            remapAsst.bindText(2, loserId)
                            remapAsst.step()
                            remapAsst.reset()
                        }
                    } finally {
                        remapAsst.close()
                    }
                    val delModel = connection.prepare("DELETE FROM `model_presets` WHERE `id` = ?")
                    try {
                        for ((loserId, _) in remaps) {
                            delModel.bindText(1, loserId)
                            delModel.step()
                            delModel.reset()
                        }
                    } finally {
                        delModel.close()
                    }
                }

                connection.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_model_presets_providerId_baseModelId` ON `model_presets` (`providerId`, `baseModelId`)"
                )

                // Step C: Sync timestamps and tombstones table
                val now = System.currentTimeMillis()
                connection.execSQL(
                    "ALTER TABLE `providers` ADD COLUMN `updatedAt` INTEGER NOT NULL DEFAULT 0"
                )
                connection.execSQL(
                    "UPDATE `providers` SET `updatedAt` = $now WHERE `updatedAt` = 0"
                )
                connection.execSQL(
                    "ALTER TABLE `model_presets` ADD COLUMN `updatedAt` INTEGER NOT NULL DEFAULT 0"
                )
                connection.execSQL(
                    "UPDATE `model_presets` SET `updatedAt` = $now WHERE `updatedAt` = 0"
                )
                connection.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `sync_tombstones` (
                        `entityType` TEXT NOT NULL,
                        `entityId` TEXT NOT NULL,
                        `deletedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`entityType`, `entityId`)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(connection: SQLiteConnection) {
                connection.execSQL(
                    "ALTER TABLE `conversations` ADD COLUMN `promptOverrideJson` TEXT NOT NULL DEFAULT '{}'"
                )
                connection.execSQL(
                    "ALTER TABLE `conversations` ADD COLUMN `isResearchMode` INTEGER NOT NULL DEFAULT 0"
                )
                CREATE_FTS_MAP_SQL.forEach { connection.execSQL(it) }
                connection.execSQL("DELETE FROM `$FTS_MAP_TABLE_NAME`")
                connection.execSQL(POPULATE_FTS_MAP_SQL)
            }
        }

        @Volatile
        private var INSTANCE: OnlyChatDatabase? = null

        fun getInstance(context: Context): OnlyChatDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    OnlyChatDatabase::class.java,
                    "onlychat.db"
                )
                    .setDriver(BundledSQLiteDriver())
                    .setQueryCoroutineContext(Dispatchers.IO)
                    .addCallback(FTS_CREATE_CALLBACK)
                    .addMigrations(
                        MIGRATION_1_2,
                        MIGRATION_2_3,
                        MIGRATION_3_4,
                        MIGRATION_4_5,
                        MIGRATION_5_6,
                        MIGRATION_6_7,
                        MIGRATION_7_8
                    )
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
