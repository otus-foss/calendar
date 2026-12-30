package com.otusfoss.calendar.core.settings.domain

import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

/** The ways to look at the calendar, in the order of the switch. */
enum class ScheduleView { Agenda, Day, ThreeDays, Month }

/** What the user chose for the app on this device. */
data class CalendarSettings(
    /** The view the app was last used in, which it opens on. */
    val view: ScheduleView = ScheduleView.Agenda,
    /** Where new events go; null until the user picks, which leaves it to the first account. */
    val defaultCalendar: CalendarKey? = null,
    /** The reminder a new event starts with; null for none. */
    val reminder: Duration? = DEFAULT_REMINDER,
    /** Whether the Schedule lists the events the user declined. */
    val showsDeclined: Boolean = true,
    /**
     * While the server has not answered for [defaultCalendar]: the choices before it, the last
     * confirmed one first, to go back to. Empty once it has.
     */
    val earlierDefaults: List<CalendarKey?> = emptyList(),
)

private val DEFAULT_REMINDER = 15.minutes
