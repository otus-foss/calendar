package com.otusfoss.calendar.feature.calendars.presentation

import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.calendars.domain.CalendarRepository
import com.otusfoss.calendar.core.sync.presentation.ChangeToasts
import com.otusfoss.calendar.core.sync.presentation.Refusal

/** What the user changes on calendars. Each change shows at once; a refused one is taken back and named. */
class CalendarsState(
    private val calendars: CalendarRepository,
    private val changes: ChangeToasts,
) {
    fun setShown(
        calendar: CalendarKey,
        shown: Boolean,
    ) = changes.submit(Refusal.SaveCalendar) { calendars.setShown(calendar, shown) }
}
