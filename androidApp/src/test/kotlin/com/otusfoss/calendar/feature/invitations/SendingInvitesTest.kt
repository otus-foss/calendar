package com.otusfoss.calendar.feature.invitations

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import com.otusfoss.calendar.MainActivity
import com.otusfoss.calendar.core.events.domain.EventDetails
import com.otusfoss.calendar.core.people.domain.Attendee
import com.otusfoss.calendar.core.people.domain.Person
import com.otusfoss.calendar.core.showInTheme
import com.otusfoss.calendar.core.sync.domain.ChangeResult
import com.otusfoss.calendar.core.sync.presentation.ChangeToasts
import com.otusfoss.calendar.core.sync.presentation.Refusal
import com.otusfoss.calendar.sample.FakeEventRepository
import com.otusfoss.calendar.sample.SampleEvents.walkthrough
import com.otusfoss.calendar.sample.SamplePeople
import com.otusfoss.core.designsystem.shared.feedback.components.ToastMessage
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

/** Who the invite page writes to its event, and what it says then. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class SendingInvitesTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val work = TestScope(UnconfinedTestDispatcher())
    private val changes = ChangeToasts(ToastState(), work, MutableStateFlow(true))

    @After
    fun stop() = work.cancel()

    private fun show(invited: List<Person> = emptyList()): FakeEventRepository {
        val events = walkthroughWith(invited)
        compose.showInTheme(content = invitePage(changes, events))
        return events
    }

    private fun type(text: String) {
        compose.onNode(hasSetTextAction()).performTextInput(text)
        compose.waitForIdle()
    }

    private fun tapDescribed(description: String) {
        compose.onNodeWithContentDescription(description).performClick()
        compose.waitForIdle()
    }

    /** The people of the one event that was sent. */
    private fun FakeEventRepository.invited(): List<Person> = saved.single().first.people

    @Test
    fun onlyRemovingSomeoneSavesTheRestAndSendsNoInvites() {
        val events = show(invited = listOf(SamplePeople.nina, SamplePeople.eli))

        // A tap takes the chip back into the field, where its address can be cleared.
        tapDescribed("eli@studio.test")
        compose.onNode(hasSetTextAction()).performTextClearance()
        compose.waitForIdle()
        tapDescribed("Save")

        assertEquals(listOf(SamplePeople.nina), events.invited())
        assertEquals(emptyList<ToastMessage>(), changes.toasts.messages)
    }

    @Test
    fun someoneTakenOffAndPutBackIsNotInvitedAgain() {
        val events = show(invited = listOf(Person("eli@studio.test")))

        tapDescribed("eli@studio.test")
        tapDescribed("Save")

        assertEquals(listOf(Person("eli@studio.test")), events.invited())
        assertEquals(emptyList<ToastMessage>(), changes.toasts.messages)
    }

    @Test
    fun replacingSomeoneSendsInvites() {
        val events = show(invited = listOf(SamplePeople.nina))

        tapDescribed("nina@studio.test")
        compose.onNode(hasSetTextAction()).performTextReplacement("eli@studio.test,")
        compose.waitForIdle()
        tapDescribed("Send invites, to eli@studio.test")

        assertEquals(listOf(Person("eli@studio.test")), events.invited())
        assertEquals(listOf("Invites sent"), changes.toasts.messages.map { it.text })
    }

    @Test
    fun invitesThatWaitForTheNetworkAreNotSaidToBeSent() {
        val events = show()
        events.result = ChangeResult.Waiting

        type("eli@studio.test")
        tapDescribed("Send invites, to eli@studio.test")

        assertEquals(listOf(Person("eli@studio.test")), events.invited())
        assertEquals(emptyList<ToastMessage>(), changes.toasts.messages)
    }

    @Test
    fun refusedInvitesOnlySayThatTheyWereNotSent() {
        val events = show()
        events.result = ChangeResult.Refused

        type("eli@studio.test")
        tapDescribed("Send invites, to eli@studio.test")

        assertEquals(listOf(Refusal.SendInvites.text), changes.toasts.messages.map { it.text })
    }

    @Test
    fun whatChangedElsewhereWhileThePageWasOpenIsNotTakenBack() {
        val events = show(invited = listOf(SamplePeople.nina))
        type("eli@studio.test,")

        val there = EventDetails(walkthrough, people = listOf(Attendee(SamplePeople.ruby)))
        compose.runOnIdle { events.change(walkthrough.key, there) }
        compose.waitForIdle()
        tapDescribed("Send invites, to 2 people")

        assertEquals(listOf(SamplePeople.ruby, Person("eli@studio.test")), events.invited())
    }

    @Test
    fun anAddressStillInTheFieldIsSentToo() {
        val events = show()

        type("eli@studio.test")
        tapDescribed("Send invites, to eli@studio.test")

        assertEquals(listOf(Person("eli@studio.test")), events.invited())
    }

    @Test
    fun textThatIsNoAddressHoldsSendBackRatherThanBeingDropped() {
        show()
        val send = { compose.onNodeWithContentDescription("Send invites", substring = true) }

        type("eli@studio.test, nina")
        send().assertIsNotEnabled()

        compose.onNode(hasSetTextAction()).performTextClearance()
        type("eli@studio.test")
        send().assertIsEnabled()
    }
}
