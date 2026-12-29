package com.otusfoss.calendar.feature.schedule.presentation.components

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animate
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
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
import com.otusfoss.core.designsystem.shared.pages.elements.isShortWindow
import com.otusfoss.core.designsystem.theme.motion.motionTween
import com.otusfoss.core.designsystem.theme.tokens.calendar.DateRoomTokens
import com.otusfoss.core.designsystem.theme.tokens.layout.PageTokens
import com.otusfoss.core.settings.presentation.components.LocalDateFormatter
import kotlinx.datetime.LocalDate
import kotlinx.datetime.YearMonth

/**
 * What is coming under the panel's month, or the tapped day's events. In a short window the month
 * is a card that scrolls with them, since it would leave them no room.
 */
@Composable
internal fun MonthView(
    ui: ScheduleUi,
    controls: ScheduleControls,
    actions: ScheduleActions,
    dates: CalendarDates,
    padding: PaddingValues,
) {
    val listed = listedDays(ui)
    val card = isShortWindow()
    // Rows sliding after a card that changes height would lag behind it, over their own heading.
    val slide = motionTween<IntOffset>().takeIf { !card || cardStands(ui.month) }
    val list = rememberLazyListState()
    // A list keeps its first row in place, so at its top a card joining it would be out of sight above.
    remember(card) { list.apply { if (!canScrollBackward && layoutInfo.totalItemsCount > 0) requestScrollToItem(0) } }
    LazyColumn(
        Modifier.fillMaxSize().monthSwipe(controls::page),
        state = list,
        contentPadding = PaddingValues(bottom = padding.calculateBottomPadding()),
    ) {
        if (card) {
            item(key = "month") {
                val month = Modifier.padding(top = PageTokens.pageInset)
                MonthCard(ui.month, dates, onSelect = controls::pickInMonth, onShow = controls::show, month)
            }
        }
        listed.forEach { (day, title, events) ->
            item(key = "day $day") { UnderMonth(slide) { PageHeading(title) } }
            if (events?.isEmpty() == true) {
                item(key = "empty") { UnderMonth(slide) { PageNote("No events") } }
            }
            items(events.orEmpty(), key = { "$day ${it.blockId}" }) { event ->
                UnderMonth(slide) { ScheduleRow(event, day, ui, actions) }
            }
        }
    }
}

/** A day under the month with its [title]; its [events] are null until they are read. */
private data class ListedDay(
    val day: LocalDate,
    val title: String,
    val events: List<Occurrence>?,
)

/** The tapped day, or today and tomorrow as far as something is coming; today alone when nothing is. */
@Composable
private fun listedDays(ui: ScheduleUi): List<ListedDay> {
    val formatter = LocalDateFormatter.current
    val upcoming = ui.upcoming
    return when {
        upcoming == null -> {
            listOf(ListedDay(ui.selected, formatter.formatLongDay(ui.selected), ui.days.on(ui.selected)))
        }

        // Until today is loaded, nothing says that nothing is coming.
        upcoming.isEmpty() -> {
            listOf(ListedDay(ui.today, "Today", ui.days.on(ui.today)?.let { emptyList() }))
        }

        else -> {
            upcoming.map { (day, events) ->
                ListedDay(day, if (day == ui.today) "Today" else "Tomorrow", events)
            }
        }
    }
}

/** Something in the list under the month. It fades as it comes and goes, and moves by [slide]. */
@Composable
private fun LazyItemScope.UnderMonth(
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

/** A sideways swipe under the month turns it, as one on the month does. */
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
            // The month's own rule, so a swipe taken back turns nothing here either.
            val turned = pageTurn(dragged * forward, velocity * forward, width.toFloat(), fling)
            if (turned != 0) page(turned)
        },
    )
}
