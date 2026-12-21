package com.phonestats.data.collector

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.phonestats.PhoneStatsApp
import com.phonestats.widget.DayStatsWidgetProvider
import java.util.concurrent.TimeUnit

/**
 * Low-battery periodic sync worker (every 4 hours).
 * Pulls Android OS UsageEvents into permanent Room storage before OEMs purge them (~7-10 days).
 */
class UsageSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? PhoneStatsApp ?: return Result.failure()
        return runCatching {
            app.container.usageRepository.syncUsageEvents()
            app.container.usageRepository.applyRetentionPolicy()
            DayStatsWidgetProvider.updateAll(applicationContext)
            Result.success()
        }.getOrElse {
            Result.retry()
        }
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "phonestats_periodic_usage_sync"
        private const val SYNC_INTERVAL_HOURS = 4L

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<UsageSyncWorker>(
                SYNC_INTERVAL_HOURS,
                TimeUnit.HOURS
            ).build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }
}
