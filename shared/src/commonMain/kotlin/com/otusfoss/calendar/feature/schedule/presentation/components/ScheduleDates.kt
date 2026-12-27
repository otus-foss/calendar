package com.otusfoss.calendar.feature.schedule.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.core.events.presentation.shownTitle
import com.otusfoss.calendar.core.settings.domain.ScheduleView
import com.otusfoss.calendar.feature.schedule.presentation.ScheduleUi
import com.otusfoss.core.designsystem.calendar.month.components.DateRoomState
import com.otusfoss.core.designsystem.calendar.month.components.DateStop
import com.otusfoss.core.designsystem.calendar.month.components.rememberDateRoomState
import com.otusfoss.core.designsystem.calendar.month.elements.CalendarDates
import com.otusfoss.core.designsystem.calendar.month.elements.DateEvent
import com.otusfoss.core.designsystem.theme.colors.FolderColor
import com.otusfoss.core.settings.presentation.components.LocalDateFormatter
import kotlinx.datetime.TimeZone

/** A string that names the occurrence, for a list's key or a grid's block. */
internal val Occurrence.blockId: String
    get() = with(key.event) { "${account.loginId}/${account.accountId}/$id/${key.recurrenceId}" }

/** This event as the month draws it. */
private fun Occurrence.onDates(zone: TimeZone): DateEvent =
    DateEvent(
        id = blockId,
        title = shownTitle,
        calendar = with(calendar) { "${account.loginId}/${account.accountId}/$id" },
        color = FolderColor.nearest(color),
        days = time.days,
        joined = time.joinsDays(zone),
        proposed = awaitsAnswer,
        declined = declined,
    )

/**
 * The date room, which stands where it was left when the page comes back. The Month view rests on its
 * month, except in a short window, where its month is on the page.
 */
@Composable
internal fun rememberKeptDateRoom(ui: ScheduleUi): DateRoomState {
    val restsAt = if (ui.view == ScheduleView.Month && !ui.monthOnPage()) DateStop.Month else DateStop.Week
    var stop by rememberSaveable { mutableStateOf(DateStop.Week) }
    // Open from the first frame: a shut room goes back to the selected day's month.
    val room = rememberDateRoomState(ui.month, ui.weekStart, startsAt = stop, restsAt = restsAt)
    LaunchedEffect(room) { snapshotFlow { room.stop }.collect { stop = it } }
    return room
}

/** What the week strip, the month, and the year draw on: the selection and the events of the loaded days. */
@Composable
internal fun calendarDates(ui: ScheduleUi): CalendarDates {
    val shown = ui.shownDays()
    return CalendarDates(
        today = ui.today,
        selected = shown.first()..shown.last(),
        weekStart = ui.weekStart,
        formatter = LocalDateFormatter.current,
        // The events are read again when the device's zone changes.
        events = remember(ui.days) { ui.days.events.map { it.onDates(TimeZone.currentSystemDefault()) } },
        // While the month lists what is coming, no day is picked.
        showsSelection = ui.view != ScheduleView.Month || ui.upcoming == null,
    )
}
