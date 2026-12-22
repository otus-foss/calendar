package com.otusfoss.calendar.core.events.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.core.events.presentation.rowTimes
import com.otusfoss.calendar.core.events.presentation.shownTitle
import com.otusfoss.core.designsystem.calendar.events.components.EventRow
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.overlays.components.HoldMenu
import com.otusfoss.core.designsystem.shared.rows.components.EntryNeighbors
import com.otusfoss.core.designsystem.theme.colors.FolderColor
import kotlinx.datetime.LocalDate

/**
 * An event as a row that opens it, and offers its [actions] when held. [calendar] is the name of its
 * calendar, which the color alone would not say. Its times are those it takes of [day], the day the
 * row stands under.
 */
@Composable
internal fun OccurrenceRow(
    event: Occurrence,
    day: LocalDate,
    calendar: String,
    actions: List<UiAction>,
    onOpen: () -> Unit,
    neighbors: EntryNeighbors,
    modifier: Modifier = Modifier,
) {
    val times = event.time.rowTimes(day)
    HoldMenu(actions, modifier) { onHold ->
        EventRow(
            title = event.shownTitle,
            start = times.start,
            end = times.end,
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
