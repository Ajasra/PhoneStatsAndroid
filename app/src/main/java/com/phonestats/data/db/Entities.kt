package com.phonestats.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "app_sessions",
    indices = [
        Index(name = "idx_sessions_date_pkg", value = ["date_ymd", "package_name"]),
        Index(name = "idx_sessions_start", value = ["start_time_ms"])
    ]
)
data class AppSessionEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    @ColumnInfo(name = "package_name")
    val packageName: String,
    @ColumnInfo(name = "start_time_ms")
    val startTimeMs: Long,
    @ColumnInfo(name = "end_time_ms")
    val endTimeMs: Long,
    @ColumnInfo(name = "duration_ms")
    val durationMs: Long,
    @ColumnInfo(name = "date_ymd")
    val dateYmd: Int,
    @ColumnInfo(name = "slot_15m")
    val slot15m: Int,
    @ColumnInfo(name = "is_launch")
    val isLaunch: Boolean
)

@Entity(
    tableName = "notification_events",
    indices = [
        Index(name = "idx_notif_date_pkg", value = ["date_ymd", "package_name"]),
        Index(name = "idx_notif_time", value = ["posted_time_ms"])
    ]
)
data class NotificationEventEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    @ColumnInfo(name = "package_name")
    val packageName: String,
    @ColumnInfo(name = "posted_time_ms")
    val postedTimeMs: Long,
    @ColumnInfo(name = "date_ymd")
    val dateYmd: Int,
    @ColumnInfo(name = "slot_15m")
    val slot15m: Int
)

@Entity(tableName = "app_metadata")
data class AppMetadataEntity(
    @PrimaryKey
    @ColumnInfo(name = "package_name")
    val packageName: String,
    @ColumnInfo(name = "app_name")
    val appName: String,
    @ColumnInfo(name = "is_system_app")
    val isSystemApp: Boolean,
    @ColumnInfo(name = "is_excluded")
    val isExcluded: Boolean,
    @ColumnInfo(name = "last_updated_ms")
    val lastUpdatedMs: Long
)

@Entity(tableName = "sync_state")
data class SyncStateEntity(
    @PrimaryKey
    @ColumnInfo(name = "key")
    val key: String,
    @ColumnInfo(name = "value_long")
    val valueLong: Long
)
