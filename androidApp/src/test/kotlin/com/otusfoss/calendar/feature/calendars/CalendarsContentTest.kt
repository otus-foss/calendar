package com.otusfoss.calendar.feature.calendars

import com.otusfoss.calendar.core.calendars.domain.CalendarAccess
import com.otusfoss.calendar.core.calendars.domain.CalendarAccount
import com.otusfoss.calendar.core.sync.domain.SyncProblem
import com.otusfoss.calendar.core.sync.domain.SyncStatus
import com.otusfoss.calendar.feature.calendars.presentation.CalendarsContent
import com.otusfoss.calendar.feature.calendars.presentation.calendarsContent
import com.otusfoss.calendar.sample.SampleCalendars
import com.otusfoss.core.accounts.domain.ConnectedAccount
import org.junit.Assert.assertEquals
import org.junit.Test

class CalendarsContentTest {
    private val logins = listOf(login("alex@studio.test"), login("alex@home.test"))
    private val done = SyncStatus(loaded = true)
    private val offline = SyncStatus(loaded = true, problem = SyncProblem.Offline)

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
        assertEquals(CalendarsContent.Empty, calendarsContent(emptyList(), logins, done))
        assertEquals(CalendarsContent.Unreadable(SyncProblem.Offline), calendarsContent(emptyList(), logins, offline))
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
    fun aNewCalendarGoesOnlyWhereCalendarsCanBeDeleted() {
        val shared = SampleCalendars.personal.copy(access = CalendarAccess(editEvents = true))
        val home = CalendarAccount(SampleCalendars.home, "Home", calendars = listOf(shared))

        val content = CalendarsContent.Listed(listOf(SampleCalendars.accounts.first(), home))

        assertEquals(SampleCalendars.accounts.take(1), content.creatable)
    }

    private fun login(address: String) = ConnectedAccount(address, address, address, "https://cal.test")
}
