package com.otusfoss.calendar.core.people.domain

import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.events.domain.EventTime
import kotlinx.datetime.LocalDateRange

/** When someone else is busy, as far as their server says. */
sealed interface Availability {
    /** They are busy during [times], in order and without overlaps, and free otherwise. */
    data class Known(
        val times: List<EventTime>,
    ) : Availability

    /** Their server does not tell, or could not be asked. */
    data object Unknown : Availability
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
