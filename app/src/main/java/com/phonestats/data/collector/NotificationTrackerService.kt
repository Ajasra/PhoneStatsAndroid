package com.phonestats.data.collector

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * Event-driven notification counter (Phase 0 stub).
 * Full filtering, deduplication, and Room persistence land in Phase 1.
 *
 * Privacy invariant: never read notification title/text extras.
 */
class NotificationTrackerService : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        // Implemented in Phase 1
    }
}
