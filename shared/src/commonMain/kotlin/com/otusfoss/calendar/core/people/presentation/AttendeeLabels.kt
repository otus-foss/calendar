package com.otusfoss.calendar.core.people.presentation

import com.otusfoss.calendar.core.people.domain.Answer
import com.otusfoss.calendar.core.people.domain.Attendee

/** What the People list says under someone: that they organize the event, or their answer. */
val Attendee.status: String
    get() = if (organizer) "Organizer" else answer.label

private val Answer?.label: String
    get() =
        when (this) {
            Answer.Accepted -> "Accepted"
            Answer.Maybe -> "Maybe"
            Answer.Declined -> "Declined"
            null -> "Pending"
        }
