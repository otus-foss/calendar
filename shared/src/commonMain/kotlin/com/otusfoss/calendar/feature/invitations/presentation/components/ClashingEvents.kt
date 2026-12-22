package com.otusfoss.calendar.feature.invitations.presentation.components

import androidx.compose.runtime.Composable
import com.otusfoss.calendar.core.calendars.domain.CalendarAccount
import com.otusfoss.calendar.core.calendars.domain.find
import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.core.events.presentation.shownTitle
import com.otusfoss.core.dateformat.paddedClockTime
import com.otusfoss.core.designsystem.calendar.events.components.EventGroup
import com.otusfoss.core.designsystem.calendar.events.components.EventRow
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.overlays.components.HoldMenu
import com.otusfoss.core.designsystem.shared.pages.components.PageSection
import com.otusfoss.core.designsystem.theme.colors.FolderColor

/** The user's other events at the time of the invitation, under their own heading. Nothing when free. */
@Composable
internal fun ClashingEvents(
    events: List<Occurrence>,
    accounts: List<CalendarAccount>,
    onOpen: (Occurrence) -> Unit,
    actions: (Occurrence) -> List<UiAction>,
) {
    if (events.isEmpty()) return
    PageSection("Also at this time") {
        EventGroup(events) { event, neighbors ->
            val calendar = accounts.find(event.calendar)
            val time = event.time
            HoldMenu(actions(event)) { onHold ->
                EventRow(
                    title = event.shownTitle,
                    start = if (time.allDay) "All day" else paddedClockTime(time.start.time),
                    calendar = calendar?.name.orEmpty(),
                    color = FolderColor.nearest(event.color ?: calendar?.color),
                    onClick = { onOpen(event) },
                    end = if (time.allDay) null else paddedClockTime(time.end.time),
                    place = event.place,
                    proposed = event.awaitsAnswer,
                    neighbors = neighbors,
                    onLongClick = onHold,
                )
            }
        }
    }
}
