package com.otusfoss.calendar.core.events.presentation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.otusfoss.calendar.MainActivity
import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.core.events.domain.SeriesScope
import com.otusfoss.calendar.core.events.presentation.components.EventDeletionSheets
import com.otusfoss.calendar.core.showInTheme
import com.otusfoss.calendar.core.sync.domain.ChangeResult
import com.otusfoss.calendar.core.sync.presentation.ChangeToasts
import com.otusfoss.calendar.sample.FakeEventRepository
import com.otusfoss.calendar.sample.SampleEvents
import com.otusfoss.calendar.screenshot
import com.otusfoss.core.designsystem.shared.feedback.components.ToastHost
import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class EventDeletionTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val single = SampleEvents.lunch
    private val series = SampleEvents.standup.copy(repeats = true)
    private val events = FakeEventRepository(listOf(single, series))
    private val work = TestScope(UnconfinedTestDispatcher())
    private val changes = ChangeToasts(ToastState(), work, MutableStateFlow(true))
    private val deletion = EventDeletion(events, changes)
    private var closed = 0

    @Before
    fun host() {
        compose.showInTheme {
            Box(Modifier.fillMaxSize()) { ToastHost(changes.toasts, Modifier.align(Alignment.BottomCenter)) }
            EventDeletionSheets(deletion)
        }
        // Toasts count their time in frames, which only pass when a test says so.
        compose.mainClock.autoAdvance = false
    }

    @After
    fun stop() = work.cancel()

    private fun delete(event: Occurrence) {
        compose.runOnIdle { deletion.delete(event) { closed++ } }
        settle()
    }

    private fun tap(label: String) {
        compose.onNode(hasText(label) and hasClickAction()).performClick()
        settle()
    }

    /** Lets a sheet or a toast arrive or leave, without a toast running out. */
    private fun settle() {
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
    }

    @Test
    fun aSingleEventGoesAtOnceWithUndo() {
        delete(single)

        assertEquals(listOf(single.key to SeriesScope.All), events.deleted)
        assertEquals(1, closed)
        compose.onNodeWithText("Event deleted").assertIsDisplayed()
        tap("Undo")
        assertEquals(listOf(single, series), events.events.value)
    }

    @Test
    fun aRepeatingEventAsksWhichGoAndOffersUndo() {
        listOf("Only this event" to SeriesScope.This, "This and future events" to SeriesScope.Following)
            .forEachIndexed { index, (label, scope) ->
                delete(series)
                assertEquals("nothing goes before the answer", index, events.deleted.size)
                tap(label)
                assertEquals(series.key to scope, events.deleted.last())
                assertEquals(index + 1, closed)
            }
        compose.onNodeWithText("2 events deleted").assertIsDisplayed()
    }

    @Test
    fun allEventsAskOnceMoreAndGoWithoutUndo() {
        delete(series)
        tap("All events")
        assertEquals(0, events.deleted.size)
        compose.onNodeWithText("Delete every “Studio standup”?").assertIsDisplayed()
        tap("Delete")

        assertEquals(listOf(series.key to SeriesScope.All), events.deleted)
        assertEquals(1, closed)
        compose.onNodeWithText("Undo").assertDoesNotExist()
    }

    @Test
    fun aRefusedDeletionOfAllIsNamed() {
        events.result = ChangeResult.Refused
        delete(series)
        tap("All events")
        tap("Delete")

        compose.onNodeWithText("Couldn't delete the event").assertIsDisplayed()
    }

    @Test
    fun turningAwayFromEitherQuestionKeepsTheEvents() {
        delete(series)
        compose.onNodeWithContentDescription("Dismiss Delete repeating event").performClick()
        settle()
        compose.onNodeWithText("Delete repeating event").assertDoesNotExist()
        delete(series)
        tap("All events")
        tap("Cancel")

        compose.onNodeWithText("Delete every “Studio standup”?").assertDoesNotExist()
        assertEquals(0 to 0, events.deleted.size to closed)
    }

    @Test
    fun deletingAllEventsPicture() {
        delete(series)
        tap("All events")
        compose.screenshot("dialog-delete-all-events")
    }
}
