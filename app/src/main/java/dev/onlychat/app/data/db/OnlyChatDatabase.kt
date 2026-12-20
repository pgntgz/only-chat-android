package dev.onlychat.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import dev.onlychat.app.data.model.DEFAULT_ASSISTANT_ID

@Database(
    entities = [
        PromptModuleEntity::class,
        AssistantEntity::class,
        ProviderEntity::class,
        ModelPresetEntity::class,
        ConversationEntity::class,
        MessageNodeEntity::class,
        MessageVariantEntity::class,
        MessageVariantFtsEntity::class
    ],
    version = 5,
    exportSchema = true
)
abstract class OnlyChatDatabase : RoomDatabase() {
    abstract fun promptModuleDao(): PromptModuleDao
    abstract fun assistantDao(): AssistantDao
    abstract fun providerDao(): ProviderDao
    abstract fun modelPresetDao(): ModelPresetDao
    abstract fun conversationDao(): ConversationDao
    abstract fun messageDao(): MessageDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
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
                db.execSQL(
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
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_assistants_sourceApp_externalId` ON `assistants` (`sourceApp`, `externalId`)"
                )
                db.execSQL(
                    "ALTER TABLE `conversations` ADD COLUMN `assistantId` TEXT NOT NULL DEFAULT '$DEFAULT_ASSISTANT_ID'"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_conversations_assistantId` ON `conversations` (`assistantId`)"
                )
                val now = System.currentTimeMillis()
                db.execSQL(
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
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `message_nodes` ADD COLUMN `isBookmarked` INTEGER NOT NULL DEFAULT 0"
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `assistants` ADD COLUMN `avatarPath` TEXT"
                )
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_message_variants_conversationId` ON `message_variants` (`conversationId`)"
                )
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
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
