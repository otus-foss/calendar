package com.otusfoss.calendar.feature.schedule.presentation.components

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animate
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.feature.schedule.presentation.ScheduleControls
import com.otusfoss.calendar.feature.schedule.presentation.ScheduleUi
import com.otusfoss.core.dateformat.formatLongDay
import com.otusfoss.core.designsystem.calendar.month.components.MonthCard
import com.otusfoss.core.designsystem.calendar.month.components.pageTurn
import com.otusfoss.core.designsystem.calendar.month.elements.CalendarDates
import com.otusfoss.core.designsystem.shared.pages.components.PageNote
import com.otusfoss.core.designsystem.shared.pages.components.pageSideInset
import com.otusfoss.core.designsystem.shared.pages.elements.PageHeading
import com.otusfoss.core.designsystem.shared.rows.components.entryNeighbors
import com.otusfoss.core.designsystem.theme.colors.OtusColors
import com.otusfoss.core.designsystem.theme.motion.motionTween
import com.otusfoss.core.designsystem.theme.tokens.calendar.DateRoomTokens
import com.otusfoss.core.designsystem.theme.tokens.layout.PageTokens
import com.otusfoss.core.designsystem.theme.tokens.rows.EntryTokens
import com.otusfoss.core.settings.presentation.components.LocalDateFormatter
import kotlinx.datetime.LocalDate
import kotlinx.datetime.YearMonth

/** The month in a card, and under it what is coming, or the tapped day's events. */
@Composable
internal fun MonthView(
    ui: ScheduleUi,
    controls: ScheduleControls,
    actions: ScheduleActions,
    dates: CalendarDates,
    padding: PaddingValues,
) {
    val selectedDay = LocalDateFormatter.current.formatLongDay(ui.selected)
    // Rows sliding after a card that changes height would lag behind it, over their own heading.
    val slide = motionTween<IntOffset>().takeIf { cardStands(ui.month) }
    LazyColumn(
        Modifier.fillMaxSize().monthSwipe(controls::page),
        contentPadding =
            PaddingValues(top = PageTokens.pageInset, bottom = padding.calculateBottomPadding()),
        verticalArrangement = Arrangement.spacedBy(EntryTokens.gap),
    ) {
        item(key = "month") { MonthCard(ui.month, dates, onSelect = controls::pickInMonth, onShow = controls::show) }
        val upcoming = ui.upcoming
        if (upcoming == null) {
            item(key = "heading") { UnderCard(slide) { PageHeading(selectedDay) } }
            val events = ui.days.on(ui.selected)
            if (events?.isEmpty() == true) {
                item(key = "empty") { UnderCard(slide) { PageNote("No events") } }
            }
            rows(ui.selected, events.orEmpty(), ui, actions, slide)
        } else {
            item(key = "heading") { UnderCard(slide) { PageHeading("Upcoming") } }
            // Until today is loaded, nothing says that nothing is coming.
            if (upcoming.isEmpty() && ui.days.on(ui.today) != null) {
                item(key = "empty") { UnderCard(slide) { PageNote("No events") } }
            }
            upcoming.forEachIndexed { index, (day, events) ->
                item(key = "day $day") {
                    UnderCard(slide) { DayCaption(if (day == ui.today) "Today" else "Tomorrow", first = index == 0) }
                }
                rows(day, events, ui, actions, slide)
            }
        }
    }
}

private fun LazyListScope.rows(
    day: LocalDate,
    events: List<Occurrence>,
    ui: ScheduleUi,
    actions: ScheduleActions,
    slide: FiniteAnimationSpec<IntOffset>?,
) {
    itemsIndexed(events, key = { _, event -> "$day ${event.blockId}" }) { index, event ->
        UnderCard(slide) { ScheduleRow(event, day, ui, actions, entryNeighbors(index, events.size)) }
    }
}

/** Something in the list under the card. It fades as it comes and goes, and moves by [slide]. */
@Composable
private fun LazyItemScope.UnderCard(
    slide: FiniteAnimationSpec<IntOffset>?,
    content: @Composable () -> Unit,
) {
    Box(Modifier.animateItem(motionTween(), slide, motionTween()).pageSideInset()) { content() }
}

/** Whether the card is done changing its height, which it starts to when [month] has more or fewer weeks. */
@Composable
private fun cardStands(month: YearMonth): Boolean {
    val turn = motionTween<Float>()
    var standing by remember { mutableStateOf(month) }
    LaunchedEffect(month) {
        animate(0f, 1f, animationSpec = turn) { _, _ -> }
        standing = month
    }
    return standing == month
}

/** Names the day of the rows under it. */
@Composable
private fun DayCaption(
    text: String,
    first: Boolean,
) {
    Text(
        text,
        Modifier
            .fillMaxWidth()
            .padding(horizontal = PageTokens.textInset)
            // The first one belongs to the heading over it; a later one stands off the rows before it.
            .padding(top = if (first) 0.dp else PageTokens.textInset, bottom = PageTokens.rowGap)
            .semantics { heading() },
        color = OtusColors.text2,
        fontSize = PageTokens.captionSize,
    )
}

/** A sideways swipe under the card turns the month, as one on the card does. */
@Composable
private fun Modifier.monthSwipe(onPage: (Int) -> Unit): Modifier {
    val page by rememberUpdatedState(onPage)
    var dragged by remember { mutableFloatStateOf(0f) }
    var width by remember { mutableIntStateOf(0) }
    val fling = with(LocalDensity.current) { DateRoomTokens.pageFling.toPx() }
    val forward = if (LocalLayoutDirection.current == LayoutDirection.Rtl) 1f else -1f
    return onSizeChanged { width = it.width }.draggable(
        rememberDraggableState { dragged += it },
        Orientation.Horizontal,
        onDragStarted = { dragged = 0f },
        onDragStopped = { velocity ->
            // The card's own rule, so a swipe taken back turns nothing here either.
            val turned = pageTurn(dragged * forward, velocity * forward, width.toFloat(), fling)
            if (turned != 0) page(turned)
        },
    )
}
