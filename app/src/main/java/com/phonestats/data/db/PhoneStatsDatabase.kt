package com.phonestats.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        AppSessionEntity::class,
        NotificationEventEntity::class,
        AppMetadataEntity::class,
        SyncStateEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class PhoneStatsDatabase : RoomDatabase() {
    abstract fun sessionDao(): SessionDao
    abstract fun notificationDao(): NotificationDao
    abstract fun appMetadataDao(): AppMetadataDao
    abstract fun syncStateDao(): SyncStateDao

    companion object {
        const val DB_NAME = "phonestats.db"

        fun create(context: Context): PhoneStatsDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                PhoneStatsDatabase::class.java,
                DB_NAME
            ).build()
        }
    }
}
