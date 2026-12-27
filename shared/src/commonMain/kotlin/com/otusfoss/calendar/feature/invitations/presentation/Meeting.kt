package com.otusfoss.calendar.feature.invitations.presentation

import com.otusfoss.calendar.core.events.domain.EventDetails
import com.otusfoss.calendar.core.events.domain.EventDraft
import com.otusfoss.calendar.core.events.domain.EventTime
import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.core.people.domain.Attendee
import com.otusfoss.calendar.core.people.domain.Availability
import com.otusfoss.calendar.core.people.domain.Person
import com.otusfoss.calendar.core.time.DeviceClock
import com.otusfoss.calendar.feature.invitations.domain.applyInviteChanges
import com.otusfoss.calendar.feature.invitations.domain.attendance
import com.otusfoss.calendar.feature.invitations.domain.freeTimes
import com.otusfoss.calendar.feature.invitations.domain.isSameDateAs
import com.otusfoss.calendar.feature.invitations.domain.ownBusyTimes
import com.otusfoss.calendar.feature.invitations.domain.typedPeople
import com.otusfoss.calendar.feature.invitations.domain.without
import com.otusfoss.core.dateformat.DateFormatter

private fun EventDetails.guests(): List<Attendee> = people.filterNot { it.me || it.organizer }

/** Who was invited before this page, without the user. */
internal fun EventDetails.invited(): List<Person> = guests().map { it.person }

/** The calendar address of each guest whose email is another one, both in lowercase. */
internal fun EventDetails.calendarAddresses(): Map<String, String> =
    guests()
        .mapNotNull { guest ->
            guest.calendarAddress?.let { guest.person.email.lowercase() to it.lowercase() }
        }.toMap()

/**
 * The meeting as the invite page shows it: with the people in "To", at the time picked. [asked] is
 * null while their servers are still being asked.
 */
internal class Meeting(
    val details: EventDetails,
    val state: InvitePeopleState,
    val occurrences: List<Occurrence>,
    asked: Map<Person, Availability>?,
    private val clock: DeviceClock,
) {
    val event = details.occurrence
    val answered = asked != null
    private val invited = details.invited().toSet()

    /** The user's other events in their column. Whole-day ones would fill it beside a timed meeting. */
    private val others =
        occurrences
            .filter { it.counted && !it.isSameDateAs(event) }
            .filter { event.time.allDay || !it.time.allDay }
    private val own = ownBusyTimes(occurrences, event)
    private val known =
        asked
            .orEmpty()
            // A guest who was taken off the line again keeps their answer here, and no longer counts.
            .filterKeys { it in state.people }
            .without(
                occurrences.filter { it.isSameDateAs(event) }.map { it.time }.toSet() + event.time,
                details.guests(),
            )

    val time: EventTime = state.moved ?: event.time
    val attendance = attendance(time, own, state.people, known)
    val names = Names(state.people)

    private val busy = own + known.values.filterIsInstance<Availability.Known>().flatMap { it.times }

    /** Whether another time would suit more people. A whole-day meeting has no time to move. */
    private val movable = !event.time.allDay && attendance.someoneBusy

    /**
     * Where "Next free time" moves the meeting; null while nobody is busy, or when no time is free.
     * Reads the clock each time, so a time that has passed since the page opened is not offered.
     */
    val nextFree: EventTime? get() = if (movable) freeTimes(event.time, busy, clock.now()).firstOrNull() else null
    val noneFree: Boolean get() = movable && nextFree == null

    /** The people the event gets: what the user changed, over who it has by now. */
    private val sending: List<Person> get() = applyInviteChanges(details.invited(), state.opened, state.people)

    /** Whether sending would change the event. */
    private val changed: Boolean
        get() = sending.toSet() != invited || state.moved != null || state.typedNewcomers.isNotEmpty()

    /** Whether sending asks someone to come: someone new, or everyone to another time. */
    val invites: Boolean
        get() {
            val there = invited.map { it.email.lowercase() } + details.calendarAddresses().values
            val coming = (sending + state.typedNewcomers).map { it.email.lowercase() }
            return state.moved != null || !there.containsAll(coming)
        }

    /** Whether sending tells anyone. A server says nothing about a single event that has ended. */
    val delivers: Boolean get() = invites && (event.repeats || time.end > clock.now())

    /** Whether sending only takes people off the meeting. */
    val onlyRemoves: Boolean get() = changed && !invites

    /**
     * Text in "To" that is no address holds Send back, since sending would drop it without a word. So
     * do the user's own addresses until they are read, which may take someone off the line.
     */
    val canSend: Boolean get() = state.own != null && answered && changed && typedPeople(state.typed).rest.isEmpty()

    fun columns(dates: DateFormatter) = availabilityColumns(time.start.date, others, state.people, known, names, dates)

    /** The event with the people and the time as they are now. */
    fun draft(): EventDraft =
        EventDraft(
            key = event.key,
            calendar = event.calendar,
            title = event.title,
            time = state.moved ?: event.time,
            place = event.place.orEmpty(),
            repeat = details.repeat,
            reminders = details.reminders,
            people = sending,
        )
}
