package com.otusfoss.calendar

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit
import kotlin.time.Duration.Companion.hours

/**
 * Fetches what changed elsewhere a few times a day, then runs the reminders, so they know of those
 * changes. It runs offline too: on Android 12 and 12L, turning off "Alarms & reminders" drops the
 * exact alarms without a broadcast, and only a run like this sets them again. It shows nothing of
 * its own.
 */
class CalendarSyncWorker(
    context: Context,
    parameters: WorkerParameters,
) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val services = (applicationContext as OtusCalendarApplication).services
        try {
            // Offline this only notes that no server could be reached.
            services.reminderSources.sync.refresh()
        } finally {
            services.reminders?.check()
        }
        return Result.success()
    }

    companion object {
        private const val NAME = "calendar-sync"
        private val PERIOD = 4.hours

        /** Updates an existing schedule in place, so each app start does not restart the period. */
        fun schedule(context: Context) {
            WorkManager
                .getInstance(context)
                .enqueueUniquePeriodicWork(
                    NAME,
                    ExistingPeriodicWorkPolicy.UPDATE,
                    PeriodicWorkRequestBuilder<CalendarSyncWorker>(PERIOD.inWholeHours, TimeUnit.HOURS).build(),
                )
        }
    }
}
