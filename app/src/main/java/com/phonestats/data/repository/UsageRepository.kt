package com.phonestats.data.repository

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import com.phonestats.data.collector.SessionReconstructor
import com.phonestats.data.collector.UsageEventRecord
import com.phonestats.data.db.AppMetadataEntity
import com.phonestats.data.db.AppSessionEntity
import com.phonestats.data.db.PhoneStatsDatabase
import com.phonestats.data.db.SyncStateEntity
import com.phonestats.util.PermissionUtils
import com.phonestats.util.TimeUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.time.LocalDate

class UsageRepository(
    private val context: Context,
    private val database: PhoneStatsDatabase,
    private val reconstructor: SessionReconstructor = SessionReconstructor()
) {
    private val sessionDao = database.sessionDao()
    private val notificationDao = database.notificationDao()
    private val metadataDao = database.appMetadataDao()
    private val syncStateDao = database.syncStateDao()

    fun observeLastSyncMs(): Flow<Long> {
        return syncStateDao.observeValue(KEY_LAST_USAGE_SYNC_MS).map { it ?: 0L }
    }

    fun observeHideSystemApps(): Flow<Boolean> {
        return syncStateDao.observeValue(KEY_HIDE_SYSTEM_APPS).map { (it ?: 1L) == 1L }
    }

    fun observeRetentionDays(): Flow<Int> {
        return syncStateDao.observeValue(KEY_RETENTION_DAYS).map { (it ?: 0L).toInt() }
    }

    fun observeAllAppMetadata(): Flow<List<AppMetadataEntity>> = metadataDao.observeAll()

    suspend fun setHideSystemApps(hide: Boolean) = withContext(Dispatchers.IO) {
        syncStateDao.put(SyncStateEntity(KEY_HIDE_SYSTEM_APPS, if (hide) 1L else 0L))
    }

    suspend fun setRetentionDays(days: Int) = withContext(Dispatchers.IO) {
        syncStateDao.put(SyncStateEntity(KEY_RETENTION_DAYS, days.toLong()))
    }

    suspend fun setAppExcluded(packageName: String, excluded: Boolean) = withContext(Dispatchers.IO) {
        metadataDao.setExcluded(packageName, excluded)
    }

    suspend fun getHideSystemApps(): Boolean = withContext(Dispatchers.IO) {
        (syncStateDao.getValue(KEY_HIDE_SYSTEM_APPS) ?: 1L) == 1L
    }

    suspend fun getRetentionDays(): Int = withContext(Dispatchers.IO) {
        (syncStateDao.getValue(KEY_RETENTION_DAYS) ?: 0L).toInt()
    }

    suspend fun syncUsageEvents(): Int = withContext(Dispatchers.IO) {
        if (!PermissionUtils.hasUsageAccess(context)) return@withContext 0

        val nowMs = System.currentTimeMillis()
        val lastSyncMs = syncStateDao.getValue(KEY_LAST_USAGE_SYNC_MS) ?: 0L
        val storedVersion = syncStateDao.getValue(KEY_RECONSTRUCTOR_VERSION) ?: 0L
        val needsFullResync = storedVersion < SessionReconstructor.RECONSTRUCTOR_VERSION

        val windowStartMs = if (lastSyncMs <= 0L || needsFullResync) {
            nowMs - INITIAL_BACKFILL_MS
        } else {
            (lastSyncMs - LOOKBACK_OVERLAP_MS).coerceAtLeast(nowMs - INITIAL_BACKFILL_MS)
        }

        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val usageEvents = usm.queryEvents(windowStartMs, nowMs)
        val records = mutableListOf<UsageEventRecord>()
        val event = UsageEvents.Event()

        while (usageEvents.hasNextEvent()) {
            usageEvents.getNextEvent(event)
            val pkg = event.packageName ?: continue
            val type = event.eventType
            if (isRelevantEventType(type)) {
                records.add(
                    UsageEventRecord(
                        packageName = pkg,
                        className = event.className,
                        eventType = type,
                        timestampMs = event.timeStamp
                    )
                )
            }
        }

        val result = reconstructor.reconstruct(records)
        val entities = result.segments.map { seg ->
            AppSessionEntity(
                packageName = seg.packageName,
                startTimeMs = seg.startTimeMs,
                endTimeMs = seg.endTimeMs,
                durationMs = seg.durationMs,
                dateYmd = seg.dateYmd,
                slot15m = seg.slot15m,
                isLaunch = seg.isLaunch
            )
        }

        sessionDao.replaceFrom(windowStartMs, entities)

        // Ensure metadata exists for all observed packages.
        val distinctPackages = entities.map { it.packageName }.toSet()
        if (distinctPackages.isNotEmpty()) {
            ensureAppMetadataBatch(distinctPackages)
        }

        // Advance cursor safely (before any still-open foreground session so next sync closes it).
        val nextCursorMs = result.openSessionStartMs ?: nowMs
        syncStateDao.put(SyncStateEntity(KEY_LAST_USAGE_SYNC_MS, nextCursorMs))
        syncStateDao.put(SyncStateEntity(KEY_RECONSTRUCTOR_VERSION, SessionReconstructor.RECONSTRUCTOR_VERSION))

        entities.size
    }

    suspend fun ensureAppMetadata(packageName: String) = withContext(Dispatchers.IO) {
        if (metadataDao.getByPackage(packageName) != null) return@withContext
        ensureAppMetadataBatch(setOf(packageName))
    }

    private suspend fun ensureAppMetadataBatch(packages: Set<String>) {
        val existing = metadataDao.getAll().associateBy { it.packageName }
        val pm = context.packageManager
        val launcherPackages = getLauncherPackages(pm)
        val nowMs = System.currentTimeMillis()
        val toUpsert = mutableListOf<AppMetadataEntity>()

        for (pkg in packages) {
            if (existing.containsKey(pkg)) continue
            val resolved = resolveAppInfo(pm, pkg, launcherPackages, nowMs)
            toUpsert.add(resolved)
        }
        if (toUpsert.isNotEmpty()) {
            metadataDao.upsertAll(toUpsert)
        }
    }

    private fun getLauncherPackages(pm: PackageManager): Set<String> {
        val intent = Intent(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_HOME) }
        return runCatching {
            pm.queryIntentActivities(intent, 0)
                .mapNotNull { it.activityInfo?.packageName }
                .toSet()
        }.getOrDefault(emptySet())
    }

    private fun resolveAppInfo(
        pm: PackageManager,
        packageName: String,
        launcherPackages: Set<String>,
        nowMs: Long
    ): AppMetadataEntity {
        val appInfo = runCatching {
            pm.getApplicationInfo(packageName, 0)
        }.getOrNull()

        val label = appInfo?.let {
            runCatching { pm.getApplicationLabel(it).toString() }.getOrNull()
        }?.takeIf { it.isNotBlank() } ?: packageName

        val isSystem = appInfo != null && (appInfo.flags and ApplicationInfo.FLAG_SYSTEM != 0) &&
            (appInfo.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP == 0)

        val isExcluded = packageName in launcherPackages || packageName == context.packageName

        return AppMetadataEntity(
            packageName = packageName,
            appName = label,
            isSystemApp = isSystem,
            isExcluded = isExcluded,
            lastUpdatedMs = nowMs
        )
    }

    suspend fun applyRetentionPolicy() = withContext(Dispatchers.IO) {
        val days = getRetentionDays()
        if (days <= 0) return@withContext
        val cutoffDate = LocalDate.now().minusDays(days.toLong())
        val cutoffYmd = TimeUtils.dateToYmd(cutoffDate)
        sessionDao.deleteOlderThan(cutoffYmd)
        notificationDao.deleteOlderThan(cutoffYmd)
    }

    suspend fun deleteAllData() = withContext(Dispatchers.IO) {
        sessionDao.deleteAll()
        notificationDao.deleteAll()
        metadataDao.deleteAll()
        syncStateDao.deleteAll()
    }

    private fun isRelevantEventType(type: Int): Boolean {
        return type == SessionReconstructor.EVENT_ACTIVITY_RESUMED ||
            type == SessionReconstructor.EVENT_ACTIVITY_PAUSED ||
            type == SessionReconstructor.EVENT_ACTIVITY_STOPPED ||
            type == SessionReconstructor.EVENT_SCREEN_NON_INTERACTIVE ||
            type == SessionReconstructor.EVENT_KEYGUARD_SHOWN ||
            type == SessionReconstructor.EVENT_DEVICE_SHUTDOWN
    }

    companion object {
        const val KEY_LAST_USAGE_SYNC_MS = "last_usage_sync_ms"
        const val KEY_RECONSTRUCTOR_VERSION = "reconstructor_version"
        const val KEY_HIDE_SYSTEM_APPS = "hide_system_apps"
        const val KEY_RETENTION_DAYS = "retention_days"

        private const val INITIAL_BACKFILL_MS = 14L * 24 * 60 * 60 * 1000L
        private const val LOOKBACK_OVERLAP_MS = 5L * 60 * 1000L
    }
}
