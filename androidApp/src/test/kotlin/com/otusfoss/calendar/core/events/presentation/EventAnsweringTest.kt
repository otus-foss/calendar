package com.otusfoss.calendar.core.events.presentation

import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.otusfoss.calendar.MainActivity
import com.otusfoss.calendar.core.events.domain.EventAccess
import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.core.events.domain.SeriesScope
import com.otusfoss.calendar.core.events.presentation.components.EventAnswerSheet
import com.otusfoss.calendar.core.people.domain.Answer
import com.otusfoss.calendar.core.showInTheme
import com.otusfoss.calendar.core.sync.presentation.ChangeToasts
import com.otusfoss.calendar.sample.FakeInvitationRepository
import com.otusfoss.calendar.sample.SampleEvents
import com.otusfoss.calendar.screenshot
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
class EventAnsweringTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val single = SampleEvents.walkthrough.copy(access = EventAccess(edit = false, answer = true))
    private val series = single.copy(repeats = true)
    private val invitations = FakeInvitationRepository()
    private val work = TestScope(UnconfinedTestDispatcher())
    private val changes = ChangeToasts(ToastState(), work, MutableStateFlow(true))
    private val answering = EventAnswering(invitations, changes)
    private var closed = 0

    @Before
    fun host() = compose.showInTheme { EventAnswerSheet(answering) }

    @After
    fun stop() = work.cancel()

    private fun give(
        answer: Answer,
        event: Occurrence = series,
    ) {
        compose.runOnIdle { answering.answer(event, answer) { closed++ } }
        compose.waitForIdle()
    }

    private fun tap(label: String) {
        compose.onNode(hasText(label) and hasClickAction()).performClick()
        compose.waitForIdle()
    }

    @Test
    fun aSingleEventIsAnsweredAtOnce() {
        give(Answer.Accepted, single)

        assertEquals(listOf(Triple(single.key, Answer.Accepted, single.calendar)), invitations.answers)
        assertEquals(1, closed)
    }

    @Test
    fun aRepeatingEventAsksWhichOfItsEventsTheAnswerIsFor() {
        listOf("Only this event" to SeriesScope.This, "All events" to SeriesScope.All)
            .forEachIndexed { index, (label, scope) ->
                give(Answer.Declined)
                assertEquals("nothing goes before the answer", index to index, invitations.answers.size to closed)
                tap(label)
                assertEquals(scope, invitations.scopes.last())
                assertEquals(index + 1, closed)
            }
    }

    @Test
    fun anAnswerIsNeverForThisAndFutureEvents() {
        give(Answer.Maybe)

        compose.onNodeWithText("Mark repeating event as maybe").assertExists()
        compose.onNodeWithText("This and future events").assertDoesNotExist()
    }

    @Test
    fun turningAwayAnswersNothing() {
        give(Answer.Declined)
        compose.onNodeWithContentDescription("Dismiss Decline repeating event").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("Decline repeating event").assertDoesNotExist()
        assertEquals(0 to 0, invitations.answers.size to closed)
    }

    @Test
    fun decliningPicture() {
        give(Answer.Declined)

        compose.screenshot("sheet-decline-repeating-event")
    }
}
