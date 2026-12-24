package com.otusfoss.calendar.feature.exports.data

import com.otusfoss.calendar.core.sync.data.text
import com.otusfoss.core.jmap.calendars.CalendarEvent
import com.otusfoss.core.jmap.calendars.EventParticipant

/**
 * The organizer and the guests with their answers. Each says that no server is to write to them
 * (RFC 6638, section 7.1), or importing the file could invite everyone again.
 */
internal fun CalendarText.people(event: CalendarEvent) {
    val people = event.participants.values.filter { it.address != null }
    if (people.isEmpty()) return
    val organizer = people.firstOrNull { it.isAt(event.organizer) }
    uri(
        "ORGANIZER",
        organizer?.address ?: event.organizer,
        Parameter("CN", organizer?.name),
        Parameter("EMAIL", organizer?.otherEmail),
        NO_MAIL,
    )
    people.filterNot { it === organizer && it.onlyOrganizes }.forEach { guest(it, event) }
}

private fun CalendarText.guest(
    person: EventParticipant,
    event: CalendarEvent,
) = uri(
    "ATTENDEE",
    person.address,
    Parameter("CN", person.name),
    Parameter("CUTYPE", KINDS[person.json.text("kind")]),
    Parameter("ROLE", person.role),
    Parameter("PARTSTAT", person.participationStatus.keyword()),
    Parameter("RSVP", "TRUE".takeIf { person.json.flag("expectReply") }),
    Parameter("DELEGATED-TO", person.others("delegatedTo", event)),
    Parameter("DELEGATED-FROM", person.others("delegatedFrom", event)),
    Parameter("MEMBER", person.others("memberOf", event)),
    Parameter("EMAIL", person.otherEmail),
    NO_MAIL,
)

private val EventParticipant.address: String?
    get() = calendarAddress?.takeIf(String::isUri) ?: email?.let { "mailto:$it" }?.takeIf(String::isUri)

/** Their email address where the calendar address does not say it. */
private val EventParticipant.otherEmail: String?
    get() = json.text("email")?.takeUnless { "mailto:$it".equals(address, ignoreCase = true) }

private fun EventParticipant.isAt(organizer: String?): Boolean = organizer != null && hasAddress(organizer)

/** Whether they arrange the event without taking part. */
private val EventParticipant.onlyOrganizes: Boolean
    get() = roles == setOf("owner") && json.text("participationStatus") == null

/** `role` is what the newer draft of JSCalendar has in place of `roles`. */
private val EventParticipant.role: String?
    get() = (roles + setOfNotNull(json.text("role"))).let { own -> ROLES.entries.firstOrNull { it.key in own }?.value }

/** The addresses in the set [name], which older servers fill with keys of participants. */
private fun EventParticipant.others(
    name: String,
    event: CalendarEvent,
): List<String> = json.members(name).mapNotNull { event.participants[it]?.address ?: it.takeIf(String::isUri) }

private val NO_MAIL = Parameter("SCHEDULE-AGENT", "NONE")

private val KINDS =
    mapOf(
        "group" to "GROUP",
        "resource" to "RESOURCE",
        "location" to "ROOM",
    )

/** A plain attendee has none, since that is what a guest is without a role. */
private val ROLES =
    mapOf(
        "chair" to "CHAIR",
        "optional" to "OPT-PARTICIPANT",
        "informational" to "NON-PARTICIPANT",
        "required" to "REQ-PARTICIPANT",
    )
