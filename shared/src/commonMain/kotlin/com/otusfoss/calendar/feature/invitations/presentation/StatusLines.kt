package com.otusfoss.calendar.feature.invitations.presentation

import com.otusfoss.calendar.core.events.domain.EventTime
import com.otusfoss.calendar.core.events.presentation.formatTimes
import com.otusfoss.calendar.core.people.domain.Person
import com.otusfoss.calendar.feature.invitations.domain.Attendance
import com.otusfoss.core.dateformat.paddedClockTime
import kotlinx.datetime.LocalDate

private const val NAMED_IN_FULL = 3

/** What to call people in a line: their first name, or their whole name where two share one. */
internal class Names(
    people: List<Person>,
) {
    private val firsts = people.groupingBy { it.firstName }.eachCount()

    fun of(person: Person): String = if (firsts[person.firstName] == 1) person.firstName else person.label
}

/** "Eli", "Eli and Nina", "Eli, Nina and Mara", "Eli, Nina and 4 others". */
internal fun listed(names: List<String>): String =
    when {
        names.size <= 1 -> names.joinToString()
        names.size <= NAMED_IN_FULL -> "${names.dropLast(1).joinToString()} and ${names.last()}"
        else -> "${names.take(2).joinToString()} and ${names.size - 2} others"
    }

internal data class StatusLine(
    val title: String,
    val detail: String? = null,
)

/** The line under "To": who is busy at the event's time, who is free, and whose times are unknown. */
internal fun inviteLine(
    attendance: Attendance,
    names: Names,
): StatusLine? {
    val said =
        listOfNotNull(
            busyInvitees(attendance, names),
            freeInvitees(attendance, names),
            unknownTimes(attendance.unknown, names),
        )
    val line = inOneLine(said)
    return line.firstOrNull()?.let { StatusLine(it, line.drop(1).joinToString().ifEmpty { null }) }
}

/** The parts as they read on the line: past the first, "Times are unknown" drops its capital. Names keep theirs. */
private fun inOneLine(parts: List<String>): List<String> =
    parts.mapIndexed { index, part -> if (index == 0) part else part.replaceFirst("Times are", "times are") }

private fun busyInvitees(
    attendance: Attendance,
    names: Names,
): String? {
    val (person, from) = attendance.busy.entries.firstOrNull() ?: return null
    val several = "${listed(attendance.busy.keys.map(names::of))} are busy"
    return if (attendance.busy.size > 1) several else "${names.of(person)} is busy at ${paddedClockTime(from.time)}"
}

private fun freeInvitees(
    attendance: Attendance,
    names: Names,
): String? {
    val free = attendance.free.map(names::of)
    val everyone = attendance.busy.isEmpty() && attendance.unknown.isEmpty()
    return when {
        free.isEmpty() -> null
        free.size == 1 -> "${free.single()} is free"
        everyone -> "Everyone is free"
        else -> "${listed(free)} are free"
    }
}

private fun unknownTimes(
    people: List<Person>,
    names: Names,
): String? =
    when (people.size) {
        0 -> null
        1 -> "${names.of(people.single())}'s times are unknown"
        else -> "Times are unknown for ${listed(people.map(names::of))}"
    }

/** Who is busy at the time the times view proposes, the user included. */
internal fun availabilityDetail(
    attendance: Attendance,
    names: Names,
): String {
    val busy = listOfNotNull("You".takeIf { attendance.userBusy }) + attendance.busy.keys.map(names::of)
    val verb = if (busy.size > 1 || attendance.userBusy) "are" else "is"
    val said =
        listOfNotNull(
            busy.takeIf { it.isNotEmpty() }?.let { "${listed(it)} $verb busy" },
            unknownTimes(attendance.unknown, names),
        )
    return inOneLine(said).joinToString().ifEmpty { "Everyone is free" }
}

/** The proposed time, with its day when it is not the event's: "Thu 15 Oct, 09:00 to 10:00". */
internal fun proposedTime(
    original: EventTime,
    proposed: EventTime,
    day: (LocalDate) -> String,
): String = dayIfMoved(original, proposed, day) + formatTimes(proposed)

/** What sending does: moves the event, keeps a time someone is busy at, or only sends. */
internal fun sendLabel(
    original: EventTime,
    proposed: EventTime,
    busy: Boolean,
    day: (LocalDate) -> String,
): String {
    val clock = paddedClockTime(proposed.start.time)
    return when {
        proposed != original -> "Move to ${dayIfMoved(original, proposed, day)}$clock and send"
        busy && !original.allDay -> "Keep $clock and send"
        else -> "Send invites"
    }
}

private fun dayIfMoved(
    original: EventTime,
    proposed: EventTime,
    day: (LocalDate) -> String,
): String = if (proposed.start.date == original.start.date) "" else "${day(proposed.start.date)}, "
