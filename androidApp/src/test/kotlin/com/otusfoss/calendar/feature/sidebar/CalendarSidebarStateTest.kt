package com.otusfoss.calendar.feature.sidebar

import com.otusfoss.calendar.core.calendars.domain.CalendarAccount
import com.otusfoss.calendar.core.events.domain.EventDetails
import com.otusfoss.calendar.core.events.domain.Invitation
import com.otusfoss.calendar.core.people.domain.Person
import com.otusfoss.calendar.feature.sidebar.presentation.CalendarSidebarState
import com.otusfoss.calendar.sample.SampleCalendars
import com.otusfoss.calendar.sample.SampleEvents
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CalendarSidebarStateTest {
    private val accounts = SampleCalendars.accounts

    /** One invitation, into the home account's calendar. */
    private val pending =
        listOf(Invitation(EventDetails(SampleEvents.opening), Person("nina@studio.test", "Nina Rossi")))

    @Test
    fun everyAccountShowsUnderItsNameUntilOneIsChosen() {
        val state = CalendarSidebarState(accounts, choice = null)

        assertEquals("All calendars", state.title)
        assertEquals(accounts, state.listed)
        assertTrue(state.picks)
        assertTrue(state.captioned)
    }

    @Test
    fun aChosenAccountShowsAloneWithoutItsCaption() {
        val state = CalendarSidebarState(accounts, SampleCalendars.home)

        assertEquals("Home", state.title)
        assertEquals(accounts.drop(1), state.listed)
        assertFalse(state.captioned)
    }

    @Test
    fun aSingleAccountHasNothingToSwitchAndNoCaption() {
        val state = CalendarSidebarState(accounts.take(1), SampleCalendars.studio)

        assertEquals("All calendars", state.title)
        assertNull(state.chosen)
        assertFalse(state.picks)
        assertFalse(state.captioned)
    }

    @Test
    fun aChosenAccountThatIsNotThereCanBeSwitchedAwayFrom() {
        // The only other account that could be read, as after one of two logins failed to.
        val state = CalendarSidebarState(accounts.take(1), SampleCalendars.home)

        assertEquals("None", state.title)
        assertTrue(state.picks)
        assertNull(state.chosen)
        assertEquals(emptyList<CalendarAccount>(), state.listed)
    }

    @Test
    fun theBadgeCountsEveryAccountsInvitationsAsTheirPageListsThem() {
        assertEquals("1", CalendarSidebarState(accounts, choice = null).invitationCount(pending))
        assertEquals("1", CalendarSidebarState(accounts, SampleCalendars.studio).invitationCount(pending))
    }

    @Test
    fun noInvitationMeansNoBadge() {
        assertNull(CalendarSidebarState(accounts, choice = null).invitationCount(emptyList()))
    }
}
