package com.phonestats.data.repository

import com.phonestats.data.db.AppMetadataEntity
import com.phonestats.data.db.AppSessionEntity
import com.phonestats.data.db.PhoneStatsDatabase
import com.phonestats.util.TimeUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class SlotBucket(
    val slot15m: Int,
    val durationMs: Long,
    val opens: Int,
    val notifications: Int
)

data class AppUsageSummary(
    val packageName: String,
    val appName: String,
    val totalDurationMs: Long,
    val openCount: Int,
    val notificationCount: Int,
    val avgSessionSec: Long,
    val peakSlot15m: Int?,
    val isSystemApp: Boolean,
    val isExcluded: Boolean
)

data class DailyAppBreakdown(
    val dateYmd: Int,
    val durationMs: Long,
    val opens: Int,
    val notifications: Int
)

data class SlotLongRecord(
    val dateYmd: Int,
    val slot15m: Int,
    val packageName: String,
    val appName: String,
    val durationMs: Long,
    val opens: Int,
    val notifications: Int
)

data class SlotMatrixRow(
    val packageName: String,
    val appName: String,
    val totalDurationMs: Long,
    val slotDurationsMs: LongArray // Always length 96
)

data class DashboardData(
    val totalDurationMs: Long,
    val totalOpens: Int,
    val totalNotifications: Int,
    val activeDayCount: Int = 0,
    val avgDailyDurationMs: Long = 0L,
    val maxDailyDurationMs: Long = 0L,
    val minDailyDurationMs: Long = 0L,
    val overallSlots: List<SlotBucket>, // Always 96 entries (0..95)
    val apps: List<AppUsageSummary>
)

data class AppDetailData(
    val summary: AppUsageSummary,
    val slots: List<SlotBucket>, // Always 96 entries (0..95)
    val dailyBreakdown: List<DailyAppBreakdown>
)

data class ExportBundleData(
    val fromYmd: Int,
    val toYmd: Int,
    val summaries: List<AppUsageSummary>,
    val longRows: List<SlotLongRecord>,
    val matrixRows: List<SlotMatrixRow>,
    val sessions: List<AppSessionEntity>,
    val appNamesByPackage: Map<String, String>
)

