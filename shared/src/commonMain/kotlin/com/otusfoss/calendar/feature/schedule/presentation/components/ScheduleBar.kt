package com.otusfoss.calendar.feature.schedule.presentation.components

import androidx.compose.runtime.Composable
import com.otusfoss.calendar.core.settings.domain.ScheduleView
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_add
import com.otusfoss.core.designsystem.resources.symbol_calendar_month
import com.otusfoss.core.designsystem.resources.symbol_calendar_today
import com.otusfoss.core.designsystem.resources.symbol_view_3_days
import com.otusfoss.core.designsystem.resources.symbol_view_agenda
import com.otusfoss.core.designsystem.shared.actionbar.components.ActionBar
import com.otusfoss.core.designsystem.shared.actionbar.components.BarAction
import com.otusfoss.core.designsystem.shared.actionbar.components.BarTabs
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction

/** The switch between the four views, and New event. */
@Composable
internal fun ScheduleBar(
    view: ScheduleView,
    onView: (ScheduleView) -> Unit,
    onNewEvent: () -> Unit,
) {
    ActionBar(
        primary = BarAction(UiAction("New event", Res.drawable.symbol_add, onClick = onNewEvent)),
        tabs =
            BarTabs(
                ScheduleView.entries.map { entry -> UiAction(entry.label, entry.symbol) { onView(entry) } },
                selected = view.ordinal,
            ),
    )
}

private val ScheduleView.label: String
    get() =
        when (this) {
            ScheduleView.Agenda -> "Agenda"
            ScheduleView.Day -> "Day"
            ScheduleView.ThreeDays -> "3 days"
            ScheduleView.Month -> "Month"
        }

private val ScheduleView.symbol
    get() =
        when (this) {
            ScheduleView.Agenda -> Res.drawable.symbol_view_agenda
            ScheduleView.Day -> Res.drawable.symbol_calendar_today
            ScheduleView.ThreeDays -> Res.drawable.symbol_view_3_days
            ScheduleView.Month -> Res.drawable.symbol_calendar_month
        }
