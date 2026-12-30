package com.otusfoss.calendar.feature.reminders

import androidx.test.core.app.ApplicationProvider
import androidx.work.CoroutineWorker
import androidx.work.ListenableWorker
import androidx.work.NetworkType
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.TestListenableWorkerBuilder
import com.otusfoss.calendar.CalendarSyncWorker
import com.otusfoss.calendar.SendChangesWorker
import com.otusfoss.calendar.sample.SampleEvents
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(application = ReminderTestApplication::class)
class BackgroundWorkTest {
    private val phone = ApplicationProvider.getApplicationContext<ReminderTestApplication>()

    private inline fun <reified W : CoroutineWorker> run(): ListenableWorker.Result =
        runBlocking { TestListenableWorkerBuilder<W>(phone).build().doWork() }

    /** WorkManager outlives a test, so a send queued by the one before would still be there. */
    @Before
    fun forgetSends() {
        WorkManager
            .getInstance(phone)
            .cancelUniqueWork("calendar-send")
            .result
            .get()
    }

    private fun queued(name: String): List<WorkInfo> =
        WorkManager.getInstance(phone).getWorkInfosForUniqueWork(name).get()

    @Test
    fun aSyncRunFetchesAndRunsTheReminders() {
        phone.clock.moveTo(14, "13:45")
        phone.have(SampleEvents.posterReview)
        assertEquals(ListenableWorker.Result.success(), run<CalendarSyncWorker>())
        assertEquals(1, phone.sync.refreshes)
        assertEquals(listOf("Poster design review"), phone.titles())
    }

    @Test
    fun aSendRunTriesAgainWhileChangesStillWait() {
        phone.waiting = true
        assertEquals(ListenableWorker.Result.retry(), run<SendChangesWorker>())
        phone.waiting = false
        assertEquals(ListenableWorker.Result.success(), run<SendChangesWorker>())
        assertEquals(2, phone.sends)
        assertEquals(0, phone.sync.refreshes)
    }

    @Test
    fun theAppSyncsAndRemindsAFewTimesADayAlsoOffline() {
        val sync = queued("calendar-sync").single()
        assertEquals(NetworkType.NOT_REQUIRED, sync.constraints.requiredNetworkType)
        assertEquals(4 * 60 * 60 * 1000L, sync.periodicityInfo?.repeatIntervalMillis)
    }

    private fun send(): WorkInfo = queued("calendar-send").single { !it.state.isFinished }

    private fun wakeIn(delay: Duration) = SendChangesWorker.wake(phone, Clock.System.now() + delay).get()

    private fun WorkInfo.dueIn(): Duration = Instant.fromEpochMilliseconds(nextScheduleTimeMillis) - Clock.System.now()

    @Test
    fun aNewWakeNeverWaitsOutALaterRun() {
        // As a run that failed several times waits for its next try.
        wakeIn(5.hours)
        wakeIn(10.minutes)

        assertTrue(send().dueIn() <= 10.minutes)
    }

    @Test
    fun aLaterWakeKeepsTheEarlierTime() {
        wakeIn(10.minutes)
        wakeIn(5.hours)

        assertTrue(send().dueIn() <= 10.minutes)
    }

    @Test
    fun leavingTheAppWithNothingWaitingQueuesNoSend() {
        SendChangesWorker.leaving(phone, waits = false)

        assertTrue(queued("calendar-send").all { it.state.isFinished })
    }

    @Test
    fun leavingTheAppWithAChangeWaitingQueuesOneSendForAfterTheUndo() {
        SendChangesWorker.leaving(phone, waits = true)
        SendChangesWorker.leaving(phone, waits = true)
        // A wake that does nothing but end once those before it are queued.
        wakeIn(1.hours)

        val send = send()
        assertEquals(WorkInfo.State.ENQUEUED, send.state)
        assertEquals(NetworkType.CONNECTED, send.constraints.requiredNetworkType)
        assertTrue(send.dueIn() > 30.seconds && send.dueIn() <= 1.minutes)
    }
}
