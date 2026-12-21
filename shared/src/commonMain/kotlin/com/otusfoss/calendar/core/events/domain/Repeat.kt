package com.otusfoss.calendar.core.events.domain

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate

/** How often an event takes place. The app makes the first five; [Custom] rules come from elsewhere. */
sealed interface Repeat {
    data object Never : Repeat

    data object Daily : Repeat

    /** Every week on [days], which always hold the day the event starts on. */
    data class Weekly(
        val days: Set<DayOfWeek>,
    ) : Repeat

    data object Monthly : Repeat

    data object Yearly : Repeat

    /**
     * A rule the app shows and keeps but cannot make, such as every second week or five times. It
     * ends after the day [until] or after [times] occurrences, or never.
     */
    data class Custom(
        val every: Int,
        val unit: RepeatUnit,
        val until: LocalDate? = null,
        val times: Int? = null,
    ) : Repeat
}

enum class RepeatUnit { Day, Week, Month, Year }

/** Which occurrences of a series a change applies to. */
enum class SeriesScope { This, Following, All }
