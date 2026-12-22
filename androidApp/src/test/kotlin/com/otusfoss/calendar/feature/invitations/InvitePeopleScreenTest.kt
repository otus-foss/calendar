package com.otusfoss.calendar.feature.invitations

import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import com.otusfoss.calendar.MainActivity
import com.otusfoss.calendar.core.events.domain.EventDetails
import com.otusfoss.calendar.core.events.domain.EventTime
import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.core.events.domain.SeriesScope
import com.otusfoss.calendar.core.people.domain.Attendee
import com.otusfoss.calendar.core.people.domain.Availability
import com.otusfoss.calendar.core.people.domain.Person
import com.otusfoss.calendar.core.showInTheme
import com.otusfoss.calendar.core.sync.presentation.ChangeToasts
import com.otusfoss.calendar.core.time.DeviceClock
import com.otusfoss.calendar.feature.invitations.presentation.InviteSources
import com.otusfoss.calendar.feature.invitations.presentation.screens.InvitePeopleScreen
import com.otusfoss.calendar.sample.FakeAvailabilitySource
import com.otusfoss.calendar.sample.FakeEventRepository
import com.otusfoss.calendar.sample.FakePeopleSearch
import com.otusfoss.calendar.sample.SampleEvents
import com.otusfoss.calendar.sample.SamplePeople
import com.otusfoss.calendar.screenshot
import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.time.Clock
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class InvitePeopleScreenTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val meeting = SampleEvents.walkthrough
    private val work = TestScope(UnconfinedTestDispatcher())
    private val changes = ChangeToasts(ToastState(), work, MutableStateFlow(true))
    private var backs = 0
    private val people = FakePeopleSearch(own = setOf("alex@studio.test"))

    /** The morning of the meeting, so its day still has free times ahead. */
    private var now = LocalDateTime(2026, 10, 14, 8, 0)
    private val clock =
        DeviceClock(
            object : Clock {
                override fun now(): Instant = now.toInstant(TimeZone.UTC)
            },
        ) { TimeZone.UTC }

    private var known: Map<Person, Availability> =
        mapOf(
            SamplePeople.nina to Availability.Known(emptyList()),
            SamplePeople.eli to
                Availability.Known(
                    listOf(EventTime(LocalDateTime(2026, 10, 14, 11, 30), LocalDateTime(2026, 10, 14, 12, 0))),
                ),
        )

    @After
    fun stop() = work.cancel()

    private fun show(
        invited: List<Person> = emptyList(),
        event: Occurrence = meeting,
        theme: ThemeBase = ThemeBase.Otus,
    ): FakeEventRepository {
        val details = EventDetails(event, people = invited.map { Attendee(it) })
        val events = FakeEventRepository(listOf(event, SampleEvents.clientCall), mapOf(event.key to details))
        val sources = InviteSources(events, people, FakeAvailabilitySource(known), changes)
        compose.showInTheme(theme) { InvitePeopleScreen(event.key, sources, { backs++ }, clock) }
        return events
    }

    private fun type(text: String) {
        compose.onNode(hasSetTextAction()).performTextInput(text)
        compose.waitForIdle()
    }

    private fun typeBoth() = type("Nina Rossi <nina@studio.test>, Eli Baum <eli@studio.test>,")

    private fun tap(text: String) {
        compose.onNodeWithText(text).performClick()
        compose.waitForIdle()
    }

    private fun tapDescribed(description: String) {
        compose.onNodeWithContentDescription(description).performClick()
        compose.waitForIdle()
    }

    /** The cursor has blinked since the page opened; half a turn later it is on again for a picture. */
    private fun showCursor() = compose.mainClock.advanceTimeBy(500)

    /** The people of the one event that was sent. */
    private fun FakeEventRepository.invited(): List<Person> = saved.single().first.people

    @Test
    fun typedAddressesBecomeChipsAndTheLineSaysWhoIsFree() {
        show()

        typeBoth()

        compose.onNodeWithText("Eli is busy at 11:30").assertIsDisplayed()
        compose.onNodeWithText("Nina is free").assertIsDisplayed()
        showCursor()
        compose.screenshot("invite-people")
    }

    @Test
    fun theTimesShowTheClashAndMoveToTheNextFreeTime() {
        val events = show()
        typeBoth()

        tapDescribed("See times")
        compose.onNodeWithText("You and Eli are busy").assertIsDisplayed()
        compose.screenshot("availability-clash")
        val times = compose.onNodeWithText("You").getUnclippedBoundsInRoot()
        tapDescribed("Next free time")

        assertEquals("The times stay where they are", times, compose.onNodeWithText("You").getUnclippedBoundsInRoot())
        compose.onNodeWithText("10:15 to 11:15").assertIsDisplayed()
        compose.onNodeWithText("Everyone is free").assertIsDisplayed()
        compose.onNodeWithContentDescription("Next free time").assertDoesNotExist()
        compose.screenshot("availability-free")
        tapDescribed("Move to 10:15 and send")
        val draft = events.saved.single().first
        assertEquals(LocalDateTime(2026, 10, 14, 10, 15), draft.time.start)
        assertEquals(listOf(SamplePeople.nina, SamplePeople.eli), draft.people)
        assertEquals(1, backs)
    }

    @Test
    fun theNextFreeTimeIsNotOneThatHasPassedMeanwhile() {
        show()
        typeBoth()
        tapDescribed("See times")

        now = LocalDateTime(2026, 10, 14, 10, 20)
        tapDescribed("Next free time")

        compose.onNodeWithText("12:00 to 13:00").assertIsDisplayed()
    }

    @Test
    fun withoutAFreeTimeThePageSaysSoAndTheMeetingCanStayWhereItIs() {
        val always = EventTime(LocalDateTime(2026, 10, 14, 0, 0), LocalDateTime(2026, 10, 30, 0, 0))
        known = known + (SamplePeople.eli to Availability.Known(listOf(always)))
        show()
        typeBoth()

        tapDescribed("See times")

        compose.onNodeWithText("No free time in the next two weeks").assertIsDisplayed()
        compose.onNodeWithContentDescription("Next free time").assertDoesNotExist()
        compose.onNodeWithContentDescription("Keep 11:00 and send").assertIsEnabled()
        compose.screenshot("availability-none-free")
    }

    @Test
    fun aScreenReaderHearsTheStatusLineAsItChanges() {
        val polite = SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite)
        show()
        typeBoth()

        compose.onNodeWithText("Eli is busy at 11:30").assert(polite)
        tapDescribed("See times")
        compose.onNodeWithText("You and Eli are busy").assert(polite)
    }

    @Test
    fun removingSomeoneAlreadyInvitedSendsTheRest() {
        val events = show(invited = listOf(SamplePeople.nina, SamplePeople.eli))
        compose.onNodeWithText("Eli is busy at 11:30").assertIsDisplayed()

        // A tap takes the chip back into the field, where its address can be cleared.
        tapDescribed("eli@studio.test")
        compose.onNode(hasSetTextAction()).performTextClearance()
        compose.waitForIdle()
        tapDescribed("Send invites")

        assertEquals(listOf(SamplePeople.nina), events.invited())
    }

    @Test
    fun whatChangedElsewhereWhileThePageWasOpenIsNotTakenBack() {
        val events = show(invited = listOf(SamplePeople.nina))
        type("eli@studio.test,")

        val there = EventDetails(meeting, people = listOf(Attendee(SamplePeople.mara)))
        compose.runOnIdle { events.change(meeting.key, there) }
        compose.waitForIdle()
        tapDescribed("Send invites")

        assertEquals(listOf(SamplePeople.mara, Person("eli@studio.test")), events.invited())
    }

    @Test
    fun anAddressStillInTheFieldIsSentToo() {
        val events = show()

        type("eli@studio.test")
        tapDescribed("Send invites")

        assertEquals(listOf(Person("eli@studio.test")), events.invited())
    }

    @Test
    fun theUsersOwnAddressNeverBecomesAChip() {
        show()
        type("alex@studio.test,")
        compose.onNodeWithContentDescription("alex@studio.test").assertDoesNotExist()
    }

    @Test
    fun textThatIsNoAddressHoldsSendBackRatherThanBeingDropped() {
        show()
        val send = { compose.onNodeWithContentDescription("Send invites") }

        type("eli@studio.test, nina")
        send().assertIsNotEnabled()

        compose.onNode(hasSetTextAction()).performTextClearance()
        type("eli@studio.test")
        send().assertIsEnabled()
    }

    @Test
    fun aSeriesAsksWhichEventsToChange() {
        val events = show(event = meeting.copy(repeats = true))
        typeBoth()

        tapDescribed("Send invites")
        assertEquals(0, events.saved.size)
        tap("All events")

        assertEquals(SeriesScope.All, events.saved.single().second)
    }

    @Test
    fun sixPeopleStayInTheLineAndTheGrid() {
        val six = listOf("nina", "eli", "mara", "jon", "lea", "tom").map { Person("$it@studio.test") }
        show(invited = six)

        compose.screenshot("invite-people-six")
        tapDescribed("See times")
        compose.screenshot("availability-six")
    }

    @Test
    @Config(fontScale = 2f)
    fun largeTextKeepsTheWayToTheTimes() {
        show()
        typeBoth()

        showCursor()
        compose.screenshot("invite-people-large-text")
        tapDescribed("See times")
        compose.screenshot("availability-large-text")
    }

    @Test
    fun theLightThemeShowsTheSameTimes() {
        show(theme = ThemeBase.Light)
        typeBoth()
        tapDescribed("See times")

        compose.screenshot("availability-light")
    }

    @Test
    fun theBlackThemeShowsTheSameTimes() {
        show(theme = ThemeBase.Black)
        typeBoth()
        tapDescribed("See times")

        compose.screenshot("availability-black")
    }
}