class AnalyticsRepository(
    private val database: PhoneStatsDatabase
) {
    private val sessionDao = database.sessionDao()
    private val notificationDao = database.notificationDao()
    private val metadataDao = database.appMetadataDao()

    suspend fun getDashboardData(
        fromYmd: Int,
        toYmd: Int,
        hideSystemApps: Boolean
    ): DashboardData = withContext(Dispatchers.IO) {
        val metaMap = metadataDao.getAll().associateBy { it.packageName }
        val slotSessions = sessionDao.getSlotTotals(fromYmd, toYmd)
        val slotNotifs = notificationDao.getSlotCounts(fromYmd, toYmd)

        val visiblePackages = buildSet {
            slotSessions.forEach { add(it.packageName) }
            slotNotifs.forEach { add(it.packageName) }
        }.filter { pkg -> isPackageVisible(metaMap[pkg], hideSystemApps) }.toSet()

        val perAppDuration = mutableMapOf<String, Long>()
        val perAppOpens = mutableMapOf<String, Int>()
        val perAppNotifs = mutableMapOf<String, Int>()
        val perAppSlotDuration = mutableMapOf<String, LongArray>()
        val overallSlotsDuration = LongArray(TimeUtils.SLOTS_PER_DAY)
        val overallSlotsOpens = IntArray(TimeUtils.SLOTS_PER_DAY)
        val overallSlotsNotifs = IntArray(TimeUtils.SLOTS_PER_DAY)
        val dailyTotalDuration = mutableMapOf<Int, Long>()

        for (row in slotSessions) {
            if (row.packageName !in visiblePackages) continue
            val slot = row.slot15m.coerceIn(0, TimeUtils.SLOTS_PER_DAY - 1)
            perAppDuration[row.packageName] = (perAppDuration[row.packageName] ?: 0L) + row.totalDurationMs
            perAppOpens[row.packageName] = (perAppOpens[row.packageName] ?: 0) + row.openCount
            val arr = perAppSlotDuration.getOrPut(row.packageName) { LongArray(TimeUtils.SLOTS_PER_DAY) }
            arr[slot] += row.totalDurationMs
            overallSlotsDuration[slot] += row.totalDurationMs
            overallSlotsOpens[slot] += row.openCount
            dailyTotalDuration[row.dateYmd] = (dailyTotalDuration[row.dateYmd] ?: 0L) + row.totalDurationMs
        }

        for (row in slotNotifs) {
            if (row.packageName !in visiblePackages) continue
            val slot = row.slot15m.coerceIn(0, TimeUtils.SLOTS_PER_DAY - 1)
            perAppNotifs[row.packageName] = (perAppNotifs[row.packageName] ?: 0) + row.notificationCount
            overallSlotsNotifs[slot] += row.notificationCount
        }

        val summaries = visiblePackages.map { pkg ->
            val meta = metaMap[pkg]
            val dur = perAppDuration[pkg] ?: 0L
            val opens = perAppOpens[pkg] ?: 0
            val notifs = perAppNotifs[pkg] ?: 0
            val avgSec = if (opens > 0) (dur / 1000L) / opens else 0L
            val peak = findPeakSlot(perAppSlotDuration[pkg])
            AppUsageSummary(
                packageName = pkg,
                appName = meta?.appName ?: pkg,
                totalDurationMs = dur,
                openCount = opens,
                notificationCount = notifs,
                avgSessionSec = avgSec,
                peakSlot15m = peak,
                isSystemApp = meta?.isSystemApp ?: false,
                isExcluded = meta?.isExcluded ?: false
            )
        }.sortedWith(
            compareByDescending<AppUsageSummary> { it.totalDurationMs }
                .thenByDescending { it.notificationCount }
                .thenBy { it.appName.lowercase() }
        )

        val overallSlots = (0 until TimeUtils.SLOTS_PER_DAY).map { slot ->
            SlotBucket(
                slot15m = slot,
                durationMs = overallSlotsDuration[slot],
                opens = overallSlotsOpens[slot],
                notifications = overallSlotsNotifs[slot]
            )
        }

        val dailyValues = dailyTotalDuration.values.filter { it > 0L }
        val activeDays = dailyValues.size
        val avgDailyMs = if (activeDays > 0) dailyValues.sum() / activeDays else 0L
        val maxDailyMs = dailyValues.maxOrNull() ?: 0L
        val minDailyMs = dailyValues.minOrNull() ?: 0L

        DashboardData(
            totalDurationMs = summaries.sumOf { it.totalDurationMs },
            totalOpens = summaries.sumOf { it.openCount },
            totalNotifications = summaries.sumOf { it.notificationCount },
            activeDayCount = activeDays,
            avgDailyDurationMs = avgDailyMs,
            maxDailyDurationMs = maxDailyMs,
            minDailyDurationMs = minDailyMs,
            overallSlots = overallSlots,
            apps = summaries
        )
    }

    suspend fun getAppDetail(
        packageName: String,
        fromYmd: Int,
        toYmd: Int
    ): AppDetailData = withContext(Dispatchers.IO) {
        val meta = metadataDao.getByPackage(packageName)
        val slotSessions = sessionDao.getSlotTotals(fromYmd, toYmd).filter { it.packageName == packageName }
        val slotNotifs = notificationDao.getSlotCounts(fromYmd, toYmd).filter { it.packageName == packageName }

        val slotDuration = LongArray(TimeUtils.SLOTS_PER_DAY)
        val slotOpens = IntArray(TimeUtils.SLOTS_PER_DAY)
        val slotNotifCounts = IntArray(TimeUtils.SLOTS_PER_DAY)
        val dailyDuration = mutableMapOf<Int, Long>()
        val dailyOpens = mutableMapOf<Int, Int>()
        val dailyNotifs = mutableMapOf<Int, Int>()

        var totalDur = 0L
        var totalOpens = 0
        var totalNotifs = 0

        for (row in slotSessions) {
            val slot = row.slot15m.coerceIn(0, TimeUtils.SLOTS_PER_DAY - 1)
            slotDuration[slot] += row.totalDurationMs
            slotOpens[slot] += row.openCount
            dailyDuration[row.dateYmd] = (dailyDuration[row.dateYmd] ?: 0L) + row.totalDurationMs
            dailyOpens[row.dateYmd] = (dailyOpens[row.dateYmd] ?: 0) + row.openCount
            totalDur += row.totalDurationMs
            totalOpens += row.openCount
        }

        for (row in slotNotifs) {
            val slot = row.slot15m.coerceIn(0, TimeUtils.SLOTS_PER_DAY - 1)
            slotNotifCounts[slot] += row.notificationCount
            dailyNotifs[row.dateYmd] = (dailyNotifs[row.dateYmd] ?: 0) + row.notificationCount
            totalNotifs += row.notificationCount
        }

        val slots = (0 until TimeUtils.SLOTS_PER_DAY).map { slot ->
            SlotBucket(
                slot15m = slot,
                durationMs = slotDuration[slot],
                opens = slotOpens[slot],
                notifications = slotNotifCounts[slot]
            )
        }

        val days = (dailyDuration.keys + dailyOpens.keys + dailyNotifs.keys)
            .sortedDescending()
            .map { ymd ->
                DailyAppBreakdown(
                    dateYmd = ymd,
                    durationMs = dailyDuration[ymd] ?: 0L,
                    opens = dailyOpens[ymd] ?: 0,
                    notifications = dailyNotifs[ymd] ?: 0
                )
            }

        val summary = AppUsageSummary(
            packageName = packageName,
            appName = meta?.appName ?: packageName,
            totalDurationMs = totalDur,
            openCount = totalOpens,
            notificationCount = totalNotifs,
            avgSessionSec = if (totalOpens > 0) (totalDur / 1000L) / totalOpens else 0L,
            peakSlot15m = findPeakSlot(slotDuration),
            isSystemApp = meta?.isSystemApp ?: false,
            isExcluded = meta?.isExcluded ?: false
        )

        AppDetailData(
            summary = summary,
            slots = slots,
            dailyBreakdown = days
        )
    }

    suspend fun buildExportBundle(
        fromYmd: Int,
        toYmd: Int,
        includeExcludedAndSystem: Boolean,
        onlyPackageName: String? = null
    ): ExportBundleData = withContext(Dispatchers.IO) {
        val metaMap = metadataDao.getAll().associateBy { it.packageName }
        val appNames = metaMap.mapValues { it.value.appName }

        val slotSessions = sessionDao.getSlotTotals(fromYmd, toYmd).filter {
            (onlyPackageName == null || it.packageName == onlyPackageName) &&
                (includeExcludedAndSystem || isPackageVisible(metaMap[it.packageName], hideSystemApps = true))
        }
        val slotNotifs = notificationDao.getSlotCounts(fromYmd, toYmd).filter {
            (onlyPackageName == null || it.packageName == onlyPackageName) &&
                (includeExcludedAndSystem || isPackageVisible(metaMap[it.packageName], hideSystemApps = true))
        }
        val sessions = sessionDao.getSessionsInRange(fromYmd, toYmd).filter {
            (onlyPackageName == null || it.packageName == onlyPackageName) &&
                (includeExcludedAndSystem || isPackageVisible(metaMap[it.packageName], hideSystemApps = true))
        }

        // Merge long rows by (dateYmd, slot15m, packageName)
        data class Key(val dateYmd: Int, val slot15m: Int, val pkg: String)
        val mergedDur = mutableMapOf<Key, Long>()
        val mergedOpens = mutableMapOf<Key, Int>()
        val mergedNotifs = mutableMapOf<Key, Int>()
        val matrixMap = mutableMapOf<String, LongArray>()
        val appDur = mutableMapOf<String, Long>()
        val appOpens = mutableMapOf<String, Int>()
        val appNotifs = mutableMapOf<String, Int>()

        for (r in slotSessions) {
            val slot = r.slot15m.coerceIn(0, TimeUtils.SLOTS_PER_DAY - 1)
            val key = Key(r.dateYmd, slot, r.packageName)
            mergedDur[key] = (mergedDur[key] ?: 0L) + r.totalDurationMs
            mergedOpens[key] = (mergedOpens[key] ?: 0) + r.openCount
            val arr = matrixMap.getOrPut(r.packageName) { LongArray(TimeUtils.SLOTS_PER_DAY) }
            arr[slot] += r.totalDurationMs
            appDur[r.packageName] = (appDur[r.packageName] ?: 0L) + r.totalDurationMs
            appOpens[r.packageName] = (appOpens[r.packageName] ?: 0) + r.openCount
        }

        for (r in slotNotifs) {
            val slot = r.slot15m.coerceIn(0, TimeUtils.SLOTS_PER_DAY - 1)
            val key = Key(r.dateYmd, slot, r.packageName)
            mergedNotifs[key] = (mergedNotifs[key] ?: 0) + r.notificationCount
            matrixMap.getOrPut(r.packageName) { LongArray(TimeUtils.SLOTS_PER_DAY) }
            appNotifs[r.packageName] = (appNotifs[r.packageName] ?: 0) + r.notificationCount
        }

        val allKeys = (mergedDur.keys + mergedOpens.keys + mergedNotifs.keys)
            .sortedWith(compareBy<Key> { it.dateYmd }.thenBy { it.slot15m }.thenBy { appNames[it.pkg] ?: it.pkg })

        val longRows = allKeys.map { k ->
            SlotLongRecord(
                dateYmd = k.dateYmd,
                slot15m = k.slot15m,
                packageName = k.pkg,
                appName = appNames[k.pkg] ?: k.pkg,
                durationMs = mergedDur[k] ?: 0L,
                opens = mergedOpens[k] ?: 0,
                notifications = mergedNotifs[k] ?: 0
            )
        }

        val summaries = matrixMap.keys.map { pkg ->
            val meta = metaMap[pkg]
            val dur = appDur[pkg] ?: 0L
            val opens = appOpens[pkg] ?: 0
            val notifs = appNotifs[pkg] ?: 0
            AppUsageSummary(
                packageName = pkg,
                appName = meta?.appName ?: pkg,
                totalDurationMs = dur,
                openCount = opens,
                notificationCount = notifs,
                avgSessionSec = if (opens > 0) (dur / 1000L) / opens else 0L,
                peakSlot15m = findPeakSlot(matrixMap[pkg]),
                isSystemApp = meta?.isSystemApp ?: false,
                isExcluded = meta?.isExcluded ?: false
            )
        }.sortedWith(
            compareByDescending<AppUsageSummary> { it.totalDurationMs }
                .thenByDescending { it.notificationCount }
                .thenBy { it.appName.lowercase() }
        )

        val matrixRows = summaries.map { summary ->
            SlotMatrixRow(
                packageName = summary.packageName,
                appName = summary.appName,
                totalDurationMs = summary.totalDurationMs,
                slotDurationsMs = matrixMap[summary.packageName] ?: LongArray(TimeUtils.SLOTS_PER_DAY)
            )
        }

        ExportBundleData(
            fromYmd = fromYmd,
            toYmd = toYmd,
            summaries = summaries,
            longRows = longRows,
            matrixRows = matrixRows,
            sessions = sessions,
            appNamesByPackage = appNames
        )
    }

    private fun isPackageVisible(meta: AppMetadataEntity?, hideSystemApps: Boolean): Boolean {
        if (meta == null) return true
        if (meta.isExcluded) return false
        if (hideSystemApps && meta.isSystemApp) return false
        return true
    }

    private fun findPeakSlot(slots: LongArray?): Int? {
        if (slots == null) return null
        var bestIdx = -1
        var bestVal = 0L
        for (i in slots.indices) {
            if (slots[i] > bestVal) {
                bestVal = slots[i]
                bestIdx = i
            }
        }
        return if (bestIdx >= 0) bestIdx else null
    }
}
