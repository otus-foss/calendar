package com.otusfoss.calendar.feature.reminders

import androidx.test.core.app.ApplicationProvider
import com.otusfoss.calendar.sample.SampleEvents
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Which reminders whose time has passed still sound. The review starts at 14:00. */
@RunWith(RobolectricTestRunner::class)
@Config(application = ReminderTestApplication::class)
class ReminderPastTest {
    private val phone = ApplicationProvider.getApplicationContext<ReminderTestApplication>()
    private val review = SampleEvents.posterReview

    @Test
    fun aReminderPastBeforeTheDeviceKnewTheEventStaysQuiet() {
        phone.clock.moveTo(14, "13:48")
        phone.check()
        phone.clock.moveTo(14, "13:50")
        phone.have(review)

        phone.check()
        phone.check()

        assertEquals(emptyList<String>(), phone.titles())
    }

    @Test
    fun withNoCheckBeforeNothingInThePastSounds() {
        phone.clock.moveTo(14, "13:50")
        phone.have(review)

        phone.check()

        assertEquals(emptyList<String>(), phone.titles())
    }

    @Test
    fun aPhoneThatWasOffAtTheTimeStillShowsItWhileTheEventRuns() {
        phone.have(review)
        phone.check()
        phone.clock.moveTo(14, "14:10")

        phone.check()

        assertEquals(listOf("Poster design review"), phone.titles())
    }
}
