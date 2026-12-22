package com.otusfoss.calendar.feature.search

import com.otusfoss.calendar.feature.search.presentation.SearchDay
import com.otusfoss.calendar.feature.search.presentation.dayChoices
import com.otusfoss.calendar.feature.search.presentation.formatResultDay
import com.otusfoss.calendar.feature.search.presentation.formatSearchDays
import com.otusfoss.calendar.feature.search.presentation.rowsBefore
import com.otusfoss.calendar.feature.search.presentation.searchDays
import com.otusfoss.calendar.sample.SampleEvents
import com.otusfoss.core.dateformat.DateFormatPreference
import com.otusfoss.core.dateformat.DateFormatter
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class SearchDaysTest {
    private val dates = DateFormatter(DateFormatPreference.DayMonthYearDots, "de-CH")
    private val today = SampleEvents.day(14)

    @Test
    fun resultsStandUnderTheirDaysInOrder() {
        val results = listOf(SampleEvents.printFair, SampleEvents.handover, SampleEvents.hangPrints)
        val days = searchDays(results)
        assertEquals(listOf(SampleEvents.day(15), SampleEvents.day(30)), days.map { it.date })
        assertEquals(listOf("Hang the prints", "Gallery handover"), days.last().events.map { it.title })
    }

    @Test
    fun anEventBegunBeforeTheAskedDaysStandsUnderTheFirstOfThem() {
        val asked = SampleEvents.day(16)..SampleEvents.day(18)
        assertEquals(listOf(SampleEvents.day(16)), searchDays(listOf(SampleEvents.printFair), asked).map { it.date })
    }

    @Test
    fun whatIsOverStandsBeforeTheFirstRow() {
        val days = searchDays(SampleEvents.all.filter { it.time.start.date >= SampleEvents.day(14) })
        // Wednesday's heading and its seven events.
        assertEquals(8, days.rowsBefore(SampleEvents.day(15)))
        assertEquals(0, days.rowsBefore(today))
        assertEquals(
            "The fair still runs",
            0,
            searchDays(listOf(SampleEvents.printFair)).rowsBefore(SampleEvents.day(16)),
        )
        assertEquals(0, emptyList<SearchDay>().rowsBefore(today))
    }

    @Test
    fun theLastDayStandsFirstWhenAllIsOver() {
        val days = searchDays(listOf(SampleEvents.coffee, SampleEvents.standup, SampleEvents.proofs))
        assertEquals(3, days.rowsBefore(LocalDate(2027, 1, 1)))
    }

    @Test
    fun theWeekStartsWhereTheDeviceSays() {
        val monday = dayChoices(today, DayOfWeek.MONDAY)
        assertEquals(SampleEvents.day(12)..SampleEvents.day(18), monday[1].days)
        val sunday = dayChoices(today, DayOfWeek.SUNDAY)
        assertEquals(SampleEvents.day(11)..SampleEvents.day(17), sunday[1].days)
        assertEquals(SampleEvents.day(1)..SampleEvents.day(31), monday[2].days)
    }

    @Test
    fun thePillNamesAChoiceAndOtherwiseTheDays() {
        fun label(
            first: LocalDate,
            last: LocalDate = first,
        ) = dates.formatSearchDays(first..last, today, DayOfWeek.MONDAY)
        assertEquals("Today", label(today))
        assertEquals("This week", label(SampleEvents.day(12), SampleEvents.day(18)))
        assertEquals("This month", label(SampleEvents.day(1), SampleEvents.day(31)))
        assertEquals("Fri 16 Oct", label(SampleEvents.day(16)))
        assertEquals("16 to 18 October", label(SampleEvents.day(16), SampleEvents.day(18)))
    }

    @Test
    fun anotherYearIsNamed() {
        assertEquals("Wednesday, 14 October", dates.formatResultDay(today, today))
        assertEquals("Thursday, 14 October 2027", dates.formatResultDay(LocalDate(2027, 10, 14), today))
    }
}
