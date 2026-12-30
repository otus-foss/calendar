package com.otusfoss.calendar.feature.reminders

import androidx.test.core.app.ApplicationProvider
import com.otusfoss.calendar.core.calendars.domain.UserCalendar
import com.otusfoss.calendar.core.events.domain.EventKey
import com.otusfoss.calendar.core.events.domain.EventTime
import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.core.events.domain.OccurrenceKey
import com.otusfoss.calendar.sample.SampleCalendars
import com.otusfoss.calendar.sample.SampleEvents
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

/** Whole days, changes of the clocks and the zone, copies across accounts, and full weeks. */
@RunWith(RobolectricTestRunner::class)
@Config(application = ReminderTestApplication::class)
class ReminderRulesTest {
    private val phone = ApplicationProvider.getApplicationContext<ReminderTestApplication>()

    @Test
    fun aWholeDayEventCountsFromMidnight() {
        val fair = SampleEvents.printFair.copy(time = EventTime.wholeDays(SampleEvents.day(16)))
        phone.remind(fair, listOf(1.days, 0.minutes))
        phone.have(fair)
        phone.check()
        assertEquals(listOf(october(15, "00:00"), october(16, "00:00")), phone.alarms().take(2))

        phone.clock.moveTo(15, "00:00")
        phone.check()
        assertEquals("Fri 16 Oct, all day", phone.posted().single().text)

        phone.clock.moveTo(16, "00:00")
        phone.check()
        assertEquals("All day", phone.posted().single().text)
    }

    @Test
    fun aDayBeforeKeepsItsClockTimeTheNightTheClocksChange() {
        // Zurich turns its clocks back from 03:00 to 02:00 on 25 October 2026.
        val brunch = SampleEvents.event(25, "10:00", "11:00", "Brunch", null, SampleCalendars.personal)
        val train = SampleEvents.event(25, "05:00", "06:00", "Night train", null, SampleCalendars.personal)
        phone.clock.moveTo(23, "12:00")
        phone.remind(brunch, listOf(1.days))
        phone.remind(train, listOf(4.hours))
        phone.have(brunch, train)
        phone.check()

        // A day before is 25 hours before; four hours before stays four hours of real time.
        assertEquals(listOf(october(24, "10:00"), october(25, "02:00")), phone.alarms().take(2))
        val zone = phone.clock.zone
        val alarms = phone.reminderAlarms().map { it.triggerAtMs }
        val trainStart = october(25, "05:00").toInstant(zone)
        assertEquals((trainStart - 4.hours).toEpochMilliseconds(), alarms[1])
    }

    @Test
    fun aZoneChangeMovesTheAlarmsAndShowsNothingAgain() {
        val review = SampleEvents.posterReview
        val fair = SampleEvents.printFair
        phone.remind(fair, listOf(1.days))
        phone.have(fair, review)
        // A check the evening before, so the fair's reminder comes due after the last one.
        phone.clock.moveTo(13, "23:00")
        phone.check()
        phone.clock.moveTo(14, "13:40")
        phone.check()
        assertEquals(listOf("Print fair"), phone.titles())
        phone.clearNotifications()

        // The whole day keeps its date in Tokyo, where its midnight is another instant. The review
        // keeps its instant, 21:00 on a clock there.
        phone.clock.zone = TimeZone.of("Asia/Tokyo")
        phone.have(fair, review.copy(time = review.time.copy(start = october(14, "21:00"), end = october(14, "22:30"))))
        phone.check()
        assertEquals(emptyList<String>(), phone.titles())
        assertEquals(october(14, "20:45"), phone.alarms().first())
    }

    @Test
    fun oneEventInTwoAccountsRemindsOnceAndTheOtherCopyTakesOverQuietly() {
        val work = dinner(SampleCalendars.work, uid = "dinner")
        // Its own title and place, as a copy that is behind has them.
        val home = dinner(SampleCalendars.personal, uid = "dinner").copy(title = "Dinner?", place = null)
        phone.have(work, home)
        phone.clock.moveTo(14, "18:45")
        phone.check()
        assertEquals(1, phone.posted().size)

        // Its account's calendar is hidden; the reminder stays and now opens the other copy.
        val shown = checkNotNull(phone.posted().single().tag)
        val other = if ("studio.test" in shown) home else work
        phone.have(other)
        phone.check()
        assertEquals(listOf(other.title), phone.titles())
        assertTrue(phone.posted().single().tag != shown)
        assertTrue(phone.posted().single().quiet)

        phone.clearNotifications()
        phone.have(work, home)
        phone.check()
        assertEquals(emptyList<String>(), phone.titles())
    }

    @Test
    fun twoEventsThatOnlyLookAlikeRemindEach() {
        phone.have(dinner(SampleCalendars.work, uid = "team"), dinner(SampleCalendars.personal, uid = null))
        phone.clock.moveTo(14, "18:45")
        phone.check()
        assertEquals(listOf("Dinner", "Dinner"), phone.titles())
    }

    private fun dinner(
        calendar: UserCalendar,
        uid: String?,
    ) = SampleEvents.event(14, "19:00", "20:00", "Dinner", "Bar Centrale", calendar).copy(uid = uid)

    @Test
    fun aNewTitleShowsWithoutSounding() {
        val review = SampleEvents.posterReview
        phone.have(review)
        phone.clock.moveTo(14, "13:45")
        phone.check()
        phone.have(review.copy(title = "Poster review, final"))
        phone.check()
        assertEquals(listOf("Poster review, final"), phone.titles())
        assertTrue(phone.posted().single().quiet)
    }

    @Test
    fun threeHundredRemindersInAWeekStayWithinTheAlarmsSetAtOnce() {
        val first = october(14, "15:00").toInstant(phone.clock.zone)
        val week =
            (0 until 300).map { index ->
                val start = (first + (30 * index).minutes).toLocalDateTime(phone.clock.zone)
                val end = (first + (30 * index + 20).minutes).toLocalDateTime(phone.clock.zone)
                Occurrence(
                    OccurrenceKey(EventKey(SampleCalendars.studio, "event-$index")),
                    SampleCalendars.work.key,
                    "Slot $index",
                    EventTime(start, end),
                )
            }
        phone.have(*week.toTypedArray())
        phone.check()
        val planned = phone.alarms()
        assertEquals(64, planned.size)
        assertEquals(october(14, "14:45"), planned.first())

        // The last one set for a reminder plans the ones after it.
        val last = planned[planned.size - 2]
        phone.clock.moveTo(last)
        phone.check()
        assertEquals(64, phone.alarms().size)
        assertTrue(phone.alarms()[1] > last)
        assertTrue("Slot 62" in phone.titles())
    }
}
