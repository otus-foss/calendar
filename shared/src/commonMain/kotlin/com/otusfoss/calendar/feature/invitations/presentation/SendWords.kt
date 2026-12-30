package com.otusfoss.calendar.feature.invitations.presentation

import com.otusfoss.calendar.core.events.domain.EventTime
import com.otusfoss.core.dateformat.paddedClockTime
import kotlinx.datetime.LocalDate

/** The Send button's [label], and the [change] to the time that sending makes or keeps, if there is one to tell. */
internal data class SendWords(
    val label: String,
    val change: String? = null,
)

internal val SendInvites = SendWords("Send invites")

/** What sending does: moves the event, keeps a time someone is busy at, or only sends. */
internal fun sendWords(
    original: EventTime,
    proposed: EventTime,
    busy: Boolean,
    day: (LocalDate) -> String,
): SendWords {
    val clock = paddedClockTime(proposed.start.time)
    return when {
        proposed != original -> changing("Move to ${dayIfMoved(original, proposed, day)}$clock")
        busy && !original.allDay -> changing("Keep $clock")
        else -> SendInvites
    }
}

private fun changing(change: String) = SendWords("$change and send", change)
