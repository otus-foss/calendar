package com.otusfoss.calendar.feature.search.presentation

import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.core.events.domain.OccurrenceOrder
import com.otusfoss.calendar.core.events.presentation.formatShortDay
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.dateformat.formatDays
import com.otusfoss.core.dateformat.formatLongDay
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateRange
import kotlinx.datetime.minus
import kotlinx.datetime.plus

/** The results of one day. */
data class SearchDay(
    val date: LocalDate,
    val events: List<Occurrence>,
)

/**
 * [results] under the day each starts on, days in order. An event that began before the first of the
 * [asked] days stands under that day, so no heading lies outside what was asked for.
 */
fun searchDays(
    results: List<Occurrence>,
    asked: LocalDateRange? = null,
): List<SearchDay> =
    results
        .groupBy { maxOf(it.time.start.date, asked?.start ?: it.time.start.date) }
        .map { (date, events) -> SearchDay(date, events.sortedWith(OccurrenceOrder)) }
        .sortedBy { it.date }

/**
 * How many rows, with each day's heading, stand before the first event that is not over by [today],
 * or before the last day when all of them are.
 */
fun List<SearchDay>.rowsBefore(today: LocalDate): Int {
    val coming = indexOfFirst { day -> day.events.any { it.time.lastDay >= today } }
    val passed = if (coming >= 0) take(coming) else dropLast(1)
    return passed.sumOf { it.events.size + 1 }
}

/** A range the Date sheet offers by name. */
data class DayChoice(
    val label: String,
    val days: LocalDateRange,
)

/** Today, and the week and the month that hold it. Weeks start on [weekStart]. */
fun dayChoices(
    today: LocalDate,
    weekStart: DayOfWeek,
): List<DayChoice> {
    val week = today.minus((today.dayOfWeek.ordinal - weekStart.ordinal + DAYS) % DAYS, DateTimeUnit.DAY)
    val month = LocalDate(today.year, today.month, 1)
    return listOf(
        DayChoice("Today", today..today),
        DayChoice("This week", week..week.plus(DAYS - 1, DateTimeUnit.DAY)),
        DayChoice("This month", month..month.plus(1, DateTimeUnit.MONTH).minus(1, DateTimeUnit.DAY)),
    )
}

/** What the Date pill says for [days]: the name of a choice, one day, or the range. */
fun DateFormatter.formatSearchDays(
    days: LocalDateRange,
    today: LocalDate,
    weekStart: DayOfWeek,
): String {
    val named = dayChoices(today, weekStart).firstOrNull { it.days == days }
    val first = days.start
    val last = days.endInclusive
    val otherYear = first.year != today.year || last.year != today.year
    return when {
        named != null -> named.label
        first == last -> formatShortDay(first, withYear = otherYear)
        first.year != last.year -> "${formatShortDay(first, true)} to ${formatShortDay(last, true)}"
        otherYear -> "${formatDays(first, last)} ${first.year}"
        else -> formatDays(first, last)
    }
}

/** The heading over a day of results, which names the year only when it is another one. */
fun DateFormatter.formatResultDay(
    date: LocalDate,
    today: LocalDate,
): String = formatLongDay(date, withYear = date.year != today.year)

private const val DAYS = 7
