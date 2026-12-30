package com.otusfoss.calendar.feature.exports.data

import kotlinx.datetime.IllegalTimeZoneException
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.UtcOffset
import kotlinx.datetime.asTimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.offsetAt
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** A moment the clocks of a time zone move [from] one offset [to] another. */
internal class ZoneChange(
    val at: Instant,
    val from: UtcOffset,
    val to: UtcOffset,
) {
    /** What the clocks said just before they moved, which is how a `VTIMEZONE` counts. */
    val local: LocalDateTime = at.toLocalDateTime(from.asTimeZone())
}

internal fun timeZoneOrNull(id: String): TimeZone? =
    try {
        TimeZone.of(id)
    } catch (expected: IllegalTimeZoneException) {
        null
    }

/** Every change of the clocks from the start of the year [first] to that of the year [end]. */
internal fun TimeZone.changes(
    first: Int,
    end: Int,
): List<ZoneChange> =
    generateSequence(startOf(first)) { it + STEP }
        .takeWhile { it < startOf(end) }
        .filter { offsetAt(it) != offsetAt(it + STEP) }
        .map { changeAfter(it) }
        .toList()

internal fun startOf(year: Int): Instant = LocalDate(year, 1, 1).atStartOfDayIn(TimeZone.UTC)

/** The change within a step of [start], found by halving the time it can be in. */
private fun TimeZone.changeAfter(start: Instant): ZoneChange {
    val before = offsetAt(start)
    var same = start
    var changed = start + STEP
    while (changed - same > 1.seconds) {
        val middle = Instant.fromEpochSeconds((same.epochSeconds + changed.epochSeconds) / 2)
        if (offsetAt(middle) == before) same = middle else changed = middle
    }
    return ZoneChange(changed, before, offsetAt(changed))
}

/** Shorter than any time a zone kept an offset in the years calendars are about. */
private val STEP = 7.days
