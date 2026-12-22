package com.otusfoss.calendar.core.events.presentation

import com.otusfoss.calendar.core.events.domain.Repeat
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.dateformat.firstDayOfWeek
import com.otusfoss.core.dateformat.formatDays
import com.otusfoss.core.dateformat.fullName
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate

/**
 * A rule by its name: "Never", "Every week", "Every weekday", "Every Monday and Wednesday, 6 times",
 * or "Every 2 weeks until 3 March 2027". Several days are named from [weekStart] on. A rule the app
 * cannot make never reads as one it can.
 */
fun DateFormatter.formatRepeat(
    repeat: Repeat,
    weekStart: DayOfWeek = firstDayOfWeek(localeIdentifier),
): String =
    when (repeat) {
        Repeat.Never -> "Never"
        Repeat.Daily -> "Every day"
        is Repeat.Weekly -> weekly(repeat.days, weekStart)
        Repeat.Monthly -> "Every month"
        Repeat.Yearly -> "Every year"
        is Repeat.Custom -> formatCustom(repeat, weekStart)
    }

/** A weekly rule read back from its first day, such as "Every Wednesday from 14 October". */
fun DateFormatter.formatRepeatLine(
    repeat: Repeat.Weekly,
    start: LocalDate,
    weekStart: DayOfWeek = firstDayOfWeek(localeIdentifier),
): String = "${everyDays(repeat.days, weekStart)} from ${formatDays(start, start)}"

// One day is the start's own, which the date beside the rule already says.
private fun weekly(
    days: Set<DayOfWeek>,
    weekStart: DayOfWeek,
): String = if (days.size == 1) "Every week" else everyDays(days, weekStart)

private fun everyDays(
    days: Set<DayOfWeek>,
    weekStart: DayOfWeek,
): String =
    when (days) {
        DayOfWeek.entries.toSet() -> "Every day"
        WEEKDAYS -> "Every weekday"
        else -> "Every ${days.sortedBy { it.daysAfter(weekStart) }.map { it.fullName }.listed()}"
    }

private fun DayOfWeek.daysAfter(first: DayOfWeek): Int = (ordinal - first.ordinal).mod(DayOfWeek.entries.size)

/** "Monday", "Monday and Wednesday", or "Monday, Wednesday and Friday". */
private fun List<String>.listed(): String = if (size == 1) single() else "${dropLast(1).joinToString()} and ${last()}"

private fun DateFormatter.formatCustom(
    rule: Repeat.Custom,
    weekStart: DayOfWeek,
): String {
    val noun = rule.unit.name.lowercase()
    val often =
        when {
            rule.days.isNotEmpty() -> weekly(rule.days, weekStart)
            rule.every == 1 -> "Every $noun"
            else -> "Every ${counted(rule.every, noun)}"
        }
    val until = rule.until
    val times = rule.times
    return when {
        until != null -> "$often until ${formatDate(until)}"
        times != null -> "$often, ${if (times == 1) "once" else "$times times"}"
        rule.every == 1 -> "$often, custom"
        else -> often
    }
}

private val WEEKDAYS =
    setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY)
