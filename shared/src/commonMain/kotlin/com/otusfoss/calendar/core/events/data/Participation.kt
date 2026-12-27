package com.otusfoss.calendar.core.events.data

import com.otusfoss.calendar.core.people.domain.Answer
import com.otusfoss.calendar.core.people.domain.Attendee
import com.otusfoss.calendar.core.people.domain.Person
import com.otusfoss.calendar.core.sync.data.identityOf
import com.otusfoss.calendar.core.sync.data.patched
import com.otusfoss.core.jmap.calendars.CalendarEvent
import com.otusfoss.core.jmap.calendars.EventParticipant
import com.otusfoss.core.jmap.calendars.ParticipationStatus
import com.otusfoss.core.jmap.calendars.bareAddress
import com.otusfoss.core.jmap.calendars.isOrganizer
import com.otusfoss.core.jmap.calendars.participation

/** Who takes part in [event], seen by the user who has [addresses]. */
internal class Participation(
    private val event: CalendarEvent,
    private val addresses: List<String>,
) {
    // A participant without an address, such as a room, is not one of the people.
    private val listed = event.participants.values.filter { it.email != null }

    private val identities = addresses.map { identityOf(it) }

    /** The user's own entry, the one that their answer goes to; null when they take no part. */
    val mine: EventParticipant? = event.participation(identities)?.value

    /** Whether the user organizes it, by one of their addresses. */
    val organizes: Boolean =
        event.organizer?.let(::isMyAddress) == true || mine?.let(event::isOrganizer) == true

    /** Whether someone besides the organizer takes part. A list of the organizer alone counts as nobody. */
    val hasPeople: Boolean = listed.any { !event.isOrganizer(it) }

    /** Whether the user is someone else's guest. */
    val invited: Boolean = mine != null && !organizes

    val declined: Boolean = invited && mine?.participationStatus == ParticipationStatus.Declined.value

    val unanswered: Boolean = invited && mine?.participationStatus == ParticipationStatus.NeedsAction.value

    /** Whether the user organizes it, or said they come or may come. */
    val attends: Boolean = organizes || mine?.participationStatus in COMING

    /** Who organizes it; null when nobody does. */
    val organizer: Person?
        get() =
            listed.firstOrNull(event::isOrganizer)?.person
                ?: event.organizer
                    ?.bareAddress()
                    ?.takeIf { it.isNotEmpty() }
                    ?.let { Person(it) }

    /** Everyone on it with an address, the organizer included. */
    val everyone: List<Person>
        get() = (listOfNotNull(organizer) + listed.map { it.person }).distinctBy { it.email.lowercase() }

    /** Everyone taking part, the organizer first; none for an event of one person alone. */
    fun people(): List<Attendee> {
        if (!hasPeople) return emptyList()
        val leader = organizer?.let { Attendee(it, Answer.Accepted, organizer = true, me = organizes) }
        val guests =
            listed
                .filterNot(event::isOrganizer)
                .map {
                    Attendee(
                        it.person,
                        it.answer,
                        organizer = false,
                        me = isMine(it),
                        calendarAddress = it.otherAddress,
                    )
                }
        return listOfNotNull(leader) + guests
    }

    private fun isMine(participant: EventParticipant): Boolean =
        participant == mine || identities.any(participant::isSameAs)

    private fun isMyAddress(address: String): Boolean =
        addresses.any { it.bareAddress().equals(address.bareAddress(), ignoreCase = true) }
}

private val COMING = setOf(ParticipationStatus.Accepted.value, ParticipationStatus.Tentative.value)

private val EventParticipant.person: Person get() = Person(email.orEmpty(), name)

private val EventParticipant.otherAddress: String?
    get() = calendarAddress?.bareAddress()?.takeIf { !it.equals(email, ignoreCase = true) }

private val EventParticipant.answer: Answer?
    get() =
        when (participationStatus) {
            ParticipationStatus.Accepted.value -> Answer.Accepted
            ParticipationStatus.Tentative.value -> Answer.Maybe
            ParticipationStatus.Declined.value -> Answer.Declined
            else -> null
        }

/** Whether anyone besides the organizer takes part, in the event or in one of its occurrences. */
internal fun CalendarEvent.hasGuests(): Boolean = anywhere { Participation(it, emptyList()).hasPeople }

/** Whether the user, who has [addresses], takes part, in the event or in one of its occurrences. */
internal fun CalendarEvent.names(addresses: List<String>): Boolean =
    anywhere { Participation(it, addresses).mine != null }

/** Whether [holds] for the event, or for what one of its overrides makes of it. */
private fun CalendarEvent.anywhere(holds: (CalendarEvent) -> Boolean): Boolean =
    holds(this) || overrides().values.any { holds(CalendarEvent(json.patched(it))) }
