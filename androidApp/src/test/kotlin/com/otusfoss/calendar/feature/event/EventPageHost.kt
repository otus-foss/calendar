package com.otusfoss.calendar.feature.event

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.otusfoss.calendar.core.events.domain.EventDetails
import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.core.events.domain.OccurrenceKey
import com.otusfoss.calendar.core.events.presentation.EventActions
import com.otusfoss.calendar.core.events.presentation.EventDeletion
import com.otusfoss.calendar.core.events.presentation.components.EventDeletionSheets
import com.otusfoss.calendar.core.sync.presentation.ChangeToasts
import com.otusfoss.calendar.feature.event.presentation.EventScreenActions
import com.otusfoss.calendar.feature.event.presentation.EventState
import com.otusfoss.calendar.feature.event.presentation.screens.EventScreen
import com.otusfoss.calendar.sample.FakeCalendarRepository
import com.otusfoss.calendar.sample.FakeEventRepository
import com.otusfoss.core.designsystem.shared.feedback.components.ToastHost
import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import com.otusfoss.core.designsystem.shared.pages.components.BottomClearance
import com.otusfoss.core.designsystem.shared.pages.components.LocalBottomClearance
import com.otusfoss.core.designsystem.shared.pages.elements.PageSurface
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher

/** The page of [event] over fakes, connected as `app` connects it. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class EventPageHost(
    event: Occurrence,
    others: List<Occurrence> = emptyList(),
    details: EventDetails? = null,
    val calendars: FakeCalendarRepository = FakeCalendarRepository(),
    /** The bar `app` puts on someone else's event. */
    private val answerBar: (@Composable EventPageHost.() -> Unit)? = null,
) {
    val key: OccurrenceKey = event.key
    val events = FakeEventRepository(listOf(event) + others, listOfNotNull(details).associateBy { event.key })
    val work = TestScope(UnconfinedTestDispatcher())
    val toasts = ToastState()
    val changes = ChangeToasts(toasts, work, MutableStateFlow(true))
    private val deletion = EventDeletion(events, changes)
    val opened = mutableListOf<Occurrence>()
    val asked = mutableListOf<String>()
    var left = 0
    lateinit var state: EventState

    @Composable
    fun Page() {
        state = remember { EventState(key, events, calendars, work, changes) }
        val actions =
            EventScreenActions(
                back = { left++ },
                edit = { asked += "edit" },
                invite = { asked += "invite" },
                delete = { deletion.delete(it) { left++ } },
                open = { opened += it },
                held = EventActions({}, {}, { deletion.delete(it) }, { _, _ -> })::of,
            )
        CompositionLocalProvider(LocalBottomClearance provides remember { BottomClearance() }) {
            PageSurface {
                Box(Modifier.fillMaxSize()) {
                    EventScreen(state, actions, answerBar?.let { bar -> { bar() } })
                    EventDeletionSheets(deletion)
                    ToastHost(toasts, Modifier.align(Alignment.BottomCenter))
                }
            }
        }
    }
}
