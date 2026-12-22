package com.otusfoss.calendar

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit
import kotlin.time.Duration.Companion.hours

/**
 * Fetches what changed elsewhere a few times a day, then runs the reminders, so they know of those
 * changes. It shows nothing of its own.
 */
class CalendarSyncWorker(
    context: Context,
    parameters: WorkerParameters,
) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val services = (applicationContext as OtusCalendarApplication).services
        val sources = services.reminderSources ?: return Result.success()
        sources.sync.refresh()
        services.reminders?.check()
        return Result.success()
    }

    companion object {
        private const val NAME = "calendar-sync"
        private val PERIOD = 4.hours

        /** Keeps an existing schedule, so each app start does not restart the period. */
        fun schedule(context: Context) {
            WorkManager
                .getInstance(context)
                .enqueueUniquePeriodicWork(
                    NAME,
                    ExistingPeriodicWorkPolicy.KEEP,
                    PeriodicWorkRequestBuilder<CalendarSyncWorker>(PERIOD.inWholeHours, TimeUnit.HOURS)
                        .setConstraints(Constraints(requiredNetworkType = NetworkType.CONNECTED))
                        .build(),
                )
        }
    }
}
