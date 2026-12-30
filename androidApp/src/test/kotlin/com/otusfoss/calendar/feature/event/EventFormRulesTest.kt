package com.otusfoss.calendar.feature.event

import com.otusfoss.calendar.core.events.domain.EventDetails
import com.otusfoss.calendar.core.events.domain.EventTime
import com.otusfoss.calendar.core.events.domain.Repeat
import com.otusfoss.calendar.feature.event.presentation.EventForm
import com.otusfoss.calendar.sample.SampleCalendars
import com.otusfoss.calendar.sample.SampleEvents
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.time.Duration.Companion.minutes

class EventFormRulesTest {
    private val calendar = SampleCalendars.work.key

    private fun at(
        day: Int,
        hour: Int,
        minute: Int = 0,
    ) = LocalDateTime(2026, 10, day, hour, minute)

    private fun form(start: LocalDateTime = at(14, 11)) = EventForm.new(start, calendar, 15.minutes)

    private fun loaded(time: EventTime) = EventForm.of(EventDetails(SampleEvents.walkthrough.copy(time = time)))

    @Test
    fun aNewEventLastsHalfAnHour() {
        assertEquals(EventTime(at(14, 11), at(14, 11, 30)), form().time)
    }

    @Test
    fun anEndAtOrBeforeTheStartIsTheNextDay() {
        val late = form(at(14, 23))

        assertEquals(at(15, 0, 30), late.endingAt(LocalTime(0, 30)).time.end)
        assertEquals(at(15, 23, 0), late.endingAt(LocalTime(23, 0)).time.end)
        assertFalse("One night needs no second date", late.endingAt(LocalTime(0, 30)).showsEndDate)
        assertTrue("From noon it is no night", form(at(14, 12)).endingAt(LocalTime(9, 30)).showsEndDate)
    }

    @Test
    fun movingTheStartMovesTheEndAcrossMidnightAndBack() {
        val hour = form().endingAt(LocalTime(12, 0))
        val late = hour.startingAt(LocalTime(23, 30))

        assertEquals(EventTime(at(14, 23, 30), at(15, 0, 30)), late.time)
        assertEquals(EventTime(at(14, 9), at(14, 10)), late.startingAt(LocalTime(9, 0)).time)
    }

    @Test
    fun allDayOffAgainBringsTheTimesAndTheDefaultReminderBack() {
        val timed = form().endingAt(LocalTime(12, 15))
        val whole = timed.withAllDay(true, 15.minutes)

        assertEquals(EventTime.wholeDays(SampleEvents.day(14)), whole.time)
        assertEquals(emptyList<Any>(), whole.reminders)
        assertEquals(timed, whole.withAllDay(false, 15.minutes))
    }

    @Test
    fun aPickedReminderStaysThroughAllDay() {
        val picked = form().withReminders(listOf(90.minutes))

        assertEquals(listOf(90.minutes), picked.withAllDay(true, 15.minutes).reminders)
    }

    @Test
    fun anAllDayEventOfThreeDaysKeepsItsDays() {
        val time = EventTime.wholeDays(SampleEvents.day(15), SampleEvents.day(17))
        val form = loaded(time)

        assertEquals(SampleEvents.day(17), form.last)
        assertTrue(form.showsEndDate)
        assertEquals(time, form.time)
    }

    @Test
    fun aTimedEventOverThreeDaysKeepsItsEnd() {
        val time = EventTime(at(14, 14), at(16, 9))
        val form = loaded(time)

        assertTrue(form.showsEndDate)
        assertEquals(time, form.time)
    }

    @Test
    fun movingTheDateOfAMultiDayEventMovesBothEnds() {
        val moved = loaded(EventTime(at(14, 14), at(16, 9))).movedTo(SampleEvents.day(20))

        assertEquals(EventTime(at(20, 14), at(22, 9)), moved.time)
    }

    @Test
    fun anEndDateBeforeTheStartMovesTheStartThere() {
        val form = loaded(EventTime.wholeDays(SampleEvents.day(15), SampleEvents.day(17)))

        assertEquals(EventTime.wholeDays(SampleEvents.day(12)), form.endingOn(SampleEvents.day(12)).time)
    }

    @Test
    fun anEndBeforeTheStartNamesTheDayItReallyEndsOn() {
        val afternoon = form(at(14, 13)).endingAt(LocalTime(12, 30))

        assertTrue(afternoon.showsEndDate)
        assertEquals(SampleEvents.day(15), afternoon.last)
        assertEquals(at(15, 12, 30), afternoon.time.end)
        assertEquals(SampleEvents.day(15), afternoon.endingOn(SampleEvents.day(14)).last)
    }

    @Test
    fun allDayCoversOnlyTheDaysAnEventThatEndsAtMidnightTouches() {
        val time = EventTime(at(14, 14), at(17, 0))
        val whole = loaded(time).withAllDay(true, 15.minutes)

        assertEquals(EventTime.wholeDays(SampleEvents.day(14), SampleEvents.day(16)), whole.time)
        assertEquals(SampleEvents.day(16), whole.last)
        assertEquals(time, whole.withAllDay(false, 15.minutes).time)
    }

    @Test
    fun aWeeklyRuleFollowsTheStartToItsNewWeekday() {
        val wednesdays = form().copy(repeat = Repeat.Weekly(setOf(DayOfWeek.WEDNESDAY)))
        val both = form().copy(repeat = Repeat.Weekly(setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY)))

        assertEquals(Repeat.Weekly(setOf(DayOfWeek.FRIDAY)), wednesdays.movedTo(SampleEvents.day(16)).repeat)
        assertEquals(
            Repeat.Weekly(setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY)),
            both.movedTo(SampleEvents.day(16)).repeat,
        )
    }
}
