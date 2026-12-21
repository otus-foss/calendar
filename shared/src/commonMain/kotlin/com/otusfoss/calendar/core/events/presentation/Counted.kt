package com.otusfoss.calendar.core.events.presentation

/** [count] of [noun], such as "1 minute" or "5 minutes". */
internal fun counted(
    count: Int,
    noun: String,
): String = if (count == 1) "1 $noun" else "$count ${noun}s"
