package com.otusfoss.calendar.core.people.domain

import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.events.domain.EventTime
import kotlinx.datetime.LocalDateRange

/** When someone else is busy, as far as their server says. */
sealed interface Availability {
    /** They are busy during [times], in order and without overlaps, and free otherwise. */
    data class Known(
        val times: List<EventTime>,
        /** The parts of [times] they have agreed to. An invitation they have not accepted is not among them. */
        val confirmed: List<EventTime> = emptyList(),
    ) : Availability

    /** Their server does not tell, or could not be asked. */
    data object Unknown : Availability
}

/** These times in order, with those that overlap or touch as one. */
fun List<EventTime>.joined(): List<EventTime> =
    sortedBy { it.start }.fold(emptyList()) { joined, next ->
        val last = joined.lastOrNull()
        if (last == null || next.start > last.end) {
            joined + next
        } else {
            joined.dropLast(1) + last.copy(end = maxOf(last.end, next.end))
        }
    }

/** Asks servers when people are busy. */
interface AvailabilitySource {
    /** Everyone of [people] over [days], asked through the server of [account]. */
    suspend fun of(
        people: List<Person>,
        days: LocalDateRange,
        account: AccountKey,
    ): Map<Person, Availability>
}
