package com.otusfoss.calendar.feature.settings

import com.otusfoss.calendar.core.calendars.domain.defaultCalendar
import com.otusfoss.calendar.core.settings.domain.DefaultCalendarPick
import com.otusfoss.calendar.core.sync.domain.ChangeResult
import com.otusfoss.calendar.core.sync.presentation.ChangeToasts
import com.otusfoss.calendar.feature.settings.presentation.SettingsState
import com.otusfoss.calendar.feature.settings.presentation.accountsSummary
import com.otusfoss.calendar.feature.settings.presentation.calendarsSummary
import com.otusfoss.calendar.sample.FakeCalendarRepository
import com.otusfoss.calendar.sample.FakeSettingsRepository
import com.otusfoss.calendar.sample.SampleCalendars
import com.otusfoss.core.accounts.domain.ConnectedAccount
import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.time.Duration.Companion.hours

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsStateTest {
    private val calendars = FakeCalendarRepository()
    private val settings = FakeSettingsRepository()
    private val toasts = ToastState()
    private val gallery = SampleCalendars.gallery.key
    private val personal = SampleCalendars.personal.key

    @Test
    fun aDefaultCalendarIsSavedOnTheDeviceAndItsAccount() =
        runTest {
            state().makeDefault(gallery)
            runCurrent()

            assertEquals(gallery, settings.settings.value.defaultCalendar)
            val studio =
                calendars.accounts.value
                    .orEmpty()
                    .first()
            assertEquals(listOf(gallery), studio.calendars.filter { it.accountDefault }.map { it.key })
        }

    @Test
    fun aRefusedDefaultCalendarGoesBackAndSaysSo() =
        runTest {
            calendars.result = ChangeResult.Refused

            state().makeDefault(gallery)
            runCurrent()

            assertNull(settings.settings.value.defaultCalendar)
            assertEquals(listOf("Couldn't save the calendar"), toasts.messages.map { it.text })
        }

    @Test
    fun aRefusalLeavesALaterPickAlone() =
        runTest {
            calendars.result = ChangeResult.Refused
            val state = state()

            state.makeDefault(gallery)
            settings.change { it.copy(defaultCalendar = SampleCalendars.personal.key) }
            runCurrent()

            assertEquals(SampleCalendars.personal.key, settings.settings.value.defaultCalendar)
        }

    @Test
    fun aCalendarRefusedLaterGoesBackToTheLastConfirmedOne() =
        runTest {
            settings.change { it.copy(defaultCalendar = personal) }
            calendars.result = ChangeResult.Waiting

            state().makeDefault(gallery)
            runCurrent()
            // The server turned it down, so Work is Studio's default again.
            calendars.accounts.value = SampleCalendars.accounts
            runCurrent()

            assertEquals(personal, settings.settings.value.defaultCalendar)
        }

    @Test
    fun twoRefusedPicksInARowGoBackToTheOneBeforeThem() =
        runTest {
            settings.change { it.copy(defaultCalendar = personal) }
            calendars.result = ChangeResult.Refused
            val state = state()

            state.makeDefault(SampleCalendars.work.key)
            state.makeDefault(gallery)
            runCurrent()

            assertEquals(personal, settings.settings.value.defaultCalendar)
        }

    @Test
    fun theDefaultOfARemovedAccountFallsBackToTheFirstAccounts() {
        val left = SampleCalendars.accounts.take(1)

        assertEquals(SampleCalendars.work, left.defaultCalendar(SampleCalendars.personal.key))
    }

    @Test
    fun aNewEventStartsWithThePickedReminderOrNone() =
        runTest {
            val state = state()

            state.setReminder(listOf(1.hours))
            assertEquals(1.hours, settings.settings.value.reminder)

            state.setReminder(emptyList())
            assertNull(settings.settings.value.reminder)
        }

    @Test
    fun theAccountsRowNamesTheFirstAndCountsTheRest() {
        val alex = ConnectedAccount("1", "Studio", "alex@studio.test", "https://cal.test")
        val home = ConnectedAccount("2", "Home", "alex@home.test", "https://cal.test")

        assertEquals("", accountsSummary(null))
        assertEquals("Connect a JMAP server", accountsSummary(emptyList()))
        assertEquals("alex@studio.test", accountsSummary(listOf(alex)))
        assertEquals("alex@studio.test and 1 more", accountsSummary(listOf(alex, home)))
    }

    @Test
    fun theCalendarsRowCountsTheShownOnes() {
        val accounts = SampleCalendars.accounts
        val none =
            accounts.map { account -> account.copy(calendars = account.calendars.map { it.copy(shown = false) }) }

        assertEquals("", calendarsSummary(null))
        assertEquals("No calendars yet", calendarsSummary(emptyList()))
        assertEquals("No calendars shown", calendarsSummary(none))
        assertEquals("1 calendar shown", calendarsSummary(accounts.drop(1)))
        assertEquals("3 calendars shown", calendarsSummary(accounts))
    }

    private fun TestScope.state(): SettingsState {
        val pick = DefaultCalendarPick(settings, calendars)
        backgroundScope.launch { pick.follow() }
        return SettingsState(settings, pick, ChangeToasts(toasts, backgroundScope, MutableStateFlow(true)))
    }
}
