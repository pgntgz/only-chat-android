package dev.onlychat.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        ProviderEntity::class,
        ModelPresetEntity::class,
        ConversationEntity::class,
        MessageNodeEntity::class,
        MessageVariantEntity::class,
        MessageVariantFtsEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class OnlyChatDatabase : RoomDatabase() {
    abstract fun providerDao(): ProviderDao
    abstract fun modelPresetDao(): ModelPresetDao
    abstract fun conversationDao(): ConversationDao
    abstract fun messageDao(): MessageDao

    companion object {
        @Volatile
        private var INSTANCE: OnlyChatDatabase? = null

        fun getInstance(context: Context): OnlyChatDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    OnlyChatDatabase::class.java,
                    "onlychat.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
