package com.otusfoss.calendar.core.events.presentation

import com.otusfoss.calendar.core.events.domain.EventTime
import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.core.people.domain.Person
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.dateformat.formatDays
import com.otusfoss.core.dateformat.formatLongDay
import com.otusfoss.core.dateformat.formatNamedDay
import com.otusfoss.core.dateformat.paddedClockTime
import com.otusfoss.core.dateformat.shortWeekday
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.atTime
import kotlinx.datetime.plus

/** The title to show, which an event without one gets from here. */
val Occurrence.shownTitle: String get() = title.ifBlank { "Untitled event" }

/**
 * Whether the event is written with two days: a whole-day event over more than one, or a timed one
 * that lasts into the next afternoon or for 24 hours. "22:00 to 02:00" already says that it ends the
 * next morning.
 */
val EventTime.spansDays: Boolean
    get() = lastDay > start.date && (allDay || end >= nextDay.atTime(minOf(start.time, NOON)))

private val EventTime.nextDay: LocalDate get() = start.date.plus(1, DateTimeUnit.DAY)

private const val NOON_HOUR = 12
private val NOON = LocalTime(NOON_HOUR, minute = 0)

/** The times on the 24-hour clock, such as "11:00 to 12:00", or "All day". */
fun formatTimes(time: EventTime): String =
    if (time.allDay) "All day" else "${paddedClockTime(time.start.time)} to ${paddedClockTime(time.end.time)}"

/**
 * The day of the event, such as "Wednesday, 14 October 2026", or its days, "15 to 16 October 2026".
 * Days in two years name both years, also without [withYear].
 */
fun DateFormatter.formatEventDays(
    time: EventTime,
    withYear: Boolean = true,
): String {
    val first = time.start.date
    val last = time.lastDay
    return when {
        !time.spansDays -> formatLongDay(first, withYear)
        first.year != last.year -> "${formatDate(first)} to ${formatDate(last)}"
        withYear -> formatDays(first, last).followedBy(last.year)
        else -> formatDays(first, last)
    }
}

/** A day for the side of a list row, such as "Fri 16 Oct". */
fun DateFormatter.formatShortDay(
    date: LocalDate,
    withYear: Boolean = false,
): String = "${shortWeekday(date.dayOfWeek)} ${formatNamedDay(date, withYear)}"

/**
 * Who invites and when, such as "Mara König, 10:30 to 11:00". An event over several days says
 * until when, since the row shows only its first day.
 */
fun DateFormatter.formatInvitationLine(
    organizer: Person,
    time: EventTime,
): String = "${organizer.label}, ${formatInvitationTime(time)}"

/** A day with its month written out and its year, such as "3 March 2027". */
internal fun DateFormatter.formatDate(date: LocalDate): String = formatDays(date, date).followedBy(date.year)

private fun DateFormatter.formatInvitationTime(time: EventTime): String {
    if (!time.spansDays) return if (time.allDay) "all day" else formatTimes(time)
    val from = if (time.allDay) "all day" else paddedClockTime(time.start.time)
    return "$from until ${formatShortDay(time.lastDay, withYear = time.lastDay.year != time.start.year)}"
}

/** These days with [year] after them, behind a comma where the month comes first. */
private fun String.followedBy(year: Int): String = if (first().isDigit()) "$this $year" else "$this, $year"
