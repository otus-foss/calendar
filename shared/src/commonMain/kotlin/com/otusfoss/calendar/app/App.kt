package com.otusfoss.calendar.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.otusfoss.calendar.app.pages.AppSidebar
import com.otusfoss.calendar.app.pages.RefusedFormPage
import com.otusfoss.calendar.core.events.data.EventMoves
import com.otusfoss.calendar.core.events.domain.OccurrenceKey
import com.otusfoss.calendar.core.events.presentation.components.EventAnswerSheet
import com.otusfoss.calendar.core.events.presentation.components.EventDeletionSheets
import com.otusfoss.core.designsystem.shared.feedback.components.ToastHost
import com.otusfoss.core.designsystem.shared.pages.components.BottomClearance
import com.otusfoss.core.designsystem.shared.pages.components.LocalBottomClearance
import com.otusfoss.core.designsystem.shared.pages.components.SlidingPages
import com.otusfoss.core.designsystem.shared.pages.components.ignoreSecondTap
import com.otusfoss.core.designsystem.shared.sidebar.components.SidebarSwipeArea
import com.otusfoss.core.designsystem.shared.sidebar.components.rememberSidebarState
import com.otusfoss.core.designsystem.theme.OtusTheme
import com.otusfoss.core.designsystem.theme.motion.LocalMotionScale
import com.otusfoss.core.settings.presentation.components.LocalDateFormatter
import com.otusfoss.core.settings.presentation.components.rememberDateFormatter
import com.otusfoss.core.storage.inMemoryChoice
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.seconds

/** Calendar: the first run, or the pages with the sidebar over them. */
@Composable
fun App(
    settings: SharedSettings = remember { SharedSettings() },
    services: CalendarServices = remember { CalendarServices() },
    firstRun: FirstRun = remember { FirstRun(inMemoryChoice()) },
) {
    var page by rememberSaveable(stateSaver = CalendarPageSaver) {
        mutableStateOf<CalendarPage>(CalendarPage.Schedule)
    }
    SaveMoves(services.moves)
    val scope = rememberCoroutineScope()
    val states = rememberCalendarStates(services, scope)
    val sidebar = rememberSidebarState()
    // Each page keeps its own saved state, such as a scroll position, while another page is shown.
    val pages = rememberSaveableStateHolder()
    val navigation =
        remember(pages, sidebar, services) {
            CalendarNavigation(
                show = { page = it },
                forget = { pages.removeState(it.toString()) },
                picked = services.events::picked,
                openSidebar = { scope.launch { sidebar.open() } },
            )
        }
    val context = remember(states, settings, navigation) { PageContext(states, settings, navigation) }
    OpenRequests(services.requests) { key ->
        // A question about the event that was on screen must not stay over the one asked for.
        if (key != page.occurrence) {
            states.deletion.dismiss()
            states.answering.dismiss()
        }
        navigation.go(page.withEvent(key))
        sidebar.close()
    }
    SyncOnScreen(services)
    // Outlives the screen, as a removal the user starts does.
    LaunchedEffect(services) { services.work.launch { services.accounts.finishRemovals() } }
    val onboarding = rememberOnboarding(services, firstRun)
    AppTheme(settings) {
        Box(Modifier.fillMaxSize()) {
            if (onboarding == true) {
                // Another account is added where accounts live, not by running the setup again.
                OnboardingPage(states, settings, firstRun) { page = CalendarPage.Accounts }
            } else if (onboarding == false) {
                RefusedFormPage.Reopen(page) { page = it }
                SidebarSwipeArea(sidebar, enabled = page is CalendarPage.Destination) {
                    SlidingPages(page, depth = CalendarPage::depth, Modifier.ignoreSecondTap(page)) { shown ->
                        pages.SaveableStateProvider(shown.toString()) {
                            CalendarPageContent(shown, context)
                        }
                    }
                }
                EventDeletionSheets(states.deletion)
                EventAnswerSheet(states.answering)
                CalendarImports(states)
                ToastHost(states.toasts, Modifier.align(Alignment.BottomCenter))
                AppSidebar(sidebar, page.destination, context)
            }
        }
    }
}

/** Saves [moves] with the open pages, whose keys lead to their events only with them. */
@Composable
private fun SaveMoves(moves: EventMoves) {
    val saver = listSaver<EventMoves, String>(save = { it.saved() }, restore = { moves.apply { restore(it) } })
    rememberSaveable(saver = saver) { moves }
}

/** The theme, font, motion speed, date format, and bottom clearance every page reads. */
@Composable
private fun AppTheme(
    settings: SharedSettings,
    content: @Composable () -> Unit,
) {
    val dateFormatter = rememberDateFormatter(settings.dateFormat)
    OtusTheme(settings.theme.palette, settings.font.font) {
        CompositionLocalProvider(
            LocalMotionScale provides settings.animation.speed.scale,
            LocalDateFormatter provides dateFormatter,
            LocalBottomClearance provides remember { BottomClearance() },
            content = content,
        )
    }
}

/**
 * Fetches what changed elsewhere when the app comes on screen, and every [SYNC_INTERVAL] while it stays.
 * A lost connection that is back shows by then too. A sync that runs as the app leaves still ends.
 */
@Composable
private fun SyncOnScreen(services: CalendarServices) {
    LaunchedEffect(services) {
        checkWhileShown(services.visibility.shown, SYNC_INTERVAL) {
            services.work.launch { services.sync.refresh() }.join()
        }
    }
}

/** As often as Mail on screen asks its server. */
private val SYNC_INTERVAL = 30.seconds

/** Opens with [openEvent] what the platform asked for, such as the event of a tapped reminder. */
@Composable
private fun OpenRequests(
    requests: CalendarRequests,
    openEvent: suspend (OccurrenceKey) -> Unit,
) {
    LaunchedEffect(requests.event) {
        val key = requests.event ?: return@LaunchedEffect
        openEvent(key)
        requests.opened()
    }
}
