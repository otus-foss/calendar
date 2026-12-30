package com.otusfoss.calendar.core.events.presentation

/** [count] of [noun], such as "1 minute", "5 minutes", or "1,284 events". */
internal fun counted(
    count: Int,
    noun: String,
): String = if (count == 1) "1 $noun" else "${count.grouped()} ${noun}s"

/** The number with a comma between thousands. */
internal fun Int.grouped(): String =
    toString()
        .reversed()
        .chunked(GROUP)
        .joinToString(",")
        .reversed()

private const val GROUP = 3
