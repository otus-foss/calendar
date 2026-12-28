package com.otusfoss.calendar.feature.invitations.domain

import com.otusfoss.calendar.core.events.domain.EventTime
import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.core.people.domain.Answer
import com.otusfoss.calendar.core.people.domain.Attendee
import com.otusfoss.calendar.core.people.domain.Availability
import com.otusfoss.calendar.core.people.domain.Person
import com.otusfoss.calendar.core.people.domain.joined
import kotlinx.datetime.LocalDateTime

/** Who can make a meeting at one time. */
data class Attendance(
    /** The user has another event then that keeps them busy. */
    val userBusy: Boolean,
    /** Each busy person with the moment of the meeting from which they are. */
    val busy: Map<Person, LocalDateTime>,
    val free: List<Person>,
    val unknown: List<Person>,
) {
    val someoneBusy: Boolean get() = userBusy || busy.isNotEmpty()
}

fun attendance(
    time: EventTime,
    own: List<EventTime>,
    people: List<Person>,
    known: Map<Person, Availability>,
): Attendance {
    val busy =
        people
            .mapNotNull { person -> known.busyFrom(person, time)?.let { person to it } }
            .toMap()
    return Attendance(
        userBusy = own.any { it.overlaps(time) },
        busy = busy,
        free = people.filter { known[it] is Availability.Known && it !in busy },
        unknown = people.filter { known[it] !is Availability.Known },
    )
}

private fun Map<Person, Availability>.busyFrom(
    person: Person,
    time: EventTime,
): LocalDateTime? =
    (get(person) as? Availability.Known)
        ?.times
        ?.filter { it.overlaps(time) }
        ?.minOfOrNull { maxOf(it.start, time.start) }

/**
 * When the user's own events keep them from the [meeting], leaving out the meeting itself. As in
 * [clashesWith][EventTime.clashesWith], a whole-day event fills no hours of a timed one.
 */
fun ownBusyTimes(
    occurrences: List<Occurrence>,
    meeting: Occurrence,
): List<EventTime> =
    occurrences
        .filter { it.busy && !it.isSameDateAs(meeting) && it.time.allDay == meeting.time.allDay }
        .map { it.time }

/** Whether both are one date of one event, in whichever account. Other dates of its series are not. */
fun Occurrence.isSameDateAs(other: Occurrence): Boolean =
    identity == other.identity && key.recurrenceId == other.key.recurrenceId

/**
 * Takes [meetings] out of what the [guests] are busy with: their servers count the meeting they are
 * already invited to, which would make them busy at its own time. A server joins periods that touch,
 * so a meeting is in what it says when one period holds all of it, and only the meeting's part of that
 * one goes. What someone has agreed to stays unless they accepted the meeting: then nothing tells the
 * two apart.
 */
fun Map<Person, Availability>.without(
    meetings: Set<EventTime>,
    guests: List<Attendee>,
): Map<Person, Availability> {
    val answers = guests.associate { it.person to it.answer }
    return mapValues { (person, availability) ->
        if (person !in answers || availability !is Availability.Known) return@mapValues availability
        val kept = if (answers[person] == Answer.Accepted) emptyList() else availability.confirmed
        val left = meetings.fold(availability.times) { left, meeting -> left.flatMap { it.without(meeting) } }
        availability.copy(times = (left + kept).joined())
    }
}

private fun EventTime.without(meeting: EventTime): List<EventTime> {
    if (meeting.start < start || meeting.end > end) return listOf(this)
    val before = copy(end = meeting.start).takeIf { start < meeting.start }
    val after = copy(start = meeting.end).takeIf { meeting.end < end }
    return listOfNotNull(before, after)
}
