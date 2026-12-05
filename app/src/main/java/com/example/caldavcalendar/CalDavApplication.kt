package com.example.caldavcalendar

import android.app.Application
import android.util.Log
import com.example.caldavcalendar.debug.LogStore
import com.example.caldavcalendar.sync.SyncScheduler

class CalDavApplication : Application() {

    override fun onCreate() {
        super.onCreate()

        // Каждый блок изолирован: сбой инициализации не должен ронять процесс,
        // иначе журнал невозможно снять.
        try {
            LogStore.init(this, packageVersion)
            LogStore.i("App", "process start")
        } catch (e: Throwable) {
            Log.e("App", "LogStore init failed", e)
        }

        try {
            androidx.work.WorkManager.initialize(
                this,
                androidx.work.Configuration.Builder()
                    .setMinimumLoggingLevel(Log.DEBUG)
                    .build()
            )
        } catch (e: Throwable) {
            // Уже проинициализирован через androidx.startup — это нормально.
            LogStore.w("App", "WorkManager init skipped: ${e.message}")
        }

        try {
            SyncScheduler.rescheduleAll(this)
        } catch (e: Throwable) {
            LogStore.e("App", "reschedule failed", e)
        }
    }

    private val packageVersion: String
        get() = try {
            packageManager.getPackageInfo(packageName, 0).versionName ?: "?"
        } catch (e: Exception) {
            "?"
        }
}