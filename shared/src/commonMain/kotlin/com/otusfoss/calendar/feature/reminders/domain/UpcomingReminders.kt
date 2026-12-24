package com.otusfoss.calendar.feature.reminders.domain

import com.otusfoss.calendar.core.events.domain.EventRepository
import com.otusfoss.calendar.core.events.domain.EventTime
import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.core.time.DeviceClock
import kotlinx.coroutines.flow.first
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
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

/** The least time a reminder stays, so one of an event that takes no time still shows. */
private val SHORTEST_STAY = 15.minutes

/**
 * The reminders of events that are not over which are due, or come due within [PLANNED_AHEAD],
 * soonest first. The repository leaves out hidden calendars and declined and called-off events. One
 * that still awaits an answer does not remind either, nor does a declined time of a series. An event
 * in several accounts reminds once for each start.
 */
suspend fun EventRepository.reminders(clock: DeviceClock): List<Reminder> {
    val now = clock.clock.now()
    val zone = clock.zone()
    return occurrences(reminderDays(now.toLocalDateTime(zone).date))
        .first()
        .filter { !it.awaitsAnswer && !it.declined && it.ends(zone) > now }
        .flatMap { occurrence ->
            event(occurrence.key)
                .first()
                ?.reminders
                .orEmpty()
                .map { Reminder(occurrence, it, reminderTime(occurrence.time, it, zone), occurrence.ends(zone)) }
        }.filter { it.at <= now + PLANNED_AHEAD }
        .merged()
        .sortedBy { it.at }
}

/** The days whose events can have a reminder to plan on [today]. */
internal fun reminderDays(today: LocalDate): LocalDateRange =
    today..today.plus((PLANNED_AHEAD + LONGEST_LEAD).inWholeDays, DateTimeUnit.DAY)

/**
 * When the reminder [before] the start of [time] comes due in [zone]. Whole days count on the
 * calendar, so "1 day before" keeps its clock time when the clocks change. A whole-day event counts
 * from midnight.
 */
fun reminderTime(
    time: EventTime,
    before: Duration,
    zone: TimeZone,
): Instant {
    val days = before.inWholeDays
    return time.start.date
        .minus(days, DateTimeUnit.DAY)
        .atTime(time.start.time)
        .toInstant(zone) - (before - days.days)
}

private fun Occurrence.ends(zone: TimeZone): Instant =
    maxOf(time.end.toInstant(zone), time.start.toInstant(zone) + SHORTEST_STAY)

/** One reminder per event, start, and time it is due. The user's own copy stands for the others, or else the first. */
private fun List<Reminder>.merged(): List<Reminder> =
    sortedWith(compareByDescending<Reminder> { it.occurrence.access.edit }.thenBy { it.occurrence.key.tag })
        .groupBy { it.subject to it.at }
        .values
        .map { same ->
            same.first().copy(copies = same.map { it.occurrence.key }.distinct().drop(1))
        }
