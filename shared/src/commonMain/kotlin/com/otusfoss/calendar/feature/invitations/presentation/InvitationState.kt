package com.otusfoss.calendar.feature.invitations.presentation

import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.core.people.domain.Answer

/**
 * One open invitation. It gives one answer and leaves its page once, so a second tap while the page
 * slides away does nothing, and neither does the answered invitation leaving the list.
 */
internal class InvitationState(
    /** Sends an answer, or first asks what it is for, and runs its last argument once the answer goes. */
    private val send: (Occurrence, Answer, CalendarKey, () -> Unit) -> Unit,
    private val leave: () -> Unit,
) {
    private var left = false

    /** Answers [event] and leaves. */
    fun answer(
        event: Occurrence,
        answer: Answer,
        calendar: CalendarKey,
    ) {
        if (left) return
        send(event, answer, calendar, ::close)
    }

    /** Leaves the page, also when the invitation is gone and there is nothing left to answer. */
    fun close() {
        if (left) return
        left = true
        leave()
    }
}
