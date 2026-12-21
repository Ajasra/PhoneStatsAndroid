package com.phonestats

import android.app.Application

/**
 * Lightweight manual DI container (avoids Hilt/Dagger overhead).
 * Expanded in Phase 1 with Room database, repositories, and WorkManager sync.
 */
class AppContainer(@Suppress("UNUSED_PARAMETER") application: Application)

class PhoneStatsApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
