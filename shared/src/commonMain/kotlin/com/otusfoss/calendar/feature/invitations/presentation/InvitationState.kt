package com.otusfoss.calendar.feature.invitations.presentation

import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.people.domain.Answer

/**
 * One open invitation. It gives one answer and leaves its page once, so a second tap while the page
 * slides away does nothing, and neither does the answered invitation leaving the list.
 */
internal class InvitationState(
    private val send: (Answer, CalendarKey) -> Unit,
    private val leave: () -> Unit,
) {
    private var left = false

    /** Answers and leaves, unless nothing would change: [current] in the calendar [kept] already. */
    fun answer(
        answer: Answer,
        calendar: CalendarKey,
        current: Answer?,
        kept: CalendarKey,
    ) {
        if (left || (answer == current && calendar == kept)) return
        send(answer, calendar)
        close()
    }

    /** Leaves the page, also when the invitation is gone and there is nothing left to answer. */
    fun close() {
        if (left) return
        left = true
        leave()
    }
}
