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
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.plus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class EventTimeLabelsTest {
    private val dayFirst = DateFormatter(DateFormatPreference.DayMonthYearDots, "de-CH")
    private val monthFirst = DateFormatter(DateFormatPreference.MonthDayYearSlashes, "en-US")
    private val ruby = Person("ruby@studio.test", "Ruby Stein")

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
    fun aScreenReaderHearsBothDaysOfALongerEvent() {
        val long = timed("2026-10-14T09:00", "2026-10-16T10:00")

        assertEquals("Wed 14 Oct 09:00 to Fri 16 Oct 10:00", dayFirst.formatSpokenTimes(long))
        assertEquals("All day, Fri 16 Oct to Sat 17 Oct", dayFirst.formatSpokenTimes(days("2026-10-16", "2026-10-17")))
        assertEquals("22:00 to 02:00", dayFirst.formatSpokenTimes(timed("2026-10-14T22:00", "2026-10-15T02:00")))
        assertEquals("All day", dayFirst.formatSpokenTimes(days("2026-10-14")))
    }

    @Test
    fun aTimedEventNoLongerThanANightTakesOneDay() {
        assertFalse(timed("2026-10-14T22:00", "2026-10-15T00:00").spansDays)
        assertFalse(timed("2026-10-14T22:00", "2026-10-15T02:00").spansDays)
        assertFalse(timed("2026-10-14T19:30", "2026-10-15T07:30").spansDays)
        assertFalse(timed("2026-10-14T00:00", "2026-10-15T00:00").spansDays)
        assertFalse(timed("2026-10-14T06:00", "2026-10-14T23:00").spansDays)
    }

    @Test
    fun aTimedEventOverMidnightThatLastsLongerTakesTwo() {
        assertTrue(timed("2026-10-14T19:30", "2026-10-15T07:31").spansDays)
        assertTrue(timed("2026-10-14T12:00", "2026-10-15T09:30").spansDays)
        assertTrue(timed("2026-10-14T09:00", "2026-10-15T09:00").spansDays)
        assertTrue(timed("2026-10-14T22:00", "2026-10-16T02:00").spansDays)
    }

    @Test
    fun aRowTakesTheTimesOfItsOwnDay() {
        val fourteenth = LocalDate(2026, 10, 14)
        val night = timed("2026-10-14T23:15", "2026-10-15T01:00")
        val trip = timed("2026-10-14T12:00", "2026-10-16T15:00")

        assertEquals(RowTimes("11:00", "12:00"), timed("2026-10-14T11:00", "2026-10-14T12:00").rowTimes(fourteenth))
        assertEquals(RowTimes("23:15", "01:00"), night.rowTimes(fourteenth))
        assertEquals(RowTimes("00:00", "01:00"), night.rowTimes(fourteenth.next(1)))
        assertEquals(RowTimes("12:00", "00:00"), trip.rowTimes(fourteenth))
        assertEquals(RowTimes("All day", null), trip.rowTimes(fourteenth.next(1)))
        assertEquals(RowTimes("00:00", "15:00"), trip.rowTimes(fourteenth.next(2)))
    }

    @Test
    fun aDayThatIsFullFromMidnightToMidnightSaysSo() {
        val fourteenth = LocalDate(2026, 10, 14)

        assertEquals(RowTimes("All day", null), days("2026-10-14", "2026-10-16").rowTimes(fourteenth))
        assertEquals(RowTimes("All day", null), timed("2026-10-14T00:00", "2026-10-16T09:00").rowTimes(fourteenth))
        assertEquals(
            RowTimes("All day", null),
            timed("2026-10-13T12:00", "2026-10-15T00:00").rowTimes(fourteenth),
        )
        // An event without a length fills nothing, not even at midnight.
        assertEquals(RowTimes("00:00", "00:00"), timed("2026-10-14T00:00", "2026-10-14T00:00").rowTimes(fourteenth))
    }

    private fun LocalDate.next(days: Int) = plus(days, DateTimeUnit.DAY)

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

        assertEquals("Ruby Stein, 10:30 to 11:00", dayFirst.formatInvitationLine(ruby, time))
        assertEquals("Ruby Stein, all day", dayFirst.formatInvitationLine(ruby, days("2026-10-16")))
        assertEquals(
            "ruby@studio.test, 10:30 to 11:00",
            dayFirst.formatInvitationLine(Person("ruby@studio.test"), time),
        )
    }

    @Test
    fun anInvitationOverSeveralDaysSaysUntilWhen() {
        val whole = days("2026-10-16", "2026-10-17")
        val timed = timed("2026-10-16T10:30", "2026-10-17T12:00")
        val overNewYear = days("2026-12-31", "2027-01-01")

        assertEquals("Ruby Stein, all day until Sat 17 Oct", dayFirst.formatInvitationLine(ruby, whole))
        assertEquals("Ruby Stein, 10:30 until Sat Oct 17", monthFirst.formatInvitationLine(ruby, timed))
        assertEquals("Ruby Stein, all day until Fri 1 Jan 2027", dayFirst.formatInvitationLine(ruby, overNewYear))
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
