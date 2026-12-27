package com.otusfoss.calendar.feature.reminders

import android.Manifest
import androidx.test.core.app.ApplicationProvider
import com.otusfoss.calendar.sample.SampleCalendars
import com.otusfoss.calendar.sample.SampleEvents
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager
import kotlin.time.Duration.Companion.minutes

/** What reminds, and when, as events change. The clock starts on 14 October at 13:40. */
@RunWith(RobolectricTestRunner::class)
@Config(application = ReminderTestApplication::class)
class ReminderPlanningTest {
    private val phone = ApplicationProvider.getApplicationContext<ReminderTestApplication>()
    private val review = SampleEvents.posterReview
    private val call = SampleEvents.printShop

    @Test
    fun aReminderShowsWhenItIsDueAndNotBefore() {
        phone.have(review)
        phone.check()
        assertEquals(emptyList<String>(), phone.titles())
        assertEquals(listOf(october(14, "13:45"), october(21, "13:40")), phone.alarms())

        phone.clock.moveTo(14, "13:45")
        phone.check()
        assertEquals(listOf("Poster design review"), phone.titles())
        assertEquals("14:00 to 15:30 · Studio 3", phone.posted().single().text)
        assertEquals(listOf(october(14, "15:30"), october(21, "13:45")), phone.alarms())
    }

    @Test
    fun aReminderGoesWhenItsEventEnds() {
        phone.have(review)
        phone.clock.moveTo(14, "13:45")
        phone.check()
        val showing = phone.posted().single().notification
        assertEquals((60 + 45).minutes.inWholeMilliseconds, showing.timeoutAfter)

        phone.clock.moveTo(14, "15:30")
        phone.check()
        assertEquals(emptyList<String>(), phone.titles())
    }

    @Test
    fun nothingShowsTwiceAndAClearedReminderStaysAway() {
        phone.have(review)
        phone.clock.moveTo(14, "13:45")
        phone.check()
        phone.check()
        assertEquals(1, phone.posted().size)
        assertTrue(phone.posted().single().quiet)

        phone.clearNotifications()
        phone.check()
        assertEquals(emptyList<String>(), phone.titles())
    }

    @Test
    fun aMovedEventLosesItsReminderAndRemindsAgainAtItsNewTime() {
        phone.have(review)
        phone.clock.moveTo(14, "13:45")
        phone.check()

        val later = review.copy(time = review.time.copy(start = october(14, "17:00"), end = october(14, "18:00")))
        phone.have(later)
        phone.check()
        assertEquals(emptyList<String>(), phone.titles())
        assertEquals(october(14, "16:45"), phone.alarms().first())

        phone.clock.moveTo(14, "16:45")
        phone.check()
        assertEquals("17:00 to 18:00 · Studio 3", phone.posted().single().text)
    }

    @Test
    fun aDeletedHiddenOrDeclinedEventTakesItsReminderAlong() {
        phone.have(review, call)
        phone.clock.moveTo(14, "15:45")
        phone.check()
        assertEquals(listOf("Call with the print shop"), phone.titles())

        // The repository leaves such events out, whichever of the three happened.
        phone.have()
        phone.check()
        assertEquals(emptyList<String>(), phone.titles())
        assertEquals(listOf(october(21, "15:45")), phone.alarms())
    }

    @Test
    fun anEventThatAwaitsAnAnswerDoesNotRemind() {
        phone.have(review.copy(awaitsAnswer = true))
        phone.clock.moveTo(14, "13:45")
        phone.check()
        assertEquals(emptyList<String>(), phone.titles())
        assertEquals(listOf(october(21, "13:45")), phone.alarms())
    }

    @Test
    fun aDeclinedEventDoesNotRemind() {
        phone.have(review.copy(declined = true))
        phone.clock.moveTo(14, "13:45")
        phone.check()
        assertEquals(emptyList<String>(), phone.titles())
    }

    @Test
    fun anEventWithoutAReminderDoesNotRemind() {
        phone.remind(review, emptyList())
        phone.have(review)
        phone.clock.moveTo(14, "13:45")
        phone.check()
        assertEquals(emptyList<String>(), phone.titles())
    }

    @Test
    fun ofTwoDueRemindersOfOneEventOneNotificationShows() {
        phone.remind(review, listOf(15.minutes, 60.minutes))
        phone.have(review)
        phone.clock.moveTo(14, "13:00")
        phone.check()
        phone.clock.moveTo(14, "13:45")
        phone.check()
        assertEquals(1, phone.posted().size)
        // The second reminder of an event sounds again.
        assertFalse(phone.posted().single().quiet)
    }

    @Test
    fun anEventThatTakesNoTimeStillReminds() {
        val deadline = SampleEvents.event(14, "14:00", "14:00", "Send invoices", null, SampleCalendars.work)
        phone.remind(deadline, listOf(0.minutes))
        phone.have(deadline)
        phone.check()
        phone.clock.moveTo(14, "14:00")
        phone.check()
        assertEquals(listOf("Send invoices"), phone.titles())
    }

    @Test
    fun withoutThePermissionNothingShowsAndItShowsOnceGranted() {
        shadowOf(phone).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        phone.have(review)
        phone.clock.moveTo(14, "13:45")
        phone.check()
        assertEquals(emptyList<String>(), phone.titles())
        assertEquals(october(14, "15:30"), phone.alarms().first())

        shadowOf(phone).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        phone.check()
        assertEquals(listOf("Poster design review"), phone.titles())
    }

    @Test
    fun alarmsAreExactWhereTheDeviceAllowsIt() {
        val planned = listOf(october(14, "13:45"), october(21, "13:40"))
        phone.have(review)
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        phone.check()
        assertEquals(planned, phone.alarms())
        assertTrue(phone.reminderAlarms().all { it.windowLengthMs == 0L && it.isAllowWhileIdle })

        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        phone.check()
        assertEquals(planned, phone.alarms())
        assertTrue(phone.reminderAlarms().all { it.windowLengthMs != 0L && it.isAllowWhileIdle })
    }
}
