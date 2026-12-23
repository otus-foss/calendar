package com.otusfoss.calendar.core.events.presentation.components

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import com.otusfoss.calendar.core.calendars.domain.UserCalendar
import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.core.designsystem.calendar.events.components.EventGroup
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.pages.elements.PageHeading
import kotlinx.datetime.LocalDate

/** The user's other [events] at the time of the one a page shows, which starts on [from]; nothing without any. */
@Composable
internal fun AlsoAtThisTime(
    events: List<Occurrence>,
    from: LocalDate,
    calendarOf: (Occurrence) -> UserCalendar?,
    onOpen: (Occurrence) -> Unit,
    actions: (Occurrence) -> List<UiAction>,
) {
    if (events.isEmpty()) return
    Column {
        PageHeading("Also at this time")
        EventGroup(events) { event, neighbors ->
            val day = maxOf(from, event.time.start.date)
            OccurrenceRow(event, day, calendarOf(event)?.name.orEmpty(), actions(event), { onOpen(event) }, neighbors)
        }
    }
}
