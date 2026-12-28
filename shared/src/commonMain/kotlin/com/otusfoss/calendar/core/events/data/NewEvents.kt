package com.otusfoss.calendar.core.events.data

import com.otusfoss.calendar.core.events.domain.EventDraft
import com.otusfoss.calendar.core.people.domain.Person
import com.otusfoss.calendar.core.sync.data.EventChanges
import com.otusfoss.calendar.core.sync.data.identityOf
import com.otusfoss.core.jmap.calendars.ParticipantIdentity
import com.otusfoss.core.jmap.calendars.newEvent
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

/** Creates the event [draft] describes in [calendar]; false when it cannot invite the people. */
internal fun EventChanges.add(
    snapshot: EventSnapshot,
    calendar: EventCalendar,
    draft: EventDraft,
): Boolean {
    val invites = draft.people.isNotEmpty()
    val organizer = calendar.organizer()
    if (invites && organizer == null) return false
    val event =
        newEvent(draft.calendar.id) {
            title(draft.title)
            time(draft.time.start, draft.time.end, snapshot.zone, draft.time.allDay)
            place(draft.place)
            repeat(draft.writtenRule() ?: draft.repeat.rule(draft.time.start.dayOfWeek))
            reminders(draft.reminders)
            if (invites && organizer != null) people(organizer, draft.people.invitees())
        }
    // The form shows what rings, so the calendar's default alerts must not take over.
    val own = mapOf("useDefaultAlerts" to JsonPrimitive(false))
    val led = if (invites && organizer != null) organizedBy(organizer) else emptyMap()
    create(draft.calendar, JsonObject(event.json + own + led), notify = invites)
    return true
}

private fun EventDraft.writtenRule(): JsonObject? = rule?.let { Json.parseToJsonElement(it).jsonObject }

/** Who the calendar's account invites as: its default address; null when it has none. */
internal fun EventCalendar.organizer(): ParticipantIdentity? = addresses.firstOrNull()?.let { identityOf(it, userName) }

/** What names [organizer] as the one replies go to. */
internal fun organizedBy(organizer: ParticipantIdentity): Map<String, JsonElement> =
    mapOf("organizerCalendarAddress" to JsonPrimitive(organizer.calendarAddress))

/** The people by address, with their names, as an event invites them. */
internal fun List<Person>.invitees(): Map<String, String?> = associate { it.email to it.name }
