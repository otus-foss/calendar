package com.otusfoss.calendar.feature.invitations.domain

import com.otusfoss.calendar.core.events.domain.EventTime
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlin.math.abs

/**
 * The free times for a meeting as long as [time], the best first. They start on a quarter hour, lie
 * between 08:00 and 18:00, do not start before [now], and overlap nothing in [busy]. Those of the
 * event's day come first, then those of each following day up to two weeks ahead. Within a day the
 * closest to the event's time of day comes first, and of two equally close ones the earlier. The
 * event's own time is left out. A past event is searched from today, and a whole-day one, which no
 * working day holds, has none.
 */
fun freeTimes(
    time: EventTime,
    busy: List<EventTime>,
    now: LocalDateTime,
): Sequence<EventTime> {
    if (time.allDay) return emptySequence()
    val length = (time.end.minuteOfTime() - time.start.minuteOfTime()).toInt()
    val wanted = time.start.time.minuteOfDay
    val first = maxOf(time.start.date, now.date)
    return (0..DAYS_AHEAD)
        .asSequence()
        .map { first.plus(it, DateTimeUnit.DAY) }
        .flatMap { day ->
            (OPENS..CLOSES - length step STEP)
                .asSequence()
                .map { day.slot(it, length) }
                .filter { slot -> slot.start >= now && slot.start != time.start && busy.none(slot::overlaps) }
                // The sort is stable, so of two equally close slots the earlier one stays first.
                .sortedBy { abs(it.start.time.minuteOfDay - wanted) }
        }
}

/**
 * The free time to show after [current]: the best one while [current] is none of them, else the next
 * best, and the best again after the last. Null when there is none.
 */
fun Sequence<EventTime>.after(current: EventTime): EventTime? {
    val all = toList()
    return all.getOrNull(all.indexOfFirst { it.start == current.start } + 1) ?: all.firstOrNull()
}

private fun LocalDate.slot(
    from: Int,
    length: Int,
): EventTime = EventTime(at(from), at(from + length))

private fun LocalDate.at(minute: Int): LocalDateTime = atTime(minute / MINUTES_PER_HOUR, minute % MINUTES_PER_HOUR)

private val LocalTime.minuteOfDay: Int get() = hour * MINUTES_PER_HOUR + minute

/** Minutes on the clock since a fixed point, so a length stays what the clock shows over a time change. */
private fun LocalDateTime.minuteOfTime(): Long = toInstant(TimeZone.UTC).epochSeconds / SECONDS_PER_MINUTE

private const val MINUTES_PER_HOUR = 60
private const val SECONDS_PER_MINUTE = 60
private const val OPENS = 8 * MINUTES_PER_HOUR
private const val CLOSES = 18 * MINUTES_PER_HOUR
private const val STEP = 15
private const val DAYS_AHEAD = 14
