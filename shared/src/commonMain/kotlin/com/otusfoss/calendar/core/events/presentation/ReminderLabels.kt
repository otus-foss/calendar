package com.otusfoss.calendar.core.events.presentation

import kotlin.time.Duration

/**
 * The reminders of an event, such as "None", "At start time", or "15 minutes before". Of several,
 * it names the one closest to the start and counts the others: "15 minutes before and 1 more".
 */
fun formatReminders(reminders: List<Duration>): String =
    when (reminders.size) {
        0 -> "None"
        1 -> formatReminder(reminders.single())
        else -> "${formatReminder(reminders.min())} and ${reminders.size - 1} more"
    }

private fun formatReminder(beforeStart: Duration): String {
    if (beforeStart.inWholeSeconds == 0L) return "At start time"
    return beforeStart.toComponents { days, hours, minutes, seconds, _ ->
        listOf(days.toInt() to "day", hours to "hour", minutes to "minute", seconds to "second")
            .filter { (count, _) -> count > 0 }
            .joinToString(" ", postfix = " before") { (count, noun) -> counted(count, noun) }
    }
}
