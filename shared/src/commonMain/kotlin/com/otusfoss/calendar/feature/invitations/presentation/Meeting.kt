package com.otusfoss.calendar.feature.invitations.presentation

import com.otusfoss.calendar.core.events.domain.EventDetails
import com.otusfoss.calendar.core.events.domain.EventDraft
import com.otusfoss.calendar.core.events.domain.EventTime
import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.core.people.domain.Availability
import com.otusfoss.calendar.core.people.domain.Person
import com.otusfoss.calendar.core.time.DeviceClock
import com.otusfoss.calendar.feature.invitations.domain.applyInviteChanges
import com.otusfoss.calendar.feature.invitations.domain.attendance
import com.otusfoss.calendar.feature.invitations.domain.freeTimes
import com.otusfoss.calendar.feature.invitations.domain.ownBusyTimes
import com.otusfoss.calendar.feature.invitations.domain.typedPeople
import com.otusfoss.calendar.feature.invitations.domain.without

/** Who was invited before this page, without the user. */
internal fun EventDetails.invited(): List<Person> = people.filterNot { it.me || it.organizer }.map { it.person }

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
    private val others = occurrences.filter { it.key.event != event.key.event }
    private val own = ownBusyTimes(occurrences, event.key.event)
    private val known =
        asked.orEmpty().without(
            occurrences.filter { it.key.event == event.key.event }.map { it.time }.toSet() + event.time,
            invited,
        )

    val time: EventTime = state.moved ?: event.time
    val attendance = attendance(time, own, state.people, known)
    val names = Names(state.people)

    private val busy = own + known.values.filterIsInstance<Availability.Known>().flatMap { it.times }

    /**
     * The times "Next free time" steps through; null when there is no reason to move a timed meeting.
     * Reads the clock each time, so a time that has passed since the page opened is not offered.
     */
    val next: Sequence<EventTime>?
        get() =
            freeTimes(event.time, busy, clock.now())
                .takeIf { !event.time.allDay && (attendance.someoneBusy || state.moved != null) }
    val noneFree: Boolean get() = next?.let { it.firstOrNull() == null } ?: false

    /** The people the event gets: what the user changed, over who it has by now. */
    private val sending: List<Person> get() = applyInviteChanges(details.invited(), state.opened, state.people)

    /** Whether sending would change the event. */
    private val changed: Boolean
        get() = sending.toSet() != invited || state.moved != null || typedPeople(state.typed).people.isNotEmpty()

    /** Text in "To" that is no address holds Send back, since sending would drop it without a word. */
    val canSend: Boolean get() = answered && changed && typedPeople(state.typed).rest.isEmpty()

    fun columns() = availabilityColumns(time.start.date, others, state.people, known, names)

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
