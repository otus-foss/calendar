package com.otusfoss.calendar.core.events.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.core.events.presentation.shownTitle
import com.otusfoss.core.dateformat.paddedClockTime
import com.otusfoss.core.designsystem.calendar.events.components.EventRow
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.overlays.components.HoldMenu
import com.otusfoss.core.designsystem.shared.rows.components.EntryNeighbors
import com.otusfoss.core.designsystem.theme.colors.FolderColor
import kotlinx.datetime.LocalDate

/**
 * An event as a row that opens it, and offers its [actions] when held. [calendar] is the name of its
 * calendar, which the color alone would not say. In a list of one [day] an event that takes all of
 * that day says so in place of its times.
 */
@Composable
internal fun OccurrenceRow(
    event: Occurrence,
    calendar: String,
    actions: List<UiAction>,
    onOpen: () -> Unit,
    neighbors: EntryNeighbors,
    modifier: Modifier = Modifier,
    day: LocalDate = event.time.start.date,
) {
    val wholeDay = event.takesAllOf(day)
    HoldMenu(actions, modifier) { onHold ->
        EventRow(
            title = event.shownTitle,
            start = if (wholeDay) "All day" else paddedClockTime(event.time.start.time),
            end = if (wholeDay) null else paddedClockTime(event.time.end.time),
            calendar = calendar,
            color = FolderColor.nearest(event.color),
            onClick = onOpen,
            place = event.place?.takeIf { it.isNotBlank() },
            proposed = event.awaitsAnswer,
            neighbors = neighbors,
            onLongClick = onHold,
        )
    }
}

private fun Occurrence.takesAllOf(day: LocalDate): Boolean =
    time.allDay || (day > time.start.date && day < time.lastDay)
