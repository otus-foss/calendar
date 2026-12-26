package com.otusfoss.calendar.feature.invitations

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.otusfoss.calendar.MainActivity
import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.events.domain.EventDetails
import com.otusfoss.calendar.core.events.domain.SeriesScope
import com.otusfoss.calendar.core.events.presentation.EventAnswering
import com.otusfoss.calendar.core.events.presentation.components.EventAnswerSheet
import com.otusfoss.calendar.core.people.domain.Answer
import com.otusfoss.calendar.core.showInTheme
import com.otusfoss.calendar.core.sync.presentation.ChangeToasts
import com.otusfoss.calendar.feature.invitations.presentation.InvitationSources
import com.otusfoss.calendar.feature.invitations.presentation.screens.InvitationScreen
import com.otusfoss.calendar.sample.FakeCalendarRepository
import com.otusfoss.calendar.sample.FakeEventRepository
import com.otusfoss.calendar.sample.FakeInvitationRepository
import com.otusfoss.calendar.sample.SampleCalendars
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
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class InvitationScreenTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val planning = SamplePeople.printFairPlanning
    private val key = planning.event.occurrence.key
    private val invitations = FakeInvitationRepository()
    private val work = TestScope(UnconfinedTestDispatcher())
    private val changes = ChangeToasts(ToastState(), work, MutableStateFlow(true))
    private val answering = EventAnswering(invitations, changes)
    private var backs = 0

    @After
    fun stop() = work.cancel()

    private fun show(
        theme: ThemeBase = ThemeBase.Otus,
        invitation: EventDetails = planning.event,
    ): FakeEventRepository {
        val events =
            FakeEventRepository(listOf(invitation.occurrence, SampleEvents.invoices), mapOf(key to invitation))
        val sources = InvitationSources(invitations, events, FakeCalendarRepository(), changes, answering)
        compose.showInTheme(theme) {
            InvitationScreen(key, sources, onOpenClash = {}, clashActions = { emptyList() }, onBack = { backs++ })
            EventAnswerSheet(answering)
        }
        return events
    }

    private fun tap(label: String) {
        compose.onNode(hasText(label) and hasClickAction()).performClick()
        compose.waitForIdle()
    }

    /** The bar's primary names itself in its description, so the words beside it are not mistaken for it. */
    private fun tapPrimary(label: String) {
        compose.onNodeWithContentDescription(label).performClick()
        compose.waitForIdle()
    }

    private fun answer(
        answer: Answer,
        calendar: CalendarKey = SampleCalendars.work.key,
    ) = Triple(key, answer, calendar)

    @Test
    fun anInvitationSaysWhoWhenAndWhatElseIsThen() {
        show()

        listOf("Ruby Stein", "Friday, 16 October 2026", "10:30 to 11:00", "Studio 3", "Invoice hour")
            .forEach { compose.onNodeWithText(it).assertIsDisplayed() }
        compose.screenshot("invitation")
    }

    @Test
    fun acceptingAnswersOnceAndGoesBack() {
        show()

        tapPrimary("Accept")

        assertEquals(listOf(answer(Answer.Accepted)), invitations.answers)
        assertEquals(1, backs)
    }

    @Test
    fun aRepeatingInvitationStaysUntilTheUserSaysWhichEvents() {
        show(invitation = planning.event.copy(occurrence = planning.event.occurrence.copy(repeats = true)))

        tapPrimary("Accept")
        assertEquals(0, backs)
        tap("Only this event")

        assertEquals(listOf(answer(Answer.Accepted)), invitations.answers)
        assertEquals(listOf(SeriesScope.This), invitations.scopes)
        assertEquals(1, backs)
    }

    @Test
    fun theChipPicksWhereTheAnswerGoes() {
        show()

        compose.onNodeWithContentDescription("Calendar: Work").performClick()
        compose.waitForIdle()
        tap("Gallery")
        tap("Done")
        tap("Decline")

        assertEquals(listOf(answer(Answer.Declined, SampleCalendars.gallery.key)), invitations.answers)
    }

    @Test
    fun anInvitationThatIsGoneClosesItsPage() {
        val events = show()

        events.events.value = listOf(SampleEvents.invoices)
        compose.waitForIdle()

        assertEquals(1, backs)
    }

    @Test
    fun aLongTitleAndPlaceStayReadable() {
        val long =
            planning.event.occurrence.copy(
                title = "Exhibition walkthrough with the print shop, the framers, and the gallery board",
                place = "West Gallery, Room 1, entrance through the courtyard behind the café",
            )
        show(invitation = planning.event.copy(occurrence = long))

        compose.screenshot("invitation-long-title")
    }

    @Test
    @Config(fontScale = 2f)
    fun largeTextKeepsEveryAnswer() {
        show()

        listOf("Decline", "Maybe").forEach { compose.onNodeWithText(it).assertIsDisplayed() }
        compose.onNodeWithContentDescription("Accept").assertIsDisplayed()
        compose.screenshot("invitation-large-text")
    }

    @Test
    fun theLightThemeShowsTheSameInvitation() {
        show(ThemeBase.Light)

        compose.screenshot("invitation-light")
    }

    @Test
    fun theBlackThemeShowsTheSameInvitation() {
        show(ThemeBase.Black)

        compose.screenshot("invitation-black")
    }
}
