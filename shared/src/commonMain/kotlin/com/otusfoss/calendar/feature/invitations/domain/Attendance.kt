package com.otusfoss.calendar.feature.invitations.domain

import com.otusfoss.calendar.core.events.domain.EventTime
import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.core.people.domain.Availability
import com.otusfoss.calendar.core.people.domain.Person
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
        .filter { it.busy && it.key.event != meeting.key.event && it.time.allDay == meeting.time.allDay }
        .map { it.time }

/**
 * Takes [times] out of what the [invited] are busy with: their servers count the meeting they are
 * already invited to, which would make them busy at its own time. A server joins periods that
 * touch, so the meeting arrives inside a period that holds all of it: only the meeting's part of
 * that one goes, and what is left on either side stays. A period without the whole meeting in it
 * is something else.
 */
fun Map<Person, Availability>.without(
    times: Set<EventTime>,
    invited: Set<Person>,
): Map<Person, Availability> =
    mapValues { (person, availability) ->
        if (person !in invited || availability !is Availability.Known) return@mapValues availability
        Availability.Known(times.fold(availability.times) { left, meeting -> left.flatMap { it.without(meeting) } })
    }

private fun EventTime.without(meeting: EventTime): List<EventTime> {
    if (meeting.start < start || meeting.end > end) return listOf(this)
    val before = copy(end = meeting.start).takeIf { start < meeting.start }
    val after = copy(start = meeting.end).takeIf { meeting.end < end }
    return listOfNotNull(before, after)
}
