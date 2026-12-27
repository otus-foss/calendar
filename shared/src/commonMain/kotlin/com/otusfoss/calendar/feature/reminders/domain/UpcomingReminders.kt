package com.otusfoss.calendar.feature.reminders.domain

import com.otusfoss.calendar.core.events.domain.EventDetails
import com.otusfoss.calendar.core.events.domain.EventRepository
import com.otusfoss.calendar.core.events.domain.EventTime
import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.core.time.DeviceClock
import kotlinx.coroutines.flow.first
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDateRange
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/** How far ahead reminders are planned. A later run finds the ones after. */
val PLANNED_AHEAD: Duration = 7.days

/** The longest a reminder can come before its event and still be planned in time. */
private val LONGEST_LEAD = 28.days

/** How long the reminder of an event that takes no time stays, so it still shows. */
private val SHORTEST_STAY = 15.minutes

/**
 * The reminders of events that are not over which are due, or come due within [PLANNED_AHEAD],
 * soonest first. The repository leaves out hidden calendars and called-off events. One that the user
 * declined, or that still awaits an answer, does not remind either. An event in several accounts
 * reminds once for each start.
 */
suspend fun EventRepository.reminders(clock: DeviceClock): List<Reminder> {
    val now = clock.clock.now()
    val zone = clock.zone()
    return occurrences(reminderDays(now, zone))
        .first()
        // A sync may move or answer an event before its details are read, so they alone say when.
        .mapNotNull { event(it.key).first() }
        .filter { it.occurrence.reminds(now, zone) }
        .flatMap { it.reminders(zone) }
        .filter { it.at <= now + PLANNED_AHEAD }
        .merged()
        .sortedBy { it.at }
}

/** The days whose events can have a reminder to plan at [now], from the day of one that still shows. */
internal fun reminderDays(
    now: Instant,
    zone: TimeZone,
): LocalDateRange {
    val today = now.toLocalDateTime(zone).date
    val first = (now - SHORTEST_STAY).toLocalDateTime(zone).date
    return first..today.plus((PLANNED_AHEAD + LONGEST_LEAD).inWholeDays, DateTimeUnit.DAY)
}

private fun Occurrence.reminds(
    now: Instant,
    zone: TimeZone,
): Boolean = !awaitsAnswer && !declined && ends(zone) > now

/** Its reminders that nobody has dismissed. */
private fun EventDetails.reminders(zone: TimeZone): List<Reminder> =
    reminders.mapNotNull { before ->
        val at = reminderTime(occurrence.time, before, zone, inHours = before in timing.inHours)
        val dismissed = timing.dismissed[before]
        Reminder(occurrence, before, at, occurrence.ends(zone)).takeIf { dismissed == null || at > dismissed }
    }

/**
 * When the reminder [before] the start of [time] comes due in [zone]. Whole days count on the
 * calendar, so "1 day before" keeps its clock time when the clocks change. One that counts
 * [inHours] is that long before the start. A whole-day event counts from midnight.
 */
fun reminderTime(
    time: EventTime,
    before: Duration,
    zone: TimeZone,
    inHours: Boolean = false,
): Instant {
    val days = if (inHours) 0 else before.inWholeDays
    return time.start.date
        .minus(days, DateTimeUnit.DAY)
        .atTime(time.start.time)
        .toInstant(zone) - (before - days.days)
}

private fun Occurrence.ends(zone: TimeZone): Instant {
    val start = time.start.toInstant(zone)
    val end = time.end.toInstant(zone)
    return if (end > start) end else start + SHORTEST_STAY
}

/** One reminder per event, start, and time it is due. The user's own copy stands for the others, or else the first. */
private fun List<Reminder>.merged(): List<Reminder> =
    sortedWith(compareByDescending<Reminder> { it.occurrence.access.edit }.thenBy { it.occurrence.key.tag })
        .groupBy { it.subject to it.at }
        .values
        .map { same ->
            same.first().copy(copies = same.map { it.occurrence.key }.distinct().drop(1))
        }
