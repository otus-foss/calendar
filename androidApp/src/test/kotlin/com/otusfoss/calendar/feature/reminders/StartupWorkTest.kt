package com.otusfoss.calendar.feature.reminders

import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.otusfoss.calendar.AndroidReminderAlarms
import com.otusfoss.calendar.TestOtusCalendarApplication
import com.otusfoss.calendar.app.CalendarServices
import com.otusfoss.calendar.feature.reminders.domain.ReminderDevice
import com.otusfoss.calendar.feature.reminders.domain.ReminderSources
import com.otusfoss.calendar.sample.FakeCalendarSync
import com.otusfoss.calendar.sample.FakeEventRepository
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** The reminder check that starts with the app ends with its test, however long it takes. */
@RunWith(RobolectricTestRunner::class)
@Config(application = SlowRemindersApplication::class)
class StartupWorkTest {
    @Test
    fun theReminderCheckIsOverOnceTheAppIsTornDown() {
        val app = ApplicationProvider.getApplicationContext<SlowRemindersApplication>()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        assertTrue("The check starts with the app", app.reading.await(10, TimeUnit.SECONDS))
        app.onTerminate()
        assertTrue("The check outlasted the app", app.hasRead)
    }
}

/** An app whose reminder check, which first asks whether everything is read, waits long for the answer. */
class SlowRemindersApplication : TestOtusCalendarApplication() {
    val reading = CountDownLatch(1)

    @Volatile
    var hasRead = false
        private set

    override fun createServices(): CalendarServices =
        CalendarServices(
            reminderDevice = ReminderDevice(reminderNotifications, AndroidReminderAlarms(this)),
            sources =
                ReminderSources(FakeEventRepository(), FakeCalendarSync(), ::readSlowly, { emptySet() }) { false },
        )

    private fun readSlowly(): Boolean {
        reading.countDown()
        Thread.sleep(SLOW_READ_MILLIS)
        hasRead = true
        return false
    }

    private companion object {
        const val SLOW_READ_MILLIS = 500L
    }
}
