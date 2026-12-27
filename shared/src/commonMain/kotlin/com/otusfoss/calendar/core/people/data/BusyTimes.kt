package com.otusfoss.calendar.core.people.data

import com.otusfoss.calendar.core.events.domain.EventTime
import com.otusfoss.calendar.core.events.domain.after
import com.otusfoss.calendar.core.people.domain.Availability
import com.otusfoss.calendar.core.people.domain.joined
import com.otusfoss.core.jmap.calendars.BusyPeriod
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/**
 * What of these periods falls between [from] and [until], as the clock in [zone] shows it. A
 * tentative period counts as busy. A period that ends before it starts says nothing about the rest, so
 * the whole answer is unknown.
 */
internal fun List<BusyPeriod>.known(
    from: Instant,
    until: Instant,
    zone: TimeZone,
): Availability {
    if (any { it.end < it.start }) return Availability.Unknown
    val within = filter { it.start < until && it.end > from && it.end > it.start }
    return Availability.Known(
        times = within.map { it.onClock(zone) }.joined(),
        confirmed = within.filter { it.busyStatus == "confirmed" }.map { it.onClock(zone) }.joined(),
    )
}

// In the hour the clocks repeat, a period can end before it starts by the clock. It keeps its length.
private fun BusyPeriod.onClock(zone: TimeZone): EventTime {
    val first = start.toLocalDateTime(zone)
    val last = end.toLocalDateTime(zone)
    if (last > first) return EventTime(first, last)
    return EventTime(first, first.after(end - start))
}
