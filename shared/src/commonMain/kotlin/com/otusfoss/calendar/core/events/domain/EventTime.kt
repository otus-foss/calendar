package com.otusfoss.calendar.core.events.domain

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateRange
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours

/** From [start] to [end] on the device's clock. An [allDay] event ends at the midnight after its last day. */
data class EventTime(
    val start: LocalDateTime,
    val end: LocalDateTime,
    val allDay: Boolean = false,
) {
    /** The last day it touches. An event that ends at midnight does not touch the day that begins then. */
    val lastDay: LocalDate
        get() =
            if (end.time == MIDNIGHT && end.date > start.date) end.date.minus(1, DateTimeUnit.DAY) else end.date

    /** Every day it touches. */
    val days: LocalDateRange get() = start.date..lastDay

    /**
     * Whether it is one stretch over its days rather than an event that runs past midnight: whole days, or at
     * least 24 hours, by the clock or as they pass in [zone], where a night can have an hour more.
     */
    fun joinsDays(zone: TimeZone): Boolean =
        lastDay > start.date &&
            (allDay || end >= start.after(24.hours) || end.toInstant(zone) - start.toInstant(zone) >= 24.hours)

    /** Whether it shares any time with [other]. Events that only meet, one ending as the other starts, do not. */
    fun overlaps(other: EventTime): Boolean = start < other.end && other.start < end

    /** Whether the two compete for the same time. A whole-day event fills no hours, so only another one does. */
    fun clashesWith(other: EventTime): Boolean = allDay == other.allDay && overlaps(other)

    companion object {
        /** The whole days from [first] to [last]. */
        fun wholeDays(
            first: LocalDate,
            last: LocalDate = first,
        ): EventTime = EventTime(first.atTime(MIDNIGHT), last.plus(1, DateTimeUnit.DAY).atTime(MIDNIGHT), allDay = true)
    }
}

/** [length] after this by the clock alone, without the hours a zone skips or repeats. */
fun LocalDateTime.after(length: Duration): LocalDateTime =
    (toInstant(TimeZone.UTC) + length).toLocalDateTime(TimeZone.UTC)

val MIDNIGHT = LocalTime(0, 0)
