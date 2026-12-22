package com.otusfoss.calendar.feature.schedule.presentation.components

import androidx.compose.runtime.Composable
import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.core.settings.domain.ScheduleView
import com.otusfoss.calendar.feature.schedule.presentation.ScheduleUi
import com.otusfoss.core.designsystem.calendar.month.elements.CalendarDates
import com.otusfoss.core.designsystem.theme.colors.FolderColor
import com.otusfoss.core.settings.presentation.components.LocalDateFormatter

/** A string that names the occurrence, for a list's key or a grid's block. */
internal val Occurrence.blockId: String
    get() = with(key.event) { "${account.loginId}/${account.accountId}/$id/${key.recurrenceId}" }

/** What the week strip, the month, and the year draw on: the selection and a dot per calendar. */
@Composable
internal fun calendarDates(ui: ScheduleUi): CalendarDates {
    val shown = ui.shownDays()
    return CalendarDates(
        today = ui.today,
        selected = shown.first()..shown.last(),
        weekStart = ui.weekStart,
        formatter = LocalDateFormatter.current,
        dots =
            ui.days.days
                .associateWith { day -> ui.days.calendarsOn(day).map { FolderColor.nearest(it.color) } }
                .filterValues { it.isNotEmpty() },
        // While the month lists what is coming, no day is picked.
        showsSelection = ui.view != ScheduleView.Month || ui.upcoming == null,
    )
}
