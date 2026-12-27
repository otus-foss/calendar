package com.otusfoss.calendar.core.events.data.invitations

import com.otusfoss.calendar.core.events.data.Participation
import com.otusfoss.calendar.core.events.data.localStart
import com.otusfoss.calendar.core.events.data.occurrence
import com.otusfoss.calendar.core.events.data.overrides
import com.otusfoss.core.jmap.calendars.CalendarEvent
import com.otusfoss.core.jmap.calendars.recurrence.EventOccurrence
import com.otusfoss.core.jmap.calendars.recurrence.isRecurring
import com.otusfoss.core.jmap.calendars.recurrence.occurrences
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateRange
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus

/**
 * Whether this event, or one occurrence of a series, waits for the answer of the user, who takes
 * part as one of [addresses].
 */
internal fun CalendarEvent.awaitsAnswer(addresses: List<String>): Boolean =
    !isCancelled && Participation(this, addresses).unanswered

/** Whether anyone takes part, in the event or in one of its occurrences. Most events have nobody. */
internal val CalendarEvent.namesPeople: Boolean
    get() =
        PARTICIPANTS in json ||
            overrides().values.any { patch -> patch.keys.any { it.startsWith(PARTICIPANTS) } }

/**
 * The next time this event takes place that has not ended at [now] and waits for the user's answer;
 * null when none does.
 */
internal fun CalendarEvent.nextAwaiting(
    addresses: List<String>,
    now: LocalDateTime,
    zone: TimeZone,
): EventOccurrence? {
    val waits = { one: EventOccurrence -> one.end > now && one.event.awaitsAnswer(addresses) }
    if (!isRecurring) return occurrence(recurrenceId = null, zone)?.takeIf(waits)
    return lastAwaitingDay(addresses, now.date)?.let { last ->
        spans(now.date, last).firstNotNullOfOrNull {
            occurrences(it.start, it.endInclusive, zone).firstOrNull(waits)
        }
    }
}

/**
 * The last day a series can hold an occurrence that waits. A series the user has not answered can
 * wait at any later date. In an answered one only an override can ask again, so an endless series
 * the user accepted is not walked through.
 */
private fun CalendarEvent.lastAwaitingDay(
    addresses: List<String>,
    today: LocalDate,
): LocalDate? {
    if (Participation(this, addresses).unanswered) return today.plus(SEARCH_YEARS, DateTimeUnit.YEAR)
    // A date the organizer moved waits where it went, which can be far from the date its key names.
    return overrides()
        .entries
        .flatMap { (id, patch) -> listOfNotNull(LocalDateTime.Formats.ISO.parseOrNull(id), patch.localStart()) }
        .maxOrNull()
        ?.date
        ?.plus(1, DateTimeUnit.YEAR)
}

/** Ever longer stretches of days from [today] to [last], so a near occurrence is found cheaply. */
private fun spans(
    today: LocalDate,
    last: LocalDate,
): Sequence<LocalDateRange> =
    SPAN_ENDS
        .asSequence()
        .map { minOf(today.plus(it, DateTimeUnit.DAY), last) }
        .distinct()
        .runningFold(today..today) { before, end -> before.endInclusive..end }
        .drop(1)

private const val PARTICIPANTS = "participants"
private const val SEARCH_YEARS = 30

private const val A_MONTH = 32
private const val A_YEAR = 370
private const val FIVE_YEARS = 1_850
private const val ANY_RULE = 11_000

/** How far the stretches that are searched reach, in days. */
private val SPAN_ENDS = listOf(A_MONTH, A_YEAR, FIVE_YEARS, ANY_RULE)
