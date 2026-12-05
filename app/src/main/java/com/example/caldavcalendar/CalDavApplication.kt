package com.example.caldavcalendar

import android.app.Application
import com.example.caldavcalendar.debug.LogStore
import com.example.caldavcalendar.sync.SyncScheduler

class CalDavApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        LogStore.init(this, packageVersion)
        LogStore.i("App", "process start")
        // Инициализация WorkManager
        androidx.work.WorkManager.initialize(
            this,
            androidx.work.Configuration.Builder()
                .setMinimumLoggingLevel(android.util.Log.DEBUG)
                .build()
        )
        SyncScheduler.rescheduleAll(this)
    }

    private val packageVersion: String
        get() = try {
            packageManager.getPackageInfo(packageName, 0).versionName ?: "?"
        } catch (e: Exception) {
            "?"
        }
}