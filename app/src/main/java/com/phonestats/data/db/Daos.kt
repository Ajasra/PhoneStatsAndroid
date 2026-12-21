package com.phonestats.data.db

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

data class AppSessionAggRow(
    @ColumnInfo(name = "package_name") val packageName: String,
    @ColumnInfo(name = "total_duration_ms") val totalDurationMs: Long,
    @ColumnInfo(name = "open_count") val openCount: Int
)

data class AppNotifAggRow(
    @ColumnInfo(name = "package_name") val packageName: String,
    @ColumnInfo(name = "notification_count") val notificationCount: Int
)

data class SlotAggRow(
    @ColumnInfo(name = "date_ymd") val dateYmd: Int,
    @ColumnInfo(name = "slot_15m") val slot15m: Int,
    @ColumnInfo(name = "package_name") val packageName: String,
    @ColumnInfo(name = "total_duration_ms") val totalDurationMs: Long,
    @ColumnInfo(name = "open_count") val openCount: Int
)

data class SlotNotifAggRow(
    @ColumnInfo(name = "date_ymd") val dateYmd: Int,
    @ColumnInfo(name = "slot_15m") val slot15m: Int,
    @ColumnInfo(name = "package_name") val packageName: String,
    @ColumnInfo(name = "notification_count") val notificationCount: Int
)

@Dao
interface SessionDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(sessions: List<AppSessionEntity>)

    @Query("DELETE FROM app_sessions WHERE start_time_ms >= :windowStartMs")
    suspend fun deleteFrom(windowStartMs: Long)

    @Transaction
    suspend fun replaceFrom(windowStartMs: Long, sessions: List<AppSessionEntity>) {
        deleteFrom(windowStartMs)
        if (sessions.isNotEmpty()) {
            insertAll(sessions)
        }
    }

    @Query(
        """
        SELECT package_name, SUM(duration_ms) AS total_duration_ms,
               SUM(CASE WHEN is_launch THEN 1 ELSE 0 END) AS open_count
        FROM app_sessions
        WHERE date_ymd BETWEEN :fromYmd AND :toYmd
        GROUP BY package_name
        """
    )
    suspend fun getAppTotals(fromYmd: Int, toYmd: Int): List<AppSessionAggRow>

    @Query(
        """
        SELECT date_ymd, slot_15m, package_name, SUM(duration_ms) AS total_duration_ms,
               SUM(CASE WHEN is_launch THEN 1 ELSE 0 END) AS open_count
        FROM app_sessions
        WHERE date_ymd BETWEEN :fromYmd AND :toYmd
        GROUP BY date_ymd, slot_15m, package_name
        ORDER BY date_ymd ASC, slot_15m ASC
        """
    )
    suspend fun getSlotTotals(fromYmd: Int, toYmd: Int): List<SlotAggRow>

    @Query(
        """
        SELECT * FROM app_sessions
        WHERE date_ymd BETWEEN :fromYmd AND :toYmd
        ORDER BY start_time_ms ASC
        """
    )
    suspend fun getSessionsInRange(fromYmd: Int, toYmd: Int): List<AppSessionEntity>

    @Query("DELETE FROM app_sessions WHERE date_ymd < :cutoffYmd")
    suspend fun deleteOlderThan(cutoffYmd: Int)

    @Query("DELETE FROM app_sessions")
    suspend fun deleteAll()
}

@Dao
interface NotificationDao {
    @Insert
    suspend fun insert(event: NotificationEventEntity)

    @Query(
        """
        SELECT package_name, COUNT(*) AS notification_count
        FROM notification_events
        WHERE date_ymd BETWEEN :fromYmd AND :toYmd
        GROUP BY package_name
        """
    )
    suspend fun getAppCounts(fromYmd: Int, toYmd: Int): List<AppNotifAggRow>

    @Query(
        """
        SELECT date_ymd, slot_15m, package_name, COUNT(*) AS notification_count
        FROM notification_events
        WHERE date_ymd BETWEEN :fromYmd AND :toYmd
        GROUP BY date_ymd, slot_15m, package_name
        ORDER BY date_ymd ASC, slot_15m ASC
        """
    )
    suspend fun getSlotCounts(fromYmd: Int, toYmd: Int): List<SlotNotifAggRow>

    @Query("DELETE FROM notification_events WHERE date_ymd < :cutoffYmd")
    suspend fun deleteOlderThan(cutoffYmd: Int)

    @Query("DELETE FROM notification_events")
    suspend fun deleteAll()
}

@Dao
interface AppMetadataDao {
    @Query("SELECT * FROM app_metadata ORDER BY app_name COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<AppMetadataEntity>>

    @Query("SELECT * FROM app_metadata")
    suspend fun getAll(): List<AppMetadataEntity>

    @Query("SELECT * FROM app_metadata WHERE package_name = :packageName LIMIT 1")
    suspend fun getByPackage(packageName: String): AppMetadataEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<AppMetadataEntity>)

    @Query("UPDATE app_metadata SET is_excluded = :excluded WHERE package_name = :packageName")
    suspend fun setExcluded(packageName: String, excluded: Boolean)

    @Query("DELETE FROM app_metadata")
    suspend fun deleteAll()
}

@Dao
interface SyncStateDao {
    @Query("SELECT value_long FROM sync_state WHERE key = :key LIMIT 1")
    suspend fun getValue(key: String): Long?

    @Query("SELECT value_long FROM sync_state WHERE key = :key LIMIT 1")
    fun observeValue(key: String): Flow<Long?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(entry: SyncStateEntity)

    @Query("DELETE FROM sync_state")
    suspend fun deleteAll()
}
