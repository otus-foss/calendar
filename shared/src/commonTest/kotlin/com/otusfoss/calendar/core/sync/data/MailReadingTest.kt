package com.otusfoss.calendar.core.sync.data

import com.otusfoss.calendar.core.events.data.invitations.NOW
import com.otusfoss.calendar.core.events.data.invitations.RUBY
import com.otusfoss.calendar.core.events.data.invitations.account
import com.otusfoss.calendar.core.events.data.invitations.addMail
import com.otusfoss.calendar.core.events.data.invitations.invitation
import com.otusfoss.calendar.core.events.data.invitations.invite
import com.otusfoss.calendar.testing.TestDevice
import com.otusfoss.calendar.testing.event
import com.otusfoss.calendar.testing.mailed
import com.otusfoss.calendar.testing.start
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals

/** What is read of the mails, how often, and what happens when they cannot be read. */
class MailReadingTest {
    private val device = TestDevice()
    private val mail = device.addMail()
    private val server = device.alex
    private val calls = mutableListOf<Pair<String, JsonObject>>()

    private fun fails(
        type: String,
        vararg methods: String,
    ) {
        server.methodError = { method, arguments ->
            calls += method to arguments
            type.takeIf { method in methods }
        }
    }

    @Test
    fun aRoundWithoutNewMailIsPartOfTheCalendarsRequest() =
        runTest {
            mail.invite("Fair")
            val calendars = synced()
            server.requests.clear()

            calendars.sync.refresh()

            val round = server.requests.single()
            assertEquals(listOf("Email/changes", "Email/get"), round.filter { it.startsWith("Email") })
        }

    @Test
    fun aServerWithFewCallsPerRequestGetsTheMailsAskedForOnTheirOwn() =
        runTest {
            server.callLimit = 6
            mail.invite("Fair")
            val calendars = synced()
            server.requests.clear()

            calendars.sync.refresh()

            assertEquals(listOf(5, 2), server.requests.map { it.size })
        }

    @Test
    fun onlyANewCalendarFileIsOpened() =
        runTest {
            val calendars = synced()
            mail.receive(event("Fair", "home"), from = RUBY, type = "application/pdf")
            mail.receive(event("Fair", "home"), from = RUBY, size = 300_000)
            calendars.sync.refresh()
            val others = server.calls("CalendarEvent/parse")
            mail.invite("Fair")
            calendars.sync.refresh()
            calendars.sync.refresh()

            assertEquals(0, others)
            assertEquals(1, server.calls("CalendarEvent/parse"))
        }

    @Test
    fun nothingButWhatTellsAnInvitationIsAskedFor() =
        runTest {
            fails("none")
            mail.invite("Fair")
            synced()

            val asked = calls.filter { it.first == "Email/get" }.map { it.second }
            val properties = asked.flatMap { it.names("properties") }.toSet()
            assertEquals(setOf("id", "receivedAt", "mailboxIds", "from", "attachments"), properties)
            assertEquals(setOf("blobId", "type", "size"), asked.flatMap { it.names("bodyProperties") }.toSet())
        }

    @Test
    fun theFirstReadTakesTheNewestMailsOfThreeMonths() =
        runTest {
            mail.receive(mailed(invitation("Old"), "old"), from = RUBY, at = "2025-12-01T08:00:00Z")
            repeat(251) {
                val at = "2026-02-01T${(it / 60).toString().padStart(
                    2,
                    '0',
                )}:${(it % 60).toString().padStart(2, '0')}:00Z"
                mail.receive(mailed(invitation("Invitation $it"), "u$it"), from = RUBY, at = at)
            }

            val titles = synced().listed()

            assertEquals(250, titles.size)
            assertEquals(false, "Invitation 0" in titles || "Old" in titles)
        }

    @Test
    fun theFirstReadGoesBackNinetyDays() =
        runTest {
            mail.receive(mailed(invitation("89 days old"), "inside"), from = RUBY, at = "2025-12-03T08:00:00Z")
            mail.receive(mailed(invitation("91 days old"), "outside"), from = RUBY, at = "2025-12-01T08:00:00Z")

            assertEquals(setOf("89 days old"), synced().listed())
        }

    @Test
    fun whenTheServerLostTrackTheRecentMailsAreReadAgain() =
        runTest {
            val lost = mail.invite("Deleted since", uid = "u1")
            mail.invite("Kept", uid = "u2")
            val calendars = synced()

            mail.delete(lost)
            mail.invite("New", uid = "u3")
            mail.history.forgotten = mail.history.state
            calendars.sync.refresh()

            assertEquals(setOf("Kept", "New"), calendars.listed())
        }

    @Test
    fun moreMailsThanOneCallTakesAreAllRead() =
        runTest {
            server.objectLimit = 2
            repeat(3) { mail.invite("Invitation $it", uid = "u$it") }
            val calendars = synced()
            assertEquals(3, calendars.listed().size)

            (3..7).forEach { mail.invite("Invitation $it", uid = "u$it") }
            calendars.sync.refresh()
            calendars.sync.refresh()

            assertEquals(8, calendars.listed().size)
        }

    @Test
    fun anAccountWhoseMailMayNotBeReadWorksAsBefore() =
        runTest {
            fails("forbidden", "Email/get", "Email/query", "Email/changes", "Mailbox/get")
            mail.invite("Fair")
            device.account.putEvent(event("Dentist", "home"))

            val calendars = synced()

            assertEquals(null, calendars.sync.status.value.problem)
            assertEquals(
                1,
                calendars.events.events.value
                    ?.size,
            )
            assertEquals(emptySet(), calendars.listed())
        }

    @Test
    fun withoutMailOrAParserMailIsNeverAskedFor() =
        runTest {
            server.readsFiles = false
            synced()
            server.readsFiles = true
            device.account.mail = null
            synced()

            assertEquals(emptyList(), server.requests.flatten().filter { it.startsWith("Email") })
        }

    @Test
    fun aServerThatIsBusyIsAskedAgain() =
        runTest {
            val calendars = synced()
            mail.invite("Fair")
            fails("serverUnavailable", "CalendarEvent/parse")
            calendars.sync.refresh()
            val busy = calendars.listed()
            fails("none")
            calendars.sync.refresh()

            assertEquals(emptySet(), busy)
            assertEquals(null, calendars.sync.status.value.problem)
            assertEquals(setOf("Fair"), calendars.listed())
        }

    @Test
    fun aFileTheServerFailsOnIsPassedOver() =
        runTest {
            val calendars = synced()
            mail.invite("Broken")
            fails("serverFail", "CalendarEvent/parse")
            calendars.sync.refresh()
            fails("none")
            calendars.sync.refresh()

            assertEquals(emptySet(), calendars.listed())
            assertEquals(0, calls.count { it.first == "CalendarEvent/parse" } - 1)
        }

    private suspend fun TestScope.synced(): DeviceCalendars = start(device, NOW).also { it.sync.refresh() }

    private fun DeviceCalendars.listed(): Set<String> =
        events.invitations.value.values
            .mapTo(HashSet()) { it.title }

    private fun JsonObject.names(property: String): List<String> =
        this[property]
            ?.jsonArray
            .orEmpty()
            .map { it.jsonPrimitive.content }
}
