package com.otusfoss.calendar.feature.exports.data

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.UtcOffset
import kotlinx.datetime.plus

/** Changes between the same two offsets that fall on the same weekday and time of a month every year. */
internal class YearlyChanges(
    val changes: List<ZoneChange>,
) {
    /** The `RRULE` that gives them, up to the last one unless they go on until the year [end]. */
    fun rule(end: Int): String {
        val dates = changes.map { it.local.date }
        val month = dates.first().month.ordinal + 1
        val until = changes.last().takeIf { it.local.year < end - 1 }?.let { ";UNTIL=${it.at.inUtc()}" }
        return "FREQ=YEARLY;BYMONTH=$month;${dayRule(dates)}${until.orEmpty()}"
    }

    /** Such as the last Sunday, the second one, or else the one within seven days of the month. */
    private fun dayRule(dates: List<LocalDate>): String {
        val weekday =
            dates
                .first()
                .dayOfWeek.name
                .take(2)
        val week = dates.map { (it.day - 1) / WEEK + 1 }.distinct().singleOrNull()
        val earliest = dates.minOf { it.day }
        return when {
            dates.all { it.plus(1, DateTimeUnit.WEEK).month != it.month } -> "BYDAY=-1$weekday"
            week != null -> "BYDAY=$week$weekday"
            else -> "BYDAY=$weekday;BYMONTHDAY=${(earliest until earliest + WEEK).joinToString(",")}"
        }
    }
}

/** These changes as yearly ones, and those that follow no rule for a few years or more. */
internal fun List<ZoneChange>.byRule(): Pair<List<YearlyChanges>, List<ZoneChange>> {
    val (yearly, single) = groupBy(ZoneChange::pattern).values.flatMap { it.runs() }.partition { it.size >= FEW_YEARS }
    return yearly.map(::YearlyChanges).sortedBy { it.changes.first().at } to single.flatten().sortedBy { it.at }
}

/** Splits changes of one pattern where a year is missing or the days no longer fit in one week. */
private fun List<ZoneChange>.runs(): List<List<ZoneChange>> =
    fold(emptyList<List<ZoneChange>>()) { runs, change ->
        val last = runs.lastOrNull()
        if (last?.goesOnWith(change) == true) {
            runs.dropLast(1).plusElement(last + change)
        } else {
            runs.plusElement(listOf(change))
        }
    }

private fun List<ZoneChange>.goesOnWith(change: ZoneChange): Boolean {
    val days = (this + change).map { it.local.day }
    return change.local.year == last().local.year + 1 && days.max() - days.min() < WEEK
}

private data class Pattern(
    val from: UtcOffset,
    val to: UtcOffset,
    val month: Int,
    val weekday: Int,
    val time: LocalTime,
)

private val ZoneChange.pattern: Pattern
    get() = Pattern(from, to, local.month.ordinal, local.dayOfWeek.ordinal, local.time)

private const val WEEK = 7
private const val FEW_YEARS = 3
