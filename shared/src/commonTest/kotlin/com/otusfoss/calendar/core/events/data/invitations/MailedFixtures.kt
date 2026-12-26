package com.otusfoss.calendar.core.events.data.invitations

import com.otusfoss.calendar.core.events.domain.OccurrenceKey
import com.otusfoss.calendar.testing.FakeMail
import com.otusfoss.calendar.testing.TestDevice
import com.otusfoss.calendar.testing.mailed
import com.otusfoss.core.jmap.calendars.CalendarEvent
import com.otusfoss.core.jmap.calendars.storableProperties
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Gives Alex's account a mailbox. */
internal fun TestDevice.addMail(): FakeMail = FakeMail(alex.files).also { account.mail = it }

/** A mail that invites the user to [title], and its id. */
internal fun FakeMail.invite(
    title: String,
    start: String = "2026-03-02T10:00:00",
    uid: String = "u1",
    from: String = RUBY,
    mailbox: String = "inbox",
    vararg more: Pair<String, JsonElement>,
): String = receive(mailed(invitation(title, start, more = more), uid), from = from, mailbox = mailbox)

/** This event of a mail's file as a server keeps it in the calendar `home`, with the user's [answer]. */
internal fun JsonObject.stored(answer: String = "needs-action"): JsonObject {
    val people =
        JsonObject(CalendarEvent(this).json.getValue("participants") as JsonObject + ("a" to participant(ME, answer)))
    val home = JsonObject(mapOf("home" to JsonPrimitive(true)))
    return JsonObject(CalendarEvent(this).storableProperties + mapOf("calendarIds" to home, "participants" to people))
}

/** The key of the invitation to [title] in the list. */
internal suspend fun Invited.pending(title: String): OccurrenceKey =
    repository.pending
        .first()
        .first { it.event.occurrence.title == title }
        .event.occurrence.key
