package com.otusfoss.calendar.core.people.data

import com.otusfoss.calendar.core.events.domain.EventTime
import com.otusfoss.core.jmap.calendars.BusyPeriod
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/**
 * The periods that fall between [from] and [until] as the clock in [zone] shows them, in order,
 * with those that overlap or touch joined. A tentative period counts as busy.
 */
internal fun List<BusyPeriod>.busyTimes(
    from: Instant,
    until: Instant,
    zone: TimeZone,
): List<EventTime> =
    filter { it.start < until && it.end > from && it.end > it.start }
        .map { it.onClock(zone) }
        .sortedBy { it.start }
        .fold(emptyList()) { joined, next ->
            val last = joined.lastOrNull()
            if (last == null || next.start > last.end) {
                joined + next
            } else {
                joined.dropLast(1) + last.copy(end = maxOf(last.end, next.end))
            }
        }

// In the hour the clocks repeat, a period can end before it starts by the clock. It keeps its length.
private fun BusyPeriod.onClock(zone: TimeZone): EventTime {
    val first = start.toLocalDateTime(zone)
    val last = end.toLocalDateTime(zone)
    if (last > first) return EventTime(first, last)
    return EventTime(first, (first.toInstant(TimeZone.UTC) + (end - start)).toLocalDateTime(TimeZone.UTC))
}
