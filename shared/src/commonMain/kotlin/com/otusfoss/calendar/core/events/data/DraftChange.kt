package com.otusfoss.calendar.core.events.data

import com.otusfoss.calendar.core.events.domain.EventDetails
import com.otusfoss.calendar.core.events.domain.EventDraft
import com.otusfoss.calendar.core.events.domain.Repeat
import com.otusfoss.calendar.core.people.domain.Person
import com.otusfoss.core.jmap.calendars.CalendarEvent
import com.otusfoss.core.jmap.calendars.isOrganizer
import com.otusfoss.core.json.types.patchPath
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlin.uuid.Uuid

/** What [draft] changes of the occurrence as it [shown] it: only that is ever written. */
internal class DraftChange(
    val draft: EventDraft,
    private val shown: EventDetails,
    stored: CalendarEvent,
    source: EventCalendar,
    val target: EventCalendar,
) {
    val title: Boolean = draft.title != shown.occurrence.title
    val time: Boolean = draft.time != shown.occurrence.time
    val place: Boolean = draft.place != shown.occurrence.place.orEmpty()

    // A rule the app cannot make is only ever kept.
    val repeat: Boolean = draft.repeat != shown.repeat && draft.repeat !is Repeat.Custom
    val people: Boolean = draft.people.addresses() != shown.guests().addresses()

    /** The user's other addresses among the guests. No picker shows them, so no edit takes them off. */
    val ownGuests: List<Person> = shown.people.filter { it.me && !it.organizer }.map { it.person }

    /** Into another account, where it is made anew. */
    val account: Boolean = target.shownAs.key.account != source.shownAs.key.account

    /** Into another calendar. */
    val calendar: Boolean = account || target.shownAs.key.id !in stored.calendarIds

    // Before or after. A guest of another date of the series counts, since a change for all is theirs too.
    private val invited: Boolean = draft.people.isNotEmpty() || stored.hasGuests()

    val reminders: Boolean = draft.reminders.toSet() != shown.reminders.toSet()

    /** Whether anything changes that the other people see. */
    val public: Boolean = title || time || place || repeat || people || account

    /** Whether the server tells them. */
    val notify: Boolean = invited && public

    /**
     * Whether the server tells them when the series is split, which ends theirs and asks them to one
     * with a new uid: whatever else changed, if the user speaks for the event.
     */
    val notifySplit: Boolean = shown.occurrence.access.edit && invited

    /** Whether a new time, or a new organizer, needs everyone's answer again. */
    val asksAgain: Boolean = invited && (time || account)

    /**
     * Reminders are the user's own; all else belongs to the organizer. Inviting needs an address to
     * invite as.
     */
    val allowed: Boolean = (shown.occurrence.access.edit || !(public || calendar)) && mayInvite()

    /** The user as organizer, once the [stored] event gets its first people. */
    fun leader(stored: CalendarEvent): Map<String, JsonElement> {
        val organizer = target.organizer()
        val first = people && draft.people.isNotEmpty() && "organizerCalendarAddress" !in stored.json
        return if (first && organizer != null) organizedBy(organizer) else emptyMap()
    }

    /**
     * In another account the user invites under another address, so for its people [event] is a new
     * meeting: one with a new uid, organized by that address.
     */
    fun reissued(event: CalendarEvent): Map<String, JsonElement> {
        val organizer = target.organizer()
        if (!account || !invited || organizer == null) return emptyMap()
        val owner =
            event.participants.entries
                .firstOrNull { event.isOrganizer(it.value) }
                ?.key
        val address = JsonPrimitive(organizer.calendarAddress)
        val owned = owner?.let { mapOf(patchPath("participants", it, "calendarAddress") to address) }.orEmpty()
        return mapOf("uid" to JsonPrimitive(Uuid.random().toString())) + organizedBy(organizer) + owned
    }

    private fun mayInvite(): Boolean {
        val invites = people || (account && invited)
        return !invites || target.organizer() != null
    }

    private fun EventDetails.guests(): List<Person> = people.filterNot { it.organizer || it.me }.map { it.person }

    private fun List<Person>.addresses(): Set<String> = map { it.email.lowercase() }.toSet()
}
