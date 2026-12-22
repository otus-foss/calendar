package com.otusfoss.calendar.feature.schedule.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.core.events.presentation.components.OccurrenceRow
import com.otusfoss.calendar.feature.schedule.presentation.ScheduleUi
import com.otusfoss.core.designsystem.shared.rows.components.EntryNeighbors
import kotlinx.datetime.LocalDate

/** One event of [day] as a row that opens it, and offers its actions when held. */
@Composable
internal fun ScheduleRow(
    event: Occurrence,
    day: LocalDate,
    ui: ScheduleUi,
    actions: ScheduleActions,
    neighbors: EntryNeighbors,
    modifier: Modifier = Modifier,
) {
    OccurrenceRow(
        event,
        calendar = ui.calendarNames[event.calendar].orEmpty(),
        actions = actions.eventActions(event),
        onOpen = { actions.open(event) },
        neighbors = neighbors,
        modifier = modifier,
        day = day,
    )
}
