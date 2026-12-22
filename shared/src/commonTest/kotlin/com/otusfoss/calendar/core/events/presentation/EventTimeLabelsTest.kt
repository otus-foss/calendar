package com.otusfoss.calendar.core.events.presentation

import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.events.domain.EventKey
import com.otusfoss.calendar.core.events.domain.EventTime
import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.core.events.domain.OccurrenceKey
import com.otusfoss.calendar.core.people.domain.Person
import com.otusfoss.core.dateformat.DateFormatPreference
import com.otusfoss.core.dateformat.DateFormatter
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class EventTimeLabelsTest {
    private val dayFirst = DateFormatter(DateFormatPreference.DayMonthYearDots, "de-CH")
    private val monthFirst = DateFormatter(DateFormatPreference.MonthDayYearSlashes, "en-US")
    private val mara = Person("mara@studio.test", "Mara König")

    private fun timed(
        from: String,
        to: String,
    ) = EventTime(LocalDateTime.parse(from), LocalDateTime.parse(to))

    private fun days(
        first: String,
        last: String = first,
    ) = EventTime.wholeDays(LocalDate.parse(first), LocalDate.parse(last))

    @Test
    fun timesArePaddedWithToBetweenThem() {
        assertEquals("08:05 to 12:00", formatTimes(timed("2026-10-14T08:05", "2026-10-14T12:00")))
        assertEquals("22:00 to 02:00", formatTimes(timed("2026-10-14T22:00", "2026-10-15T02:00")))
        assertEquals("All day", formatTimes(days("2026-10-14")))
    }

    @Test
    fun aTimedEventThatEndsByTheNextMorningTakesOneDay() {
        assertFalse(timed("2026-10-14T22:00", "2026-10-15T00:00").spansDays)
        assertFalse(timed("2026-10-14T22:00", "2026-10-15T02:00").spansDays)
        assertFalse(timed("2026-10-14T18:00", "2026-10-15T11:59").spansDays)
        assertFalse(timed("2026-10-14T09:00", "2026-10-15T08:59").spansDays)
        assertFalse(timed("2026-10-14T00:00", "2026-10-15T00:00").spansDays)
    }

    @Test
    fun aTimedEventIntoTheNextAfternoonOrOfAFullDayTakesTwo() {
        assertTrue(timed("2026-10-14T18:00", "2026-10-15T17:00").spansDays)
        assertTrue(timed("2026-10-14T18:00", "2026-10-15T12:00").spansDays)
        assertTrue(timed("2026-10-14T09:00", "2026-10-15T09:00").spansDays)
        assertTrue(timed("2026-10-14T22:00", "2026-10-16T02:00").spansDays)
    }

    @Test
    fun aWholeDayEventTakesTwoDaysOnlyOverMoreThanOne() {
        assertFalse(days("2026-10-15").spansDays)
        assertTrue(days("2026-10-15", "2026-10-16").spansDays)
    }

    @Test
    fun oneDayIsWrittenOutInTheUsersOrder() {
        val time = timed("2026-10-14T11:00", "2026-10-14T12:00")

        assertEquals("Wednesday, 14 October 2026", dayFirst.formatEventDays(time))
        assertEquals("Wednesday, October 14, 2026", monthFirst.formatEventDays(time))
        assertEquals("Wednesday, 14 October", dayFirst.formatEventDays(time, withYear = false))
        assertEquals("Thursday, 15 October 2026", dayFirst.formatEventDays(days("2026-10-15")))
    }

    @Test
    fun severalDaysReadAsARange() {
        val time = days("2026-10-15", "2026-10-16")

        assertEquals("15 to 16 October 2026", dayFirst.formatEventDays(time))
        assertEquals("October 15 to 16, 2026", monthFirst.formatEventDays(time))
        assertEquals("15 to 16 October", dayFirst.formatEventDays(time, withYear = false))
        assertEquals("October 15 to 16", monthFirst.formatEventDays(time, withYear = false))
    }

    @Test
    fun aRangeOverAMonthsEndNamesBothMonths() {
        val time = timed("2026-10-30T09:00", "2026-11-01T17:00")

        assertEquals("30 October to 1 November 2026", dayFirst.formatEventDays(time))
        assertEquals("October 30 to November 1, 2026", monthFirst.formatEventDays(time))
    }

    @Test
    fun aRangeOverAYearsEndAlwaysNamesBothYears() {
        val time = days("2026-12-30", "2027-01-02")

        assertEquals("30 December 2026 to 2 January 2027", dayFirst.formatEventDays(time))
        assertEquals("December 30, 2026 to January 2, 2027", monthFirst.formatEventDays(time, withYear = false))
    }

    @Test
    fun aListNamesAShortDay() {
        val date = LocalDate(2026, 10, 16)

        assertEquals("Fri 16 Oct", dayFirst.formatShortDay(date))
        assertEquals("Fri Oct 16", monthFirst.formatShortDay(date))
        assertEquals("Fri 16 Oct 2026", dayFirst.formatShortDay(date, withYear = true))
        assertEquals("Fri Oct 16, 2026", monthFirst.formatShortDay(date, withYear = true))
    }

    @Test
    fun anInvitationSaysWhoAndWhen() {
        val time = timed("2026-10-16T10:30", "2026-10-16T11:00")

        assertEquals("Mara König, 10:30 to 11:00", dayFirst.formatInvitationLine(mara, time))
        assertEquals("Mara König, all day", dayFirst.formatInvitationLine(mara, days("2026-10-16")))
        assertEquals(
            "mara@studio.test, 10:30 to 11:00",
            dayFirst.formatInvitationLine(Person("mara@studio.test"), time),
        )
    }

    @Test
    fun anInvitationOverSeveralDaysSaysUntilWhen() {
        val whole = days("2026-10-16", "2026-10-17")
        val timed = timed("2026-10-16T10:30", "2026-10-17T12:00")
        val overNewYear = days("2026-12-31", "2027-01-01")

        assertEquals("Mara König, all day until Sat 17 Oct", dayFirst.formatInvitationLine(mara, whole))
        assertEquals("Mara König, 10:30 until Sat Oct 17", monthFirst.formatInvitationLine(mara, timed))
        assertEquals("Mara König, all day until Fri 1 Jan 2027", dayFirst.formatInvitationLine(mara, overNewYear))
    }

    @Test
    fun anEventWithoutATitleReadsUntitled() {
        val calendar = CalendarKey(AccountKey("alex@studio.test", "studio"), "work")
        val event =
            Occurrence(
                OccurrenceKey(EventKey(calendar.account, "1")),
                calendar,
                "  ",
                timed("2026-10-14T11:00", "2026-10-14T12:00"),
            )

        assertEquals("Untitled event", event.shownTitle)
        assertEquals("Coffee with Eli", event.copy(title = "Coffee with Eli").shownTitle)
    }
}
