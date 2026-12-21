package com.phonestats

import android.app.Application
import com.phonestats.data.collector.UsageSyncWorker
import com.phonestats.data.db.PhoneStatsDatabase
import com.phonestats.data.export.ExportManager
import com.phonestats.data.repository.AnalyticsRepository
import com.phonestats.data.repository.UsageRepository

/**
 * Lightweight manual DI container (avoids Hilt/Dagger overhead).
 */
class AppContainer(application: Application) {
    val database: PhoneStatsDatabase by lazy {
        PhoneStatsDatabase.create(application)
    }
    val usageRepository: UsageRepository by lazy {
        UsageRepository(application, database)
    }
    val analyticsRepository: AnalyticsRepository by lazy {
        AnalyticsRepository(database)
    }
    val exportManager: ExportManager by lazy {
        ExportManager(application)
    }
}

class PhoneStatsApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        UsageSyncWorker.schedule(this)
    }
}
