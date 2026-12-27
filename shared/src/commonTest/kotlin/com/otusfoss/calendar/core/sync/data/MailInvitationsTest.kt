package com.otusfoss.calendar.core.sync.data

import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.testing.ALEX_ACCOUNT
import com.otusfoss.calendar.testing.event
import com.otusfoss.calendar.testing.mailed
import com.otusfoss.calendar.testing.rights
import com.otusfoss.core.jmap.calendars.CalendarEvent
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals

class MailInvitationsTest {
    private val now = LocalDateTime(2026, 3, 2, 9, 0)
    private val zone = TimeZone.of("Europe/Zurich")
    private var made = 0

    @Test
    fun theNewestVersionCounts() {
        assertEquals(listOf("Second"), pending(mail("Second", sequence = 1), mail("First")))
        assertEquals(listOf("Later"), pending(mail("Later", updated = LATER), mail("Earlier")))
        assertEquals(listOf("Copy"), pending(mail("First"), mail("Copy")))
    }

    @Test
    fun aLaterCancellationTakesItAway() {
        assertEquals(emptyList(), pending(mail("Fair"), mail("Fair", method = "cancel", sequence = 1)))
        assertEquals(emptyList(), pending(mail("Fair"), mail("Fair", method = "cancel")))
        assertEquals(emptyList(), pending(mail("Fair", more = mapOf("status" to JsonPrimitive("cancelled")))))
    }

    @Test
    fun anInvitationSentAgainAfterACancellationCounts() {
        val cancelled = mail("Fair", method = "cancel", sequence = 1)

        assertEquals(listOf("Again"), pending(mail("Fair"), cancelled, mail("Again", sequence = 2)))
    }

    @Test
    fun aCancelledDateLeavesTheSeries() {
        val date = mapOf("recurrenceId" to JsonPrimitive("2026-03-09T10:00:00"))

        assertEquals(listOf("Weekly"), pending(mail("Weekly"), mail("Weekly", "cancel", sequence = 1, more = date)))
        assertEquals(listOf("Weekly"), pending(mail("Weekly"), mail("Moved date", sequence = 1, more = date)))
        assertEquals(listOf("One date"), pending(mail("One date", more = date)))
        assertEquals(emptyList(), pending(mail("One date", more = date), mail("One date", "cancel", more = date)))
    }

    @Test
    fun aDateCancelledInUtcLeavesToo() {
        fun date(
            id: String,
            zone: String,
        ) = mapOf("recurrenceId" to JsonPrimitive(id), "recurrenceIdTimeZone" to JsonPrimitive(zone))

        val asked = mail("One date", more = date("2026-03-09T10:00:00", "Europe/Zurich"))
        val off = mail("One date", "cancel", more = date("2026-03-09T09:00:00", "Etc/UTC"))

        assertEquals(emptyList(), pending(asked, off))
    }

    @Test
    fun onlyWhoeverAskedFirstCanChangeOrCancelIt() {
        val fair = mail("Fair")
        val forged = mail("Forged", sequence = 5, organizer = "mallory@evil.test")
        val cancelled = mail("Fair", "cancel", sequence = 5, organizer = "mallory@evil.test")

        assertEquals(listOf("Fair"), pending(fair, forged))
        assertEquals(listOf("Fair"), pending(fair, cancelled))
    }

    @Test
    fun aMailInJunkNeverCounts() {
        assertEquals(emptyList(), pending(mail("Fair", place = MailPlace.Junk)))
        assertEquals(listOf("Fair"), pending(mail("Fair"), mail("Fair", "cancel", place = MailPlace.Junk)))
    }

    @Test
    fun whatTheUserThrewAwayDoesNotBringAnOlderVersionBack() {
        val places = listOf(MailPlace.Trash, MailPlace.Gone)

        places.forEach { place ->
            assertEquals(emptyList(), pending(mail("First"), mail("Second", sequence = 1, place = place)))
            assertEquals(emptyList(), pending(mail("First"), mail("Off", "cancel", sequence = 1, place = place)))
        }
    }

