package com.example.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.data.CalendarRepository
import com.example.data.local.AppDatabase
import com.example.data.local.PreferencesRepository
import com.example.notifications.ReminderScheduler
import com.example.ui.DynamicIconManager
import com.example.widget.WidgetUpdater

class CalDavSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        return runCatching {
            val dao = AppDatabase.getInstance(applicationContext).calendarDao()
            val repo = CalendarRepository(dao)
            val accounts = repo.getAllAccounts()
            if (accounts.isNotEmpty()) {
                repo.syncAllAccounts().getOrThrow()
            }
            val prefs = PreferencesRepository(applicationContext).getPreferencesOnce()
            DynamicIconManager.syncIcon(applicationContext, prefs.dynamicAppIcon)
            ReminderScheduler.rescheduleAll(applicationContext)
            WidgetUpdater.refreshAll(applicationContext)
            Result.success()
        }.getOrElse {
            if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
    }
}
