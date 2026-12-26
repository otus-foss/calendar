package com.otusfoss.calendar.core.events.data.invitations

import com.otusfoss.calendar.core.events.data.StoredEventRepository
import com.otusfoss.calendar.core.events.data.StoredEventSearch
import com.otusfoss.calendar.core.events.domain.EventQuery
import com.otusfoss.calendar.testing.ALEX
import com.otusfoss.calendar.testing.ALEX_HOME
import com.otusfoss.calendar.testing.TestDevice
import com.otusfoss.calendar.testing.mailed
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/** Which invitations that are only in a mail the list shows, and where else they stay out. */
class MailedInvitationsTest {
    private val device = TestDevice()
    private val mail = device.addMail()

    @Test
    fun aStrangersInvitationIsListedInTimeOrder() =
        runTest {
            mail.invite("Late", start = "2026-03-04T10:00:00", uid = "u1")
            mail.invite("Early", start = "2026-03-02T10:00:00", uid = "u2")
            device.account.putEvent(invitation("Between", start = "2026-03-03T10:00:00"))

            val pending = invited(device).repository.pending.first()

            assertEquals(listOf("Early", "Between", "Late"), pending.map { it.event.occurrence.title })
            assertEquals("Ruby Stein", pending.first().organizer.name)
        }

    @Test
    fun itIsOnNoDayAndInNoSearch() =
        runTest {
            mail.invite("Fair planning")
            val invited = invited(device)
            val events = StoredEventRepository(invited.calendars, NOW, EmptyCoroutineContext)
            val search = StoredEventSearch(invited.calendars, NOW, EmptyCoroutineContext)
            val key = invited.pending("Fair planning")
            val page = events.event(key).first()

            assertEquals(emptyList(), events.occurrences(MARCH).first())
            assertEquals(emptyList(), search.find(EventQuery("Fair")).first())
            assertEquals(emptyList(), search.people.first())
            assertEquals(emptyList(), events.clashes(assertNotNull(page).occurrence.time, except = null).first())
            assertEquals(ALEX_HOME, page.occurrence.calendar)
            assertEquals(true, page.occurrence.awaitsAnswer)
            assertEquals(false, page.occurrence.access.edit)
        }

    @Test
    fun itsPageNamesWhatElseIsOnAtThatTime() =
        runTest {
            mail.invite("Fair planning")
            device.account.putEvent(invitation("Dentist"))
            val invited = invited(device)
            val events = StoredEventRepository(invited.calendars, NOW, EmptyCoroutineContext)
            val key = invited.pending("Fair planning")
            val time = assertNotNull(events.event(key).first()).occurrence.time

            assertEquals(listOf("Dentist"), events.clashes(time, key.event).first().map { it.title })
        }

    @Test
    fun onlyTheOrganizersOwnMailCounts() =
        runTest {
            mail.invite("Forged", from = "mallory@evil.test")
            mail.invite("Same address", from = "RUBY@Studio.test", uid = "u2")

            assertEquals(listOf("Same address"), titles())
        }

    @Test
    fun onlyAnEventThatAsksTheUserCounts() =
        runTest {
            val fair = invitation("Fair")
            mail.receive(mailed(fair, "u1", "publish"), from = RUBY)
            mail.receive(mailed(fair, "u2", "reply"), from = RUBY)
            mail.receive(mailed(fair, "u3"), mailed(fair, "u4"), from = RUBY)
            mail.receive(mailed(invitation("Not for me", me = "eli@cal.test"), "u5"), from = RUBY)
            mail.receive(mailed(invitation("My own", organizer = ME), "u6"), from = ME)
            mail.receive(mailed(invitation("Answered", answer = "accepted"), "u7"), from = RUBY)
            mail.receive(from = RUBY)

            assertEquals(emptyList(), titles())
        }

    @Test
    fun oneThatEndedOrWasCalledOffIsNotListed() =
        runTest {
            mail.invite("Yesterday", start = "2026-03-01T10:00:00", uid = "u1")
            mail.invite("Called off", uid = "u2")
            mail.receive(mailed(invitation("Called off"), "u2", "cancel", sequence = 1), from = RUBY)

            assertEquals(emptyList(), titles())
        }

    @Test
    fun oneThatACalendarHoldsIsNotListedTwice() =
        runTest {
            mail.invite("Fair planning")
            device.account.putEvent(mailed(invitation("Fair planning")).stored())

            assertEquals(listOf("Fair planning"), titles())
        }

    @Test
    fun aMailInJunkOrTrashStaysOutUntilItIsMovedBack() =
        runTest {
            val junk = mail.invite("From junk", uid = "u1", mailbox = "junk")
            val moved = mail.invite("To trash", uid = "u2")
            val invited = invited(device)
            val before = invited.titles()

            mail.move(junk, "inbox")
            mail.move(moved, "trash")
            invited.calendars.sync.refresh()

            assertEquals(listOf("To trash"), before)
            assertEquals(listOf("From junk"), invited.titles())
        }

    @Test
    fun aDeletedMailTakesItsInvitationAlong() =
        runTest {
            val id = mail.invite("Fair planning")
            val invited = invited(device)

            mail.delete(id)
            invited.calendars.sync.refresh()

            assertEquals(emptyList(), invited.titles())
        }

    @Test
    fun aNewVersionAndACancellationArriveWithTheNextSync() =
        runTest {
            mail.invite("Fair planning")
            val invited = invited(device)

            mail.receive(mailed(invitation("Fair, moved"), sequence = 1), from = RUBY, at = "2026-03-02T07:00:00Z")
            invited.calendars.sync.refresh()
            val changed = invited.titles()
            mail.receive(mailed(invitation("Off"), "u1", "cancel", sequence = 2), from = RUBY)
            invited.calendars.sync.refresh()

            assertEquals(listOf("Fair, moved"), changed)
            assertEquals(emptyList(), invited.titles())
        }

    @Test
    fun theDeviceKeepsThemForOfflineAndForgetsThemWithTheLogin() =
        runTest {
            mail.invite("Fair planning")
            invited(device)
            device.alex.offline = true

            val offline = invited(device)
            val whileOffline = offline.titles()
            device.accounts(offline.calendars).remove(ALEX.id)

            assertEquals(listOf("Fair planning"), whileOffline)
            assertEquals(emptyMap(), offline.calendars.events.invitations.value)
            assertEquals(false, device.stores.values.any { store -> store.read().values.any { "Fair planning" in it } })
        }

    @Test
    fun withoutACalendarThatTakesEventsThereIsNothingToAnswer() =
        runTest {
            mail.invite("Fair planning")
            device.account.readOnly = true

            assertEquals(emptyList(), titles())
        }

    @Test
    fun whatAStrangerWroteStaysPlainText() =
        runTest {
            val title = "<b>Win</b> [now](https://evil.test)"
            mail.invite(title)

            assertEquals(listOf(title), titles())
        }

    private suspend fun TestScope.titles() = invited(device).titles()

    private companion object {
        val MARCH = LocalDate(2026, 3, 1)..LocalDate(2026, 3, 31)
    }
}
