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
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = ReminderTestApplication::class)
class BackgroundWorkTest {
    private val phone = ApplicationProvider.getApplicationContext<ReminderTestApplication>()

    private inline fun <reified W : CoroutineWorker> run(): ListenableWorker.Result =
        runBlocking { TestListenableWorkerBuilder<W>(phone).build().doWork() }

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
    fun theAppSyncsAFewTimesADayWhenThereIsANetwork() {
        val sync = queued("calendar-sync").single()
        assertEquals(NetworkType.CONNECTED, sync.constraints.requiredNetworkType)
        assertEquals(4 * 60 * 60 * 1000L, sync.periodicityInfo?.repeatIntervalMillis)
    }

    @Test
    fun leavingTheAppQueuesOneSendForWhenTheNetworkIsThere() {
        SendChangesWorker.wake(phone)
        SendChangesWorker.wake(phone)
        val send = queued("calendar-send").single()
        assertEquals(WorkInfo.State.ENQUEUED, send.state)
        assertEquals(NetworkType.CONNECTED, send.constraints.requiredNetworkType)
    }
}
