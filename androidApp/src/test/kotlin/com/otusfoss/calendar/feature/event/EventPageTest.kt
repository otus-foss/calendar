package com.otusfoss.calendar.feature.event

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.otusfoss.calendar.MainActivity
import com.otusfoss.calendar.core.events.domain.EventAccess
import com.otusfoss.calendar.core.events.domain.EventDetails
import com.otusfoss.calendar.core.events.domain.EventRepository
import com.otusfoss.calendar.core.events.domain.OccurrenceKey
import com.otusfoss.calendar.core.events.domain.Repeat
import com.otusfoss.calendar.core.events.domain.SeriesScope
import com.otusfoss.calendar.core.people.domain.Attendee
import com.otusfoss.calendar.core.showInTheme
import com.otusfoss.calendar.core.sync.presentation.ChangeToasts
import com.otusfoss.calendar.feature.event.presentation.EventState
import com.otusfoss.calendar.sample.FakeCalendarRepository
import com.otusfoss.calendar.sample.FakeEventRepository
import com.otusfoss.calendar.sample.SampleEvents
import com.otusfoss.calendar.sample.SamplePeople
import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.datetime.DayOfWeek
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.time.Duration.Companion.hours

@OptIn(ExperimentalCoroutinesApi::class)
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
    fun doneOnTheWeekdaysOfAMovedDateLeavesTheRuleAlone() {
        // One Monday of a weekly series, moved to Wednesday.
        val series = walkthrough.copy(repeats = true)
        val mondays = Repeat.Weekly(setOf(DayOfWeek.MONDAY))
        val host = show(EventPageHost(series, details = EventDetails(series, repeat = mondays)))
        button("Repeat, Every week").performClick()
        tap("Done")

        text("Save changes to").assertDoesNotExist()
        assertEquals(0, host.events.saved.size)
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
    fun aGuestRemovedElsewhereWhileTheScopeIsAskedStaysRemoved() {
        val series = walkthrough.copy(repeats = true)
        val before = EventDetails(series, people = listOf(Attendee(SamplePeople.nina), Attendee(SamplePeople.eli)))
        val host = show(EventPageHost(series, details = before))
        button("Reminder, None").performClick()
        choose("1 hour before")

        host.events.change(series.key, before.copy(people = listOf(Attendee(SamplePeople.nina))))
        tap("All events")

        val draft =
            host.events.saved
                .single()
                .first
        assertEquals(listOf(1.hours), draft.reminders)
        assertEquals(listOf(SamplePeople.nina), draft.people)
    }

    @Test
    fun aReminderOfASeriesWithGuestsIsForAllEventsOnly() {
        val series = walkthrough.copy(repeats = true)
        val details = EventDetails(series, people = listOf(Attendee(SamplePeople.nina)))
        show(EventPageHost(series, details = details))
        button("Reminder, None").performClick()
        choose("1 hour before")

        text("All events").assertIsDisplayed()
        text("This and future events").assertDoesNotExist()
        text("Only this event").assertDoesNotExist()
    }

    @Test
    fun theUsersOwnEntryAsOrganizerIsNotListed() {
        val me = Attendee(SamplePeople.ruby, organizer = true, me = true)
        val details = EventDetails(walkthrough, people = listOf(me, Attendee(SamplePeople.nina)))
        show(EventPageHost(walkthrough, details = details))

        text("People").assertIsDisplayed()
        text("Nina Rossi").assertIsDisplayed()
        text("Pending").assertIsDisplayed()
        text("Ruby Stein").assertDoesNotExist()
    }

    @Test
    fun anEventWithoutGuestsHasNoPeople() {
        val me = Attendee(SamplePeople.ruby, organizer = true, me = true)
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
    fun theMenuOfAnEventThatMovesAwayNeverDeletesTheNextOne() {
        val moving = walkthrough.copy(key = walkthrough.key.copy(event = walkthrough.key.event.copy(id = "moving")))
        val host =
            show(EventPageHost(SampleEvents.clientCall, others = listOf(moving.copy(title = "Moving"), walkthrough)))
        text("Moving").performTouchInput { longClick() }
        text("Delete").assertIsDisplayed()

        compose.runOnIdle { host.events.events.update { all -> all.filter { it.key != moving.key } } }

        text("Delete").assertDoesNotExist()
        text("Exhibition walkthrough").assertIsDisplayed()
    }

    @Test
    fun aPageThatMovedToANewSeriesDoesNotListItsOwnEvent() {
        // "This and future events" makes a new event, and the page follows it under the old key.
        val before = walkthrough.copy(key = walkthrough.key.copy(event = walkthrough.key.event.copy(id = "old")))
        val events = FakeEventRepository(listOf(walkthrough, SampleEvents.clientCall))
        val followed =
            object : EventRepository by events {
                override fun event(key: OccurrenceKey) = events.event(walkthrough.key)
            }
        val work = TestScope(UnconfinedTestDispatcher())
        val changes = ChangeToasts(ToastState(), work, MutableStateFlow(true))

        val state = EventState(before.key, followed, FakeCalendarRepository(), work, changes)

        assertEquals(listOf(SampleEvents.clientCall), state.clashes)
        work.cancel()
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
