package com.otusfoss.calendar.feature.calendars.presentation

import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.calendars.domain.CalendarRepository
import com.otusfoss.calendar.core.sync.presentation.ChangeToasts
import com.otusfoss.calendar.core.sync.presentation.Refusal
import com.otusfoss.core.designsystem.theme.colors.FolderColor

/** What the user changes on calendars. Each change shows at once; a refused one is taken back and named. */
class CalendarsState(
    private val calendars: CalendarRepository,
    private val changes: ChangeToasts,
) {
    fun setShown(
        calendar: CalendarKey,
        shown: Boolean,
    ) = changes.submit(Refusal.SaveCalendar) { calendars.setShown(calendar, shown) }

    /** Renames [calendar] to [name] without the spaces around it. */
    fun rename(
        calendar: CalendarKey,
        name: String,
    ) = changes.submit(Refusal.SaveCalendar) { calendars.rename(calendar, name.trim()) }

    /** Gives [calendar] one of the eight colors, written as the CSS name that reads back as that color. */
    fun recolor(
        calendar: CalendarKey,
        color: FolderColor,
    ) = changes.submit(Refusal.SaveCalendar) { calendars.recolor(calendar, color.label.lowercase()) }

    fun create(
        account: AccountKey,
        name: String,
    ) = changes.submit(Refusal.CreateCalendar) { calendars.create(account, name.trim()) }
}
