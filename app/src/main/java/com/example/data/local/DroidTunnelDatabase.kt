package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        ServerEntity::class,
        ConfigEntity::class,
        PayloadTemplateEntity::class,
        SubscriptionEntity::class,
        RequestHistoryEntity::class,
        SplitTunnelAppEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class DroidTunnelDatabase : RoomDatabase() {
    abstract fun serverDao(): ServerDao
    abstract fun configDao(): ConfigDao
    abstract fun payloadTemplateDao(): PayloadTemplateDao
    abstract fun subscriptionDao(): SubscriptionDao
    abstract fun requestHistoryDao(): RequestHistoryDao
    abstract fun splitTunnelAppDao(): SplitTunnelAppDao

    companion object {
        @Volatile
        private var INSTANCE: DroidTunnelDatabase? = null

        fun getInstance(context: Context): DroidTunnelDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    DroidTunnelDatabase::class.java,
                    "droid_tunnel.db"
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
