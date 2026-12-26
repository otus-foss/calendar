package com.otusfoss.calendar.feature.reminders.presentation

import com.otusfoss.calendar.core.events.domain.EventTime
import com.otusfoss.calendar.core.events.presentation.formatEventDays
import com.otusfoss.calendar.core.events.presentation.formatShortDay
import com.otusfoss.calendar.core.events.presentation.formatTimes
import com.otusfoss.calendar.core.events.presentation.spansDays
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.dateformat.paddedClockTime
import kotlinx.datetime.LocalDate

/**
 * The time a reminder shows, such as "11:00 to 12:00". For an event on another day than
 * [remindedOn] it names the day, "Thu 15 Oct, 11:00 to 12:00", which stays true after midnight.
 */
fun DateFormatter.formatReminderTime(
    time: EventTime,
    remindedOn: LocalDate,
): String {
    val day = formatShortDay(time.start.date)
    return when {
        time.spansDays && time.allDay -> formatEventDays(time, withYear = false)
        time.spansDays -> "$day, ${paddedClockTime(time.start.time)} until ${formatShortDay(time.lastDay)}"
        time.start.date == remindedOn -> formatTimes(time)
        time.allDay -> "$day, all day"
        else -> "$day, ${formatTimes(time)}"
    }
}