    @Test
    fun aCopyInTheTrashLeavesTheKeptOne() {
        assertEquals(listOf("Fair"), pending(mail("Fair"), mail("Fair", place = MailPlace.Trash)))
    }

    @Test
    fun anAnsweredOneNeverComesBack() {
        val answered = MailInvitations(mails = listOf(mail("Fair"))).answering(setOf("u1"))
        val again = answered.copy(mails = listOf(mail("Again", sequence = 1))).answering(emptySet())

        assertEquals(emptyList(), answered.mails)
        assertEquals(emptyList(), again.mails)
    }

    @Test
    fun whatEndedOrHasNoMailLeftIsNotKept() {
        val ended = mail("Ended", start = "2026-03-02T07:00:00")
        val running = mail("Running", start = "2026-03-02T08:30:00", uid = "u2")
        val gone = mail("Gone", place = MailPlace.Gone, uid = "u3")

        val kept = MailInvitations(mails = listOf(ended, running, gone)).pruned(now, zone)

        assertEquals(listOf("Running"), kept.mails.map { it.event.title })
    }

    @Test
    fun aNewerWordCountsAlsoWhenItsOwnTimeIsOver() {
        val original = mail("Original")
        val moved = mail("Moved", sequence = 1, start = "2026-03-02T07:00:00")
        val calledOff = mail("Original", "cancel", sequence = 1, start = "")

        assertEquals(listOf("Moved"), kept(original, moved))
        assertEquals(emptyList(), kept(original, calledOff))
    }

    @Test
    fun aMailedInvitationIsPlacedInACalendarTheUserAddedAndMayAnswerIn() {
        val calendars =
            listOf("shared" to false, "work" to true, "art" to true).associate { (id, added) ->
                val calendar =
                    mapOf(
                        "id" to JsonPrimitive(id),
                        "name" to JsonPrimitive(id),
                        "isSubscribed" to JsonPrimitive(added),
                        "isDefault" to JsonPrimitive(id == "shared"),
                        "myRights" to rights(mayRead = true),
                    )
                CalendarKey(ALEX_ACCOUNT, id) to JsonObject(calendar)
            }
        val mail = mapOf(ALEX_ACCOUNT to MailInvitations(mails = listOf(mail("Fair"))))

        val placed = CopyState(calendars = calendars, mail = mail).mailedInvitations().values.single()

        assertEquals(setOf("art"), placed.calendarIds)
    }

    private fun kept(vararg mails: InvitationMail): List<String> =
        MailInvitations(mails = mails.toList())
            .pruned(now, zone)
            .pending()
            .values
            .map { it.title }

    @Test
    fun onlySoManyMailsAreKept() {
        val many = List(700) { mail("Invitation $it", uid = "u$it") }

        val kept = MailInvitations(mails = many).pruned(now, zone).mails

        assertEquals(500, kept.size)
        assertEquals("Invitation 699", kept.first().event.title)
    }

    private fun pending(vararg mails: InvitationMail): List<String> =
        MailInvitations(mails = mails.toList()).pending().values.map { it.title }

    /** A mail that came after those made before it. */
    private fun mail(
        title: String,
        method: String = "request",
        sequence: Int = 0,
        updated: String = "2026-03-01T08:00:00Z",
        organizer: String = "ruby@studio.test",
        place: MailPlace = MailPlace.Kept,
        uid: String = "u1",
        start: String = "2026-03-02T10:00:00",
        more: Map<String, JsonElement> = emptyMap(),
    ): InvitationMail {
        val number = (++made).toString().padStart(4, '0')
        val asked =
            event(title, "home") +
                ("start" to JsonPrimitive(start)) +
                ("organizerCalendarAddress" to JsonPrimitive("mailto:$organizer")) + more
        val event = CalendarEvent(mailed(JsonObject(asked), uid, method, sequence, updated))
        return InvitationMail("m$number", "2026-03-01T$number", place, event)
    }

    private companion object {
        const val LATER = "2026-03-01T09:00:00Z"
    }
}
