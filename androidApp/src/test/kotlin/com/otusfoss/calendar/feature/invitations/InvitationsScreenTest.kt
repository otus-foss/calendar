package com.otusfoss.calendar.feature.invitations

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.dp
import com.otusfoss.calendar.MainActivity
import com.otusfoss.calendar.core.events.domain.OccurrenceKey
import com.otusfoss.calendar.core.events.presentation.EventAnswering
import com.otusfoss.calendar.core.people.domain.Answer
import com.otusfoss.calendar.core.showInTheme
import com.otusfoss.calendar.core.sync.domain.SyncProblem
import com.otusfoss.calendar.core.sync.domain.SyncStatus
import com.otusfoss.calendar.core.sync.presentation.ChangeToasts
import com.otusfoss.calendar.feature.invitations.presentation.InvitationSources
import com.otusfoss.calendar.feature.invitations.presentation.screens.InvitationsScreen
import com.otusfoss.calendar.sample.FakeCalendarRepository
import com.otusfoss.calendar.sample.FakeCalendarSync
import com.otusfoss.calendar.sample.FakeEventRepository
import com.otusfoss.calendar.sample.FakeInvitationRepository
import com.otusfoss.calendar.sample.SampleCalendars
import com.otusfoss.calendar.sample.SamplePeople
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
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Far enough to show all of an action. */
private val HELD = 160.dp

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class InvitationsScreenTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val planning = SamplePeople.printFairPlanning.event.occurrence.key
    private val work = TestScope(UnconfinedTestDispatcher())
    private val changes = ChangeToasts(ToastState(), work, MutableStateFlow(true))
    private val opened = mutableListOf<OccurrenceKey>()

    @After
    fun stop() = work.cancel()

    private fun show(
        invitations: FakeInvitationRepository = FakeInvitationRepository(),
        sync: FakeCalendarSync = FakeCalendarSync(),
    ) {
        val sources =
            InvitationSources(
                invitations,
                FakeEventRepository(emptyList()),
                FakeCalendarRepository(),
                changes,
                EventAnswering(invitations, changes),
            )
        compose.showInTheme {
            Box(Modifier.fillMaxSize()) {
                InvitationsScreen(sources, sync, opened::add, onBack = {}, today = SampleCalendars.now.date)
                ToastHost(changes.toasts, Modifier.align(Alignment.BottomCenter))
            }
        }
        // Toasts count their time in frames, which only pass when a test says so.
        compose.mainClock.autoAdvance = false
    }

    /** Lets a swipe, a menu, or a toast finish, without a toast running out. */
    private fun settle() {
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1_500)
        compose.waitForIdle()
    }

    private fun row() = compose.onNodeWithText("Print fair planning")

    private fun tap(label: String) {
        compose.onNode(hasText(label) and hasClickAction()).performClick()
        settle()
    }

    private fun answered(answer: Answer) = listOf(Triple(planning, answer, SampleCalendars.work.key))

    @Test
    fun aPendingInvitationIsListedAndOpens() {
        show()

        compose.onNodeWithText("Ruby Stein, 10:30 to 11:00").assertIsDisplayed()
        compose.onNodeWithText("Fri 16 Oct").assertIsDisplayed()
        compose.screenshot("invitations")
        row().performClick()
        compose.waitForIdle()
        assertEquals(listOf(planning), opened)
    }

    @Test
    fun aSwipeRightAcceptsAndUndoBringsTheInvitationBack() {
        val invitations = FakeInvitationRepository()
        show(invitations)

        row().performTouchInput { swipeRight() }
        settle()

        assertEquals(answered(Answer.Accepted), invitations.answers)
        compose.onNodeWithText("Invitation accepted").assertIsDisplayed()
        compose.onNodeWithText("No invitations").assertIsDisplayed()
        compose.screenshot("invitation-accepted")
        tap("Undo")
        row().assertIsDisplayed()
    }

    @Test
    fun aSwipeLeftDeclines() {
        val invitations = FakeInvitationRepository()
        show(invitations)

        row().performTouchInput { swipeLeft() }
        settle()

        assertEquals(answered(Answer.Declined), invitations.answers)
        compose.onNodeWithText("Invitation declined").assertIsDisplayed()
    }

    @Test
    fun theBandBehindASwipedRowReachesTheSidesOfTheScreen() {
        show()

        // The swiping box comes first; the row inside it offers the swipes too.
        val swiped = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.CustomActions)).onFirst()
        val page = compose.onRoot().getUnclippedBoundsInRoot()
        assertEquals(page.left, swiped.getUnclippedBoundsInRoot().left)
        assertEquals(page.right, swiped.getUnclippedBoundsInRoot().right)
        row().performTouchInput {
            down(center)
            moveBy(Offset(-viewConfiguration.touchSlop, 0f))
            moveBy(Offset(-HELD.toPx(), 0f))
        }
        settle()
        compose.screenshot("invitation-swiping")
    }

    @Test
    fun aHeldRowOffersTheAnswers() {
        val invitations = FakeInvitationRepository()
        show(invitations)

        row().performTouchInput { longClick() }
        settle()
        tap("Maybe")

        assertEquals(answered(Answer.Maybe), invitations.answers)
        compose.onNodeWithText("Marked as maybe").assertIsDisplayed()
    }

    @Test
    fun aFirstSyncThatFailsOffersToTryAgain() {
        val sync = FakeCalendarSync(SyncStatus(problem = SyncProblem.Offline))
        show(FakeInvitationRepository(emptyList()), sync)

        compose.onNodeWithText("Couldn't load invitations").assertIsDisplayed()
        tap("Try again")

        assertEquals(1, sync.refreshes)
    }

    @Test
    fun anAccountThatNeverSyncedKeepsAnEmptyListFromReadingAsEmpty() {
        val status = SyncStatus(loaded = true, complete = false, problem = SyncProblem.Server)
        show(FakeInvitationRepository(emptyList()), FakeCalendarSync(status))

        compose.onNodeWithText("Couldn't load invitations").assertIsDisplayed()
        compose.onNodeWithText("Try again").assertIsDisplayed()
    }

    @Test
    fun aListFromBeforeAFailedSyncSaysSo() {
        show(sync = FakeCalendarSync(SyncStatus(loaded = true, problem = SyncProblem.Offline)))

        compose.onNodeWithText("Couldn't reach the server.").assertIsDisplayed()
        compose
            .onNodeWithText(
                "Couldn't reach the server.",
            ).assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion))
        row().assertIsDisplayed()
    }
}
