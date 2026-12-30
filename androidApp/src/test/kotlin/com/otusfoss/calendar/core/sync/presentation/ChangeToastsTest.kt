package com.otusfoss.calendar.core.sync.presentation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import com.otusfoss.calendar.MainActivity
import com.otusfoss.calendar.core.people.domain.Answer
import com.otusfoss.calendar.core.showInTheme
import com.otusfoss.calendar.core.sync.domain.ChangeResult
import com.otusfoss.calendar.core.sync.domain.HeldChange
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
class ChangeToastsTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val work = TestScope(UnconfinedTestDispatcher())
    private val shown = MutableStateFlow(true)
    private val changes = ChangeToasts(ToastState(), work, shown)
    private val first = CountingChange()
    private val second = CountingChange()

    @Before
    fun host() {
        compose.showInTheme {
            Box(Modifier.fillMaxSize()) { ToastHost(changes.toasts, Modifier.align(Alignment.BottomCenter)) }
        }
        // Toasts count their time in frames, which only pass when a test says so.
        compose.mainClock.autoAdvance = false
    }

    @After
    fun stop() = work.cancel()

    private fun delete(change: HeldChange) {
        changes.deleted { change }
        pass(ARRIVAL)
    }

    private fun pass(millis: Long) {
        // What the test wrote has to reach the composition before the clock moves.
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(millis)
        compose.waitForIdle()
    }

    private fun away(millis: Long) {
        shown.value = false
        work.testScheduler.advanceTimeBy(millis)
        work.testScheduler.runCurrent()
    }

    private fun undo() = compose.onNode(hasText("Undo") and hasClickAction()).performClick()

    private fun assertSettled(
        change: CountingChange,
        sent: Int,
        undone: Int,
    ) = assertEquals("sent to undone", sent to undone, change.sends to change.undos)

    @Test
    fun aDeletionGoesOnceWhenItsToastRunsOut() {
        delete(first)

        compose.onNodeWithText("Event deleted").assertIsDisplayed()
        assertSettled(first, sent = 0, undone = 0)
        pass(TOAST_GONE)
        pass(TOAST_GONE)

        compose.onNodeWithText("Event deleted").assertDoesNotExist()
        assertSettled(first, sent = 1, undone = 0)
    }

    @Test
    fun swipingTheToastAwaySendsOnce() {
        delete(first)
        compose.onNodeWithText("Event deleted").performTouchInput { swipeRight() }
        pass(TOAST_GONE)

        assertSettled(first, sent = 1, undone = 0)
    }

    @Test
    fun undoTakesTheDeletionBackAndNothingIsSent() {
        delete(first)
        undo()
        pass(TOAST_GONE)

        assertSettled(first, sent = 0, undone = 1)
    }

    @Test
    fun deletionsCountUpInOneToastWhoseUndoTakesAllBack() {
        delete(first)
        delete(second)

        compose.onNodeWithText("2 events deleted").assertIsDisplayed()
        compose.onNodeWithText("Event deleted").assertDoesNotExist()
        undo()
        pass(TOAST_GONE)

        assertSettled(first, sent = 0, undone = 1)
        assertSettled(second, sent = 0, undone = 1)
    }

    @Test
    fun countedDeletionsEachGoOnce() {
        delete(first)
        delete(second)
        pass(TOAST_GONE)

        assertSettled(first, sent = 1, undone = 0)
        assertSettled(second, sent = 1, undone = 0)
    }

    @Test
    fun aToastPushedBackStillSendsItsChangeOnce() {
        delete(first)
        changes.answered(Answer.Accepted) { second }
        pass(ARRIVAL)

        compose.onNodeWithText("Invitation accepted").assertIsDisplayed()
        pass(TOAST_GONE)
        pass(TOAST_GONE)

        assertSettled(first, sent = 1, undone = 0)
        assertSettled(second, sent = 1, undone = 0)
    }

    @Test
    fun undoOfTheFrontToastLeavesTheOneBehindToGo() {
        delete(first)
        changes.answered(Answer.Declined) { second }
        pass(ARRIVAL)
        compose.onAllNodes(hasText("Undo") and hasClickAction()).onLast().performClick()
        pass(TOAST_GONE)
        pass(TOAST_GONE)

        assertSettled(first, sent = 1, undone = 0)
        assertSettled(second, sent = 0, undone = 1)
    }

    @Test
    fun offScreenAHeldChangeGoesOnceAfterTheUndoWindow() {
        delete(first)
        away(WINDOW - 1)
        assertSettled(first, sent = 0, undone = 0)

        away(1)
        assertSettled(first, sent = 1, undone = 0)

        shown.value = true
        pass(TOAST_GONE)

        compose.onNodeWithText("Event deleted").assertDoesNotExist()
        assertSettled(first, sent = 1, undone = 0)
    }

    @Test
    fun aChangeHeldOffScreenGoesToo() {
        away(WINDOW)
        delete(first)
        away(WINDOW)

        assertSettled(first, sent = 1, undone = 0)
    }

    @Test
    fun offScreenAChangeWhoseToastIsOnItsWayOutGoesToo() {
        delete(first)
        // The toast's time is up, but no further frame runs its close.
        compose.mainClock.advanceTimeUntil(TOAST_GONE) { changes.toasts.messages.isEmpty() }
        assertSettled(first, sent = 0, undone = 0)
        changes.deleted { second }
        away(WINDOW)

        assertSettled(first, sent = 1, undone = 0)
        assertSettled(second, sent = 1, undone = 0)
    }

    @Test
    fun aShortTimeAwayKeepsUndo() {
        delete(first)
        away(WINDOW / 2)
        shown.value = true
        work.testScheduler.advanceTimeBy(WINDOW)
        work.testScheduler.runCurrent()

        assertSettled(first, sent = 0, undone = 0)
        undo()
        assertSettled(first, sent = 0, undone = 1)
    }

    @Test
    fun undoOnAToastWhoseChangeAlreadyWentDoesNothing() {
        delete(first)
        away(WINDOW)
        shown.value = true
        // No frame has passed, so the toast still shows while it is on its way out.
        undo()
        pass(TOAST_GONE)

        assertSettled(first, sent = 1, undone = 0)
    }

    @Test
    fun aRefusedChangeIsNamed() {
        changes.submit(Refusal.SaveEvent) { ChangeResult.Refused }
        pass(ARRIVAL)

        compose.onNodeWithText("Couldn't save the event").assertIsDisplayed()
    }

    @Test
    fun aChangeThatIsSavedOrWaitsSaysNothing() {
        changes.submit(Refusal.SaveEvent) { ChangeResult.Saved }
        changes.submit(Refusal.SaveEvent) { ChangeResult.Waiting }
        pass(ARRIVAL)

        assertEquals(emptyList<String>(), changes.toasts.messages.map { it.text })
    }

    @Test
    fun aRefusedDeletionIsNamedOnceItWasSent() {
        delete(CountingChange(ChangeResult.Refused))
        // Just past the Undo window: the refusal has its own few seconds on screen.
        pass(WINDOW)
        pass(ARRIVAL)

        compose.onNodeWithText("Couldn't delete the event").assertIsDisplayed()
    }

    private companion object {
        /** Long enough for a toast to arrive. */
        const val ARRIVAL = 500L

        /** Longer than any toast stays. */
        const val TOAST_GONE = 20_000L
        const val WINDOW = 6_000L
    }
}

/** A held change that counts how often it was sent and taken back. */
private class CountingChange(
    private val result: ChangeResult = ChangeResult.Saved,
) : HeldChange {
    var sends = 0
        private set
    var undos = 0
        private set

    override suspend fun undo() {
        undos++
    }

    override suspend fun send(): ChangeResult {
        sends++
        return result
    }
}
