package com.otusfoss.calendar.feature.schedule.presentation.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.otusfoss.calendar.core.settings.domain.ScheduleView
import com.otusfoss.calendar.core.sync.domain.SyncProblem
import com.otusfoss.calendar.core.sync.presentation.announced
import com.otusfoss.calendar.core.sync.presentation.notice
import com.otusfoss.calendar.feature.schedule.presentation.ScheduleControls
import com.otusfoss.calendar.feature.schedule.presentation.ScheduleLoad
import com.otusfoss.calendar.feature.schedule.presentation.ScheduleUi
import com.otusfoss.core.designsystem.calendar.month.elements.CalendarDates
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_calendar_month
import com.otusfoss.core.designsystem.shared.feedback.components.EmptyState
import com.otusfoss.core.designsystem.shared.feedback.components.PullToRefresh
import com.otusfoss.core.designsystem.shared.pages.components.PageNote
import com.otusfoss.core.designsystem.shared.pages.components.pageSideInset
import com.otusfoss.core.designsystem.shared.rows.components.Collapsible
import com.otusfoss.core.designsystem.theme.motion.motionTween
import com.otusfoss.core.designsystem.theme.tokens.layout.PageTokens

/** The page under the panel: the view, or how far the events are. */
@Composable
internal fun ScheduleBody(
    ui: ScheduleUi,
    controls: ScheduleControls,
    actions: ScheduleActions,
    dates: CalendarDates,
    padding: PaddingValues,
) {
    when (ui.load) {
        ScheduleLoad.Reading -> {
            Box(Modifier.fillMaxSize())
        }

        ScheduleLoad.NoAccount -> {
            EmptyState(
                "No events",
                "Connect an account in Settings to see your events.",
                Res.drawable.symbol_calendar_month,
            )
        }

        ScheduleLoad.Syncing -> {
            EmptyState("Loading events", "Fetching events from your accounts.", Res.drawable.symbol_calendar_month)
        }

        ScheduleLoad.Failed -> {
            EmptyState(
                "Couldn't load events",
                ui.problem?.notice,
                Res.drawable.symbol_calendar_month,
                actionLabel = "Try again",
                onAction = actions.refresh,
            )
        }

        ScheduleLoad.Ready -> {
            Column(Modifier.fillMaxSize()) {
                ProblemNotice(ui.problem)
                Views(ui, controls, actions, dates, padding)
            }
        }
    }
}

/** Why what shows may be behind, which opens and closes its own room. */
@Composable
private fun ProblemNotice(problem: SyncProblem?) {
    var shown by remember { mutableStateOf(problem) }
    if (problem != null) shown = problem
    Collapsible(expanded = problem != null) {
        val place = Modifier.pageSideInset().padding(top = PageTokens.contentInset)
        Box(place.announced()) { shown?.let { PageNote(it.notice) } }
    }
}

/** The views that share a page: Day and 3 days are one grid, which keeps its scroll between them. */
private enum class ViewFamily { Agenda, Grid, Month }

private val ScheduleView.family: ViewFamily
    get() =
        when (this) {
            ScheduleView.Agenda -> ViewFamily.Agenda
            ScheduleView.Day, ScheduleView.ThreeDays -> ViewFamily.Grid
            ScheduleView.Month -> ViewFamily.Month
        }

@Composable
private fun Views(
    ui: ScheduleUi,
    controls: ScheduleControls,
    actions: ScheduleActions,
    dates: CalendarDates,
    padding: PaddingValues,
) {
    val kept = rememberSaveableStateHolder()
    val fade = motionTween<Float>()
    AnimatedContent(
        targetState = ui.view,
        transitionSpec = { fadeIn(fade) togetherWith fadeOut(fade) },
        contentKey = { it.family },
        label = "schedule view",
    ) { view ->
        kept.SaveableStateProvider(view.family.name) {
            when (view.family) {
                ViewFamily.Agenda -> Refreshable(ui, actions) { AgendaView(ui, controls, actions, padding) }
                ViewFamily.Grid -> DayView(ui, view, controls, actions, padding)
                ViewFamily.Month -> Refreshable(ui, actions) { MonthView(ui, controls, actions, dates, padding) }
            }
        }
    }
}

/** Pull down to sync. The spinner shows for a sync that was pulled, not for one in the background. */
@Composable
private fun Refreshable(
    ui: ScheduleUi,
    actions: ScheduleActions,
    content: @Composable () -> Unit,
) {
    var pulled by remember { mutableStateOf(false) }
    LaunchedEffect(ui.syncing) { if (!ui.syncing) pulled = false }
    PullToRefresh(
        refreshing = pulled && ui.syncing,
        onRefresh = {
            pulled = true
            actions.refresh()
        },
        modifier = Modifier.fillMaxSize(),
    ) { content() }
}
