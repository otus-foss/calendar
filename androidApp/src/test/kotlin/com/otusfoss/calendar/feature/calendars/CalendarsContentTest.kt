package com.otusfoss.calendar.feature.calendars

import com.otusfoss.calendar.core.sync.domain.SyncProblem
import com.otusfoss.calendar.core.sync.domain.SyncStatus
import com.otusfoss.calendar.feature.calendars.presentation.CalendarsContent
import com.otusfoss.calendar.feature.calendars.presentation.calendarsContent
import com.otusfoss.calendar.sample.SampleCalendars
import com.otusfoss.core.accounts.domain.ConnectedAccount
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CalendarsContentTest {
    private val logins = listOf(login("alex@studio.test"), login("alex@home.test"))
    private val done = SyncStatus(loaded = true)
    private val offline = SyncStatus(loaded = true, problem = SyncProblem.Offline, failed = setOf("alex@home.test"))

    @Test
    fun nothingShowsUntilTheDeviceCopyAndTheLoginsAreRead() {
        assertEquals(CalendarsContent.Reading, calendarsContent(null, logins, done))
        assertEquals(CalendarsContent.Reading, calendarsContent(emptyList(), null, done))
    }

    @Test
    fun noCalendarsYetSaysWhy() {
        assertEquals(CalendarsContent.NoLogins, calendarsContent(emptyList(), emptyList(), done))
        assertEquals(CalendarsContent.Loading, calendarsContent(emptyList(), logins, SyncStatus(running = true)))
        assertEquals(CalendarsContent.Loading, calendarsContent(emptyList(), logins, SyncStatus()))
        assertEquals(CalendarsContent.Empty(), calendarsContent(emptyList(), logins, done))
        // A sync runs every half a minute, and the page with its open New calendar sheet stays.
        assertEquals(CalendarsContent.Empty(), calendarsContent(emptyList(), logins, done.copy(running = true)))
        assertEquals(CalendarsContent.Unreadable(SyncProblem.Offline), calendarsContent(emptyList(), logins, offline))
    }

    @Test
    fun savedAccountsThatCouldNotBeReadAreNotAnAccountlessApp() {
        val unread = SyncStatus(loaded = true, problem = SyncProblem.Accounts)

        assertEquals(
            CalendarsContent.Unreadable(SyncProblem.Accounts),
            calendarsContent(emptyList(), emptyList(), unread),
        )
    }

    @Test
    fun anAccountWithoutCalendarsCanStillGetTheFirstOne() {
        val (studio, home) = SampleCalendars.accounts.map { it.copy(calendars = emptyList()) }

        val content = calendarsContent(listOf(studio, home), logins, done)

        assertEquals(CalendarsContent.Empty(listOf(studio, home)), content)
        assertEquals(listOf(studio, home), content.creatable)
        assertTrue(content.importable)
        assertEquals(
            CalendarsContent.Unreadable(SyncProblem.Offline),
            calendarsContent(listOf(studio), logins, offline),
        )
    }

    @Test
    fun aProblemStaysWhileTheNextSyncRuns() {
        val syncing = offline.copy(running = true)

        assertEquals(CalendarsContent.Unreadable(SyncProblem.Offline), calendarsContent(emptyList(), logins, syncing))
    }

    @Test
    fun aLoginWhoseCalendarsCouldNotBeReadIsNamed() {
        val studio = SampleCalendars.accounts.take(1)

        assertEquals(
            CalendarsContent.Listed(studio, listOf("alex@home.test"), SyncProblem.Offline),
            calendarsContent(studio, logins, offline),
        )
        assertEquals(CalendarsContent.Listed(studio), calendarsContent(studio, logins, done))
    }

    @Test
    fun theLoginThatNeedsSignInIsNamedAndNotOneWithoutCalendars() {
        val (studio, home) = SampleCalendars.accounts
        val expired = SyncStatus(loaded = true, problem = SyncProblem.SignIn, failed = setOf("alex@studio.test"))
        val listed = listOf(studio, home.copy(calendars = emptyList(), mayCreateCalendar = false))

        assertEquals(
            CalendarsContent.Listed(listed, listOf("alex@studio.test"), SyncProblem.SignIn),
            calendarsContent(listed, logins, expired),
        )
    }

    @Test
    fun aNewCalendarGoesOnlyWhereTheServerTakesOne() {
        val (studio, home) = SampleCalendars.accounts

        val content = CalendarsContent.Listed(listOf(studio, home.copy(mayCreateCalendar = false)))

        assertEquals(listOf(studio), content.creatable)
    }

    private fun login(address: String) = ConnectedAccount(address, address, address, "https://cal.test")
}
