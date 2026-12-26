package com.otusfoss.calendar.feature.invitations

import androidx.compose.runtime.remember
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.otusfoss.calendar.MainActivity
import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.events.domain.EventAccess
import com.otusfoss.calendar.core.events.domain.EventDetails
import com.otusfoss.calendar.core.events.domain.InvitationRepository
import com.otusfoss.calendar.core.events.domain.OccurrenceKey
import com.otusfoss.calendar.core.events.domain.SeriesScope
import com.otusfoss.calendar.core.events.presentation.EventAnswering
import com.otusfoss.calendar.core.events.presentation.components.EventAnswerSheet
import com.otusfoss.calendar.core.people.domain.Answer
import com.otusfoss.calendar.core.people.domain.Attendee
import com.otusfoss.calendar.core.people.domain.Person
import com.otusfoss.calendar.core.showInTheme
import com.otusfoss.calendar.core.sync.domain.HeldChange
import com.otusfoss.calendar.feature.event.EventPageHost
import com.otusfoss.calendar.feature.invitations.presentation.components.EventAnswerBar
import com.otusfoss.calendar.sample.FakeHeldChange
import com.otusfoss.calendar.sample.FakeInvitationRepository
import com.otusfoss.calendar.sample.SampleEvents
import com.otusfoss.calendar.sample.SamplePeople
import com.otusfoss.calendar.screenshot
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.time.Duration.Companion.hours

/** Long enough for a toast to come in. */
private const val FRAMES = 500L

/** The event page of someone else's event that the user has answered. */
@RunWith(RobolectricTestRunner::class)
class AnsweredEventPageTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private val event =
        SampleEvents.walkthrough.copy(repeats = true, access = EventAccess(edit = false, answer = true))
    private val ruby = Attendee(SamplePeople.ruby, organizer = true)
    private val nina = Attendee(SamplePeople.nina, Answer.Accepted)
    private val me = Attendee(Person("alex@studio.test", "Alex"), Answer.Declined, me = true)
    private val details = EventDetails(event, people = listOf(ruby, nina, me))
    private val scopes = mutableListOf<SeriesScope?>()

    /** Keeps the answer on the event, as the device's copy does at once. */
    private fun EventPageHost.invitations(): InvitationRepository =
        object : InvitationRepository by FakeInvitationRepository() {
            override suspend fun answer(
                occurrence: OccurrenceKey,
                answer: Answer,
                calendar: CalendarKey,
                scope: SeriesScope?,
            ): HeldChange {
                scopes += scope
                val answered = details.people.map { if (it.me) it.copy(answer = answer) else it }
                events.change(key, details.copy(people = answered))
                return FakeHeldChange { events.change(key, details) }
            }
        }

    private fun show(): EventPageHost {
        val host =
            EventPageHost(event, details = details) {
                val answering = remember { EventAnswering(invitations(), changes) }
                state.details?.let { EventAnswerBar(it, answering) }
                EventAnswerSheet(answering)
            }
        compose.showInTheme { host.Page() }
        return host
    }

    private fun tap(label: String) {
        compose.onNode(hasText(label) and hasClickAction()).performClick()
        compose.waitForIdle()
    }

    @Test
    fun itShowsItsRowsAndPeopleWithTheAnswerMarked() {
        show()

        listOf("11:00 to 12:00", "People", "Nina Rossi", "Ruby Stein", "Declined").forEach {
            compose.onAllNodes(hasText(it))[0].assertIsDisplayed()
        }
        compose.onNodeWithContentDescription("Accept").assertIsDisplayed()
        compose.onNodeWithContentDescription("Repeat, Never").assertDoesNotExist()
        compose.onNodeWithContentDescription("Edit").assertDoesNotExist()
        compose.screenshot("event-answered")
    }

    @Test
    fun anotherAnswerKeepsThePageAndUndoBringsTheMarkBack() {
        val host = show()
        // Toasts count their time in frames, which only pass when the test says so.
        compose.mainClock.autoAdvance = false

        compose.onNodeWithContentDescription("Accept").performClick()
        compose.mainClock.advanceTimeBy(FRAMES)
        compose.onNode(hasText("Only this event") and hasClickAction()).performClick()
        compose.mainClock.advanceTimeBy(FRAMES)
        assertEquals(listOf(SeriesScope.This), scopes)
        compose.onNodeWithContentDescription("Accepted").assertIsDisplayed()
        compose.onNode(hasText("Undo") and hasClickAction()).performClick()
        compose.mainClock.advanceTimeBy(FRAMES)

        compose.onNodeWithContentDescription("Accept").assertIsDisplayed()
        assertEquals(0, host.left)
    }

    @Test
    fun theAnswerAlreadyGivenChangesNothing() {
        val host = show()

        tap("Declined")

        assertEquals("No change, no toast", 0, host.toasts.messages.size)
    }

    @Test
    fun theReminderIsTheUsersOwnAndGoesOnTheWholeSeries() {
        val host = show()

        compose.onNodeWithContentDescription("Reminder, None").performClick()
        compose.onNode(hasText("1 hour before") and isSelectable()).performClick()
        tap("Done")

        compose.onNodeWithText("Save changes to").assertDoesNotExist()
        val (draft, scope) = host.events.saved.single()
        assertEquals(listOf(1.hours), draft.reminders)
        assertEquals(SeriesScope.All, scope)
        assertEquals("The organizer is no guest", listOf(SamplePeople.nina), draft.people)
    }
}
