package com.otusfoss.calendar.core.events.presentation

import com.otusfoss.calendar.core.events.domain.EventTime
import com.otusfoss.calendar.core.events.domain.MIDNIGHT
import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.core.events.domain.after
import com.otusfoss.calendar.core.people.domain.Person
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.dateformat.formatDays
import com.otusfoss.core.dateformat.formatLongDay
import com.otusfoss.core.dateformat.formatNamedDay
import com.otusfoss.core.dateformat.paddedClockTime
import com.otusfoss.core.dateformat.shortWeekday
import kotlinx.datetime.LocalDate
import kotlin.time.Duration.Companion.hours

/** The title to show, which an event without one gets from here. */
val Occurrence.shownTitle: String get() = title.ifBlank { "Untitled event" }

/** The longest a timed event over midnight lasts before it needs two days to be understood. */
private val NIGHT = 12.hours

/**
 * Whether the event is written with two days: a whole-day event over more than one, or a timed one
 * that goes past midnight and lasts longer than a [NIGHT]. "22:00 to 02:00" already says that it
 * ends the next morning, "12:00 to 09:30" does not.
 */
val EventTime.spansDays: Boolean
    get() = lastDay > start.date && (allDay || end > start.after(NIGHT))

/** The times on the 24-hour clock, such as "11:00 to 12:00", or "All day". */
fun formatTimes(time: EventTime): String =
    if (time.allDay) "All day" else "${paddedClockTime(time.start.time)} to ${paddedClockTime(time.end.time)}"

/**
 * The times as a screen reader hears them at a block. An event over several days names both, since
 * each day's block shows only its part: "Wed 14 Oct 09:00 to Fri 16 Oct 10:00".
 */
fun DateFormatter.formatSpokenTimes(time: EventTime): String {
    if (!time.spansDays) return formatTimes(time)
    val otherYear = time.start.year != time.lastDay.year
    val first = formatShortDay(time.start.date, withYear = otherYear)
    val last = formatShortDay(time.lastDay, withYear = otherYear)
    return if (time.allDay) {
        "All day, $first to $last"
    } else {
        "$first ${paddedClockTime(time.start.time)} to $last ${paddedClockTime(time.end.time)}"
    }
}

/** What a list row says about an event's time: "11:00" and "12:00", or only "All day". */
data class RowTimes(
    val start: String,
    val end: String?,
)

/**
 * The event's times in a list of one [day], cut at midnight as in that day's hours: what began before
 * starts at 00:00, and what goes on for days ends at 00:00. An event that only lasts into the night
 * keeps its end.
 */
fun EventTime.rowTimes(day: LocalDate): RowTimes {
    val from = if (day > start.date) MIDNIGHT else start.time
    val until = if (day < lastDay && spansDays) MIDNIGHT else end.time
    val fillsDay = start < end && from == MIDNIGHT && until == MIDNIGHT
    return if (allDay ||
        fillsDay
    ) {
        RowTimes("All day", null)
    } else {
        RowTimes(paddedClockTime(from), paddedClockTime(until))
    }
}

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
 * Who invites and when, such as "Ruby Stein, 10:30 to 11:00". An event over several days says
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
