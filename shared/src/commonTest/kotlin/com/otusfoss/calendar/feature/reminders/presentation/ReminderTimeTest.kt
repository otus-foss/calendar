package com.otusfoss.calendar.feature.reminders.presentation

import com.otusfoss.calendar.core.events.domain.EventTime
import com.otusfoss.core.dateformat.DateFormatPreference
import com.otusfoss.core.dateformat.DateFormatter
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals

class ReminderTimeTest {
    private val dates = DateFormatter(DateFormatPreference.DayMonthYearDots, "de-CH")
    private val today = LocalDate(2026, 10, 14)

    private fun timed(
        day: Int,
        from: Int,
        endDay: Int,
        to: Int,
    ) = EventTime(LocalDateTime(2026, 10, day, from, 0), LocalDateTime(2026, 10, endDay, to, 0))

    private fun shows(time: EventTime) = dates.formatReminderTime(time, today)

    @Test
    fun anEventOfTodayShowsItsTimes() {
        assertEquals("14:00 to 15:00", shows(timed(14, 14, 14, 15)))
        assertEquals("All day", shows(EventTime.wholeDays(today)))
    }

    @Test
    fun anEventOfAnotherDayNamesTheDay() {
        assertEquals("Thu 15 Oct, 09:00 to 10:00", shows(timed(15, 9, 15, 10)))
        assertEquals("Thu 15 Oct, all day", shows(EventTime.wholeDays(LocalDate(2026, 10, 15))))
    }

    @Test
    fun aNightEventReadsAsOne() {
        assertEquals("22:00 to 02:00", shows(timed(14, 22, 15, 2)))
    }

    @Test
    fun anEventOverSeveralDaysSaysUntilWhen() {
        assertEquals("15 to 16 October", shows(EventTime.wholeDays(LocalDate(2026, 10, 15), LocalDate(2026, 10, 16))))
        assertEquals("Wed 14 Oct, 18:00 until Fri 16 Oct", shows(timed(14, 18, 16, 12)))
    }
}
