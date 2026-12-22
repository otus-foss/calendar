package com.otusfoss.calendar

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * Sends the changes that wait for the server once the network is there, such as an event saved
 * offline before the app closed. It shows nothing of its own.
 */
class SendChangesWorker(
    context: Context,
    parameters: WorkerParameters,
) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val services = (applicationContext as OtusCalendarApplication).services
        val waiting = services.reminderSources?.sendWaiting?.invoke() ?: return Result.success()
        // A change the server refused is taken back, which can move a reminder.
        services.reminders?.check()
        return if (waiting) Result.retry() else Result.success()
    }

    companion object {
        private const val NAME = "calendar-send"
        private val FIRST_RETRY = 30.seconds

        /** Longer than a toast's Undo, so a deletion held for it has left or been taken back. */
        private val AFTER_LEAVING = 1.minutes

        /**
         * Sends what waits as soon as the network allows, for the app that leaves the screen. A run
         * already queued is kept, since it takes everything with it, and a running one is never cut
         * off mid-send.
         */
        fun wake(context: Context) {
            WorkManager
                .getInstance(context)
                .enqueueUniqueWork(
                    NAME,
                    ExistingWorkPolicy.KEEP,
                    OneTimeWorkRequestBuilder<SendChangesWorker>()
                        .setConstraints(Constraints(requiredNetworkType = NetworkType.CONNECTED))
                        .setInitialDelay(AFTER_LEAVING.inWholeSeconds, TimeUnit.SECONDS)
                        .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, FIRST_RETRY.inWholeSeconds, TimeUnit.SECONDS)
                        .build(),
                )
        }
    }
}
