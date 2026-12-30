package com.example.sync

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

object CalDavSyncScheduler {

    private const val UNIQUE_WORK_NAME = "kalendarium_caldav_periodic_sync"

    fun schedule(context: Context, intervalHours: Int) {
        val workManager = WorkManager.getInstance(context.applicationContext)
        if (intervalHours <= 0) {
            workManager.cancelUniqueWork(UNIQUE_WORK_NAME)
            return
        }
        val safeHours = intervalHours.coerceAtLeast(1).toLong()
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = PeriodicWorkRequestBuilder<CalDavSyncWorker>(safeHours, TimeUnit.HOURS)
            .setConstraints(constraints)
            .build()

        workManager.enqueueUniquePeriodicWork(
            UNIQUE_WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }
}
