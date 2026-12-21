package com.phonestats.data.collector

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.phonestats.PhoneStatsApp
import com.phonestats.data.db.NotificationEventEntity
import com.phonestats.util.TimeUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Event-driven notification counter.
 *
 * Battery invariant: bound by OS only when notifications post — no polling or wake locks.
 * Privacy invariant: NEVER reads notification title, text, subtext, or icons.
 */
class NotificationTrackerService : NotificationListenerService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // Bounded dedup cache mapping sbn.key -> last counted postTime
    private val recentKeys = object : LinkedHashMap<String, Long>(MAX_CACHE_SIZE, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Long>?): Boolean {
            return size > MAX_CACHE_SIZE
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        if (sbn.packageName == packageName) return
        if (sbn.isOngoing) return

        val flags = sbn.notification?.flags ?: 0
        if (flags and Notification.FLAG_ONGOING_EVENT != 0) return
        if (flags and Notification.FLAG_FOREGROUND_SERVICE != 0) return
        if (flags and Notification.FLAG_GROUP_SUMMARY != 0) return

        val key = sbn.key ?: return
        val postTime = sbn.postTime
        if (isDuplicate(key, postTime)) return

        val pkg = sbn.packageName ?: return
        val dateYmd = TimeUtils.dateYmd(postTime)
        val slot15m = TimeUtils.slot15m(postTime)

        val app = application as? PhoneStatsApp ?: return
        serviceScope.launch {
            app.container.database.notificationDao().insert(
                NotificationEventEntity(
                    packageName = pkg,
                    postedTimeMs = postTime,
                    dateYmd = dateYmd,
                    slot15m = slot15m
                )
            )
            app.container.usageRepository.ensureAppMetadata(pkg)
        }
    }

    @Synchronized
    private fun isDuplicate(key: String, postTime: Long): Boolean {
        val last = recentKeys[key]
        if (last != null && (postTime == last || kotlin.math.abs(postTime - last) < DEDUP_WINDOW_MS)) {
            return true
        }
        recentKeys[key] = postTime
        return false
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }

    companion object {
        private const val MAX_CACHE_SIZE = 200
        private const val DEDUP_WINDOW_MS = 3_000L
    }
}
