package com.otusfoss.calendar.feature.schedule.presentation

import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.events.domain.Occurrence
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateRange

/** The events of one loaded range, by day. A day outside the range is not loaded, which is not the same as empty. */
internal class LoadedDays(
    val range: LocalDateRange,
    events: List<Occurrence>,
) {
    private val byDay: Map<LocalDate, List<Occurrence>> =
        events
            .flatMap { event -> event.daysIn(range).map { day -> day to event } }
            .groupBy({ it.first }, { it.second })

    val isEmpty: Boolean get() = byDay.isEmpty()

    /** The events that touch [day], in the repository's order; null when [day] is not loaded. */
    fun on(day: LocalDate): List<Occurrence>? = if (day in range) byDay[day].orEmpty() else null
}

/** The days the event touches that lie in [range]. */
private fun Occurrence.daysIn(range: LocalDateRange): LocalDateRange =
    maxOf(time.days.start, range.start)..minOf(time.days.endInclusive, range.endInclusive)

/** The loaded events the Schedule's views read, of the account [scope] or of all. */
class ScheduleDays internal constructor(
    private val loaded: List<LoadedDays>,
    private val scope: AccountKey?,
) {
    /** The events that touch [day], whole days first; null until that day is loaded. */
    fun on(day: LocalDate): List<Occurrence>? =
        loaded
            .firstNotNullOfOrNull { it.on(day) }
            ?.filter { scope == null || it.calendar.account == scope }

    /** One event per calendar that has one on [day], in the day's order, for the dots. */
    fun calendarsOn(day: LocalDate): List<Occurrence> = on(day).orEmpty().distinctBy { it.calendar }

    /** Every loaded day. */
    val days: Sequence<LocalDate> get() = loaded.asSequence().flatMap { it.range }.distinct()

    /** Whether no loaded day has an event, in any account. */
    val isEmpty: Boolean get() = loaded.all { it.isEmpty }
}
