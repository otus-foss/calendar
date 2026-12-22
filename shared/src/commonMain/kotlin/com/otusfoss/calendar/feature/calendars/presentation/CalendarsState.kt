package com.otusfoss.calendar.feature.calendars.presentation

import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.calendars.domain.CalendarRepository
import com.otusfoss.calendar.core.calendars.domain.calendars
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

    /** Gives [calendar] one of the eight colors. */
    fun recolor(
        calendar: CalendarKey,
        color: FolderColor,
    ) = changes.submit(Refusal.SaveCalendar) { calendars.recolor(calendar, color.css) }

    /** Makes a calendar called [name] in [account], in the color the user's calendars use least. */
    fun create(
        account: AccountKey,
        name: String,
    ) = changes.submit(Refusal.CreateCalendar) { calendars.create(account, name.trim(), leastUsedColor().css) }

    /** The first in the order the color sheet lists them, when several are used as little. */
    private fun leastUsedColor(): FolderColor {
        val used =
            calendars.accounts.value
                .orEmpty()
                .calendars
                .groupingBy { FolderColor.nearest(it.color) }
                .eachCount()
        return (FolderColor.entries - FolderColor.Default).minBy { used[it] ?: 0 }
    }
}

/** The CSS name that reads back as this color. */
private val FolderColor.css: String get() = label.lowercase()
