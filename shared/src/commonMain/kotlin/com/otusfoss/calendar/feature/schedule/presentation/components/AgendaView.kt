package com.otusfoss.calendar.feature.schedule.presentation.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.feature.schedule.presentation.ScheduleControls
import com.otusfoss.calendar.feature.schedule.presentation.ScheduleUi
import com.otusfoss.core.dateformat.formatLongDay
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_event
import com.otusfoss.core.designsystem.shared.feedback.components.EmptyState
import com.otusfoss.core.designsystem.shared.pages.components.pageSideInset
import com.otusfoss.core.designsystem.shared.pages.elements.PageHeading
import com.otusfoss.core.designsystem.theme.motion.motionTween
import com.otusfoss.core.settings.presentation.components.LocalDateFormatter
import kotlinx.datetime.LocalDate

/** The selected day's events as rows, whole days first; a sideways swipe moves by a day. */
@Composable
internal fun AgendaView(
    ui: ScheduleUi,
    controls: ScheduleControls,
    actions: ScheduleActions,
    padding: PaddingValues,
) {
    DayPager(ui.selected, step = 1, onTurn = controls::select) { day ->
        AgendaDay(day, ui.days.on(day), ui, actions, padding)
    }
}

@Composable
private fun AgendaDay(
    day: LocalDate,
    events: List<Occurrence>?,
    ui: ScheduleUi,
    actions: ScheduleActions,
    padding: PaddingValues,
) {
    val heading = LocalDateFormatter.current.formatLongDay(day)
    val empty = events?.isEmpty() == true
    LazyColumn(
        Modifier.fillMaxSize().pageSideInset(),
        // The empty state centers on the whole page, also the part behind the bar.
        contentPadding = if (empty) PaddingValues() else padding,
    ) {
        if (empty) {
            // In the list, so a pull anywhere on the page syncs.
            item(key = "empty") { EmptyDay(heading, Modifier.fillParentMaxSize()) }
            return@LazyColumn
        }
        item(key = "heading") { PageHeading(heading) }
        items(events.orEmpty(), key = { it.blockId }) { event ->
            val motion = Modifier.animateItem(motionTween(), motionTween(), motionTween())
            ScheduleRow(event, day, ui, actions, motion)
        }
    }
}

@Composable
private fun EmptyDay(
    heading: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        PageHeading(heading)
        Box(Modifier.weight(1f)) {
            EmptyState("No events", description = null, icon = Res.drawable.symbol_event)
        }
    }
}
