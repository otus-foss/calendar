package com.otusfoss.calendar.feature.event

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.otusfoss.calendar.MainActivity
import com.otusfoss.calendar.core.events.domain.EventAccess
import com.otusfoss.calendar.core.events.domain.EventDetails
import com.otusfoss.calendar.core.events.domain.Repeat
import com.otusfoss.calendar.core.events.domain.SeriesScope
import com.otusfoss.calendar.core.people.domain.Attendee
import com.otusfoss.calendar.core.showInTheme
import com.otusfoss.calendar.sample.SampleEvents
import com.otusfoss.calendar.sample.SamplePeople
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.time.Duration.Companion.hours

@RunWith(RobolectricTestRunner::class)
class EventPageTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private val walkthrough = SampleEvents.walkthrough

    private fun show(host: EventPageHost): EventPageHost {
        compose.showInTheme { host.Page() }
        return host
    }

    private fun text(value: String) = compose.onNodeWithText(value)

    private fun button(description: String) = compose.onNodeWithContentDescription(description)

    private fun tap(label: String) {
        compose.onNode(hasText(label) and hasClickAction()).performClick()
        compose.waitForIdle()
    }

    private fun choose(label: String) {
        compose.onNode(hasText(label) and isSelectable()).performClick()
        tap("Done")
    }

    @Test
    fun theRowsShowWhatTheEventHas() {
        show(EventPageHost(walkthrough))

        text("Exhibition walkthrough").assertIsDisplayed()
        text("Wednesday, 14 October 2026").assertIsDisplayed()
        text("11:00 to 12:00").assertIsDisplayed()
        text("West Gallery, Room 2").assertIsDisplayed()
        button("Calendar: Gallery").assertIsDisplayed()
        button("Repeat, Never").assertIsDisplayed()
        button("Reminder, 15 minutes before").assertIsDisplayed()
    }

    @Test
    fun aWholeDayEventOverSeveralDaysReadsAsARangeWithoutATimeRow() {
        show(EventPageHost(SampleEvents.printFair))

        text("15 to 16 October 2026").assertIsDisplayed()
        text("Time").assertDoesNotExist()
        text("Location").assertDoesNotExist()
    }

    @Test
    fun anEventTheUserCanOnlyReadHasNoBarAndNoButtons() {
        show(EventPageHost(walkthrough.copy(access = EventAccess(edit = false))))

        text("Never").assertIsDisplayed()
        button("Repeat, Never").assertDoesNotExist()
        button("Delete").assertDoesNotExist()
        text("Edit").assertDoesNotExist()
    }

    @Test
    fun theBarEditsAndInvites() {
        val host = show(EventPageHost(walkthrough))
        button("Edit").performClick()
        button("Invite people").performClick()

        assertEquals(listOf("edit", "invite"), host.asked)
    }

    @Test
    fun aPickedReminderSavesAtOnce() {
        val host = show(EventPageHost(walkthrough))
        button("Reminder, 15 minutes before").performClick()
        choose("1 hour before")

        val (draft, scope) = host.events.saved.single()
        assertEquals(listOf(1.hours), draft.reminders)
        assertEquals(walkthrough.key, draft.key)
        assertEquals(walkthrough.time, draft.time)
        assertEquals(SeriesScope.All, scope)
    }

    @Test
    fun aPickedRuleSavesAtOnceForASingleEvent() {
        val host = show(EventPageHost(walkthrough))
        button("Repeat, Never").performClick()
        choose("Every month")

        assertEquals(listOf(Repeat.Monthly), host.events.saved.map { it.first.repeat })
    }

    @Test
    fun aPickedRuleOfASeriesAsksWhichEventsItIsForFirst() {
        val series = walkthrough.copy(repeats = true)
        val host = show(EventPageHost(series, details = EventDetails(series, repeat = Repeat.Daily)))
        button("Repeat, Every day").performClick()
        choose("Every month")

        assertEquals(0, host.events.saved.size)
        text("Save changes to").assertIsDisplayed()
        text("Only this event").assertDoesNotExist()
        tap("This and future events")

        val (draft, scope) = host.events.saved.single()
        assertEquals(Repeat.Monthly, draft.repeat)
        assertEquals(SeriesScope.Following, scope)
    }

    @Test
    fun aPickedReminderOfASeriesIsNeverForOneEventAlone() {
        val series = walkthrough.copy(repeats = true)
        val host = show(EventPageHost(series))
        button("Reminder, 15 minutes before").performClick()
        choose("1 hour before")

        text("Save changes to").assertIsDisplayed()
        text("Only this event").assertDoesNotExist()
        tap("All events")

        val (draft, scope) = host.events.saved.single()
        assertEquals(listOf(1.hours), draft.reminders)
        assertEquals(SeriesScope.All, scope)
    }

    @Test
    fun theUsersOwnEntryAsOrganizerIsNotListed() {
        val me = Attendee(SamplePeople.mara, organizer = true, me = true)
        val details = EventDetails(walkthrough, people = listOf(me, Attendee(SamplePeople.nina)))
        show(EventPageHost(walkthrough, details = details))

        text("People").assertIsDisplayed()
        text("Nina Rossi").assertIsDisplayed()
        text("Pending").assertIsDisplayed()
        text("Mara König").assertDoesNotExist()
    }

    @Test
    fun anEventWithoutGuestsHasNoPeople() {
        val me = Attendee(SamplePeople.mara, organizer = true, me = true)
        show(EventPageHost(walkthrough, details = EventDetails(walkthrough, people = listOf(me))))

        text("People").assertDoesNotExist()
    }

    @Test
    fun anotherEventAtThisTimeOpensOnATap() {
        val host = show(EventPageHost(SampleEvents.clientCall, others = listOf(walkthrough)))

        text("Also at this time").assertIsDisplayed()
        text("Exhibition walkthrough").performClick()

        assertEquals(listOf(walkthrough), host.opened)
    }

    @Test
    fun deletingLeavesThePageAndUndoBringsTheEventBack() {
        val host = show(EventPageHost(walkthrough))
        // Toasts count their time in frames, which only pass when the test says so.
        compose.mainClock.autoAdvance = false
        button("Delete").performClick()
        compose.mainClock.advanceTimeBy(500)

        assertEquals(1, host.left)
        assertEquals(false, host.state.present)
        assertEquals("The page keeps what it showed while it leaves", walkthrough, host.state.details?.occurrence)
        text("Event deleted").assertIsDisplayed()
        tap("Undo")
        compose.mainClock.advanceTimeBy(500)

        assertEquals(listOf(walkthrough), host.events.events.value)
    }

    @Test
    fun anEventDeletedElsewhereIsNoLongerThere() {
        val host = show(EventPageHost(walkthrough))
        compose.runOnIdle { host.events.events.value = emptyList() }
        compose.waitForIdle()

        assertEquals(false, host.state.present)
    }
}
