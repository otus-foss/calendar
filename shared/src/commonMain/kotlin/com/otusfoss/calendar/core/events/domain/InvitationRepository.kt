package com.otusfoss.calendar.core.events.domain

import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.people.domain.Answer
import com.otusfoss.calendar.core.people.domain.Person
import com.otusfoss.calendar.core.sync.domain.HeldChange
import kotlinx.coroutines.flow.Flow

/** An event someone else organizes that waits for the user's answer. For a series, its next occurrence. */
data class Invitation(
    val event: EventDetails,
    val organizer: Person,
)

/** The invitations of every login, and the user's answers to them. */
interface InvitationRepository {
    /** Those that have not ended, the soonest first. An answered one leaves at once. */
    val pending: Flow<List<Invitation>>

    /**
     * Answers for the whole series, or for [occurrence] alone when its answer is not the series': it
     * moved and asks again, or was answered by itself. The event is kept in [calendar], which must be
     * of the same account. The organizer hears of it when the change is sent.
     */
    suspend fun answer(
        occurrence: OccurrenceKey,
        answer: Answer,
        calendar: CalendarKey,
    ): HeldChange
}
