package com.otusfoss.calendar.feature.invitations.presentation

import com.otusfoss.calendar.core.calendars.domain.CalendarRepository
import com.otusfoss.calendar.core.events.domain.EventRepository
import com.otusfoss.calendar.core.events.domain.InvitationRepository
import com.otusfoss.calendar.core.events.domain.OccurrenceKey
import com.otusfoss.calendar.core.events.presentation.EventAnswering
import com.otusfoss.calendar.core.people.domain.AvailabilitySource
import com.otusfoss.calendar.core.people.domain.PeopleSearch
import com.otusfoss.calendar.core.sync.presentation.ChangeToasts
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** What the invitation screens read and change. */
class InvitationSources(
    val invitations: InvitationRepository,
    val events: EventRepository,
    val calendars: CalendarRepository,
    val changes: ChangeToasts,
    val answering: EventAnswering,
)

/** What the invite page reads and changes. */
class InviteSources(
    val events: EventRepository,
    val people: PeopleSearch,
    val availability: AvailabilitySource,
    val changes: ChangeToasts,
)

/** What was read of one invitation: nothing is [shown] when it is gone. */
internal data class InvitationRead(
    val shown: InvitationShown?,
)

/** Someone else's event as an invitation, answered or not. */
internal fun EventRepository.readInvitation(key: OccurrenceKey): Flow<InvitationRead> =
    event(key).map { event ->
        InvitationRead(event?.let { InvitationShown(it, it.people.firstOrNull { who -> who.organizer }?.person) })
    }
