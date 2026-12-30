package com.otusfoss.calendar

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkerParameters
import java.util.concurrent.Future
import java.util.concurrent.TimeUnit
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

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
        val waiting = services.reminderSources.sendWaiting()
        // A change the server refused is taken back, which can move a reminder.
        services.reminders?.check()
        return if (waiting) Result.retry() else Result.success()
    }

    companion object {
        private val FIRST_RETRY = 30.seconds

        /** Longer than a toast's Undo, so a deletion held for it has left or been taken back. */
        private val AFTER_LEAVING = 1.minutes

        private val runs =
            UniqueRun("calendar-send", keepEarlier = true) {
                OneTimeWorkRequestBuilder<SendChangesWorker>()
                    .setConstraints(Constraints(requiredNetworkType = NetworkType.CONNECTED))
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, FIRST_RETRY.inWholeSeconds, TimeUnit.SECONDS)
            }

        /**
         * Sends what waits at [at], or as soon as the network allows. A wake during a run follows
         * that run. Otherwise the waiting run is replaced by one at the earliest time either wanted,
         * so a new change never waits out a failing run's backoff. The future ends once it is queued.
         */
        fun wake(
            context: Context,
            at: Instant = Clock.System.now(),
        ): Future<*> = runs.wake(context, at)

        /** For the app that leaves the screen. Nothing is queued when no change [waits]. */
        fun leaving(
            context: Context,
            waits: Boolean,
        ) {
            if (waits) wake(context, Clock.System.now() + AFTER_LEAVING)
        }
    }
}
