package com.otusfoss.calendar.feature.invitations.presentation

import com.otusfoss.calendar.core.events.domain.EventDetails
import com.otusfoss.calendar.core.people.domain.Person

/** What an invitation page shows: the event, and who asked when the event says so. */
data class InvitationShown(
    val event: EventDetails,
    val organizer: Person?,
)
