package com.otusfoss.calendar.feature.schedule.presentation.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.core.events.presentation.shownTitle
import com.otusfoss.calendar.feature.schedule.presentation.ScheduleUi
import com.otusfoss.core.dateformat.paddedClockTime
import com.otusfoss.core.designsystem.calendar.events.components.EventRow
import com.otusfoss.core.designsystem.shared.overlays.components.HoldMenu
import com.otusfoss.core.designsystem.shared.rows.components.EntryNeighbors
import com.otusfoss.core.designsystem.theme.colors.FolderColor
import com.otusfoss.core.designsystem.theme.tokens.layout.PageTokens
import com.otusfoss.core.designsystem.theme.typography.TypeScale
import kotlinx.datetime.LocalDate

/** The day or days the page shows, named over its events. */
@Composable
internal fun DayHeading(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text,
        modifier
            .fillMaxWidth()
            .padding(horizontal = PageTokens.textInset)
            .padding(top = PageTokens.contentInset + PageTokens.rowGap, bottom = PageTokens.rowGap)
            .semantics { heading() },
        fontSize = TypeScale.title,
        lineHeight = TypeScale.titleLineHeight,
        fontWeight = FontWeight.SemiBold,
    )
}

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
    val (start, end) = event.timesOn(day)
    HoldMenu(actions.eventActions(event), modifier) { onHold ->
        EventRow(
            title = event.shownTitle,
            start = start,
            end = end,
            calendar = ui.calendarNames[event.calendar].orEmpty(),
            color = FolderColor.nearest(event.color),
            onClick = { actions.open(event) },
            place = event.place?.takeIf { it.isNotBlank() },
            proposed = event.awaitsAnswer,
            neighbors = neighbors,
            onLongClick = onHold,
        )
    }
}

/** The time column on [day]: the start and end, or "All day" when the event takes the whole day. */
private fun Occurrence.timesOn(day: LocalDate): Pair<String, String?> {
    val wholeDay = time.allDay || (day > time.start.date && day < time.lastDay)
    return if (wholeDay) {
        "All day" to null
    } else {
        paddedClockTime(time.start.time) to paddedClockTime(time.end.time)
    }
}
