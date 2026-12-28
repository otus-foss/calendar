package com.otusfoss.calendar.feature.invitations.presentation.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.otusfoss.calendar.core.events.domain.EventDetails
import com.otusfoss.calendar.core.events.domain.OccurrenceKey
import com.otusfoss.calendar.core.time.DeviceClock
import com.otusfoss.calendar.feature.invitations.presentation.InviteSources
import com.otusfoss.calendar.feature.invitations.presentation.calendarAddresses
import com.otusfoss.calendar.feature.invitations.presentation.components.Inviting
import com.otusfoss.calendar.feature.invitations.presentation.components.rememberInviteState
import com.otusfoss.core.designsystem.shared.pages.components.Subpage
import kotlinx.coroutines.flow.map

/** What was read of the event: nothing when it is gone. */
private data class EventRead(
    val details: EventDetails?,
)

/**
 * Who to invite to an event, and when everyone can. Sending saves the event with them; a series asks
 * which of its events to change. [onBack] leaves for the event.
 */
@Composable
fun InvitePeopleScreen(
    occurrence: OccurrenceKey,
    sources: InviteSources,
    onBack: () -> Unit,
    clock: DeviceClock = remember { DeviceClock() },
) {
    val read by remember(sources, occurrence) { sources.events.event(occurrence).map { EventRead(it) } }
        .collectAsState(null)
    var last by remember(occurrence) { mutableStateOf<EventDetails?>(null) }
    val details = read?.details ?: last
    SideEffect { last = details }
    val gone = read != null && read?.details == null
    var left by remember(occurrence) { mutableStateOf(false) }
    val leave = {
        if (!left) onBack()
        left = true
    }
    LaunchedEffect(gone) { if (gone) leave() }
    if (details == null) {
        Subpage("Invite people", leave) {}
        return
    }
    val state = rememberInviteState(details)
    val account = details.occurrence.key.event.account
    LaunchedEffect(sources, state, account) { state.leaveOut(sources.people.own(account)) }
    LaunchedEffect(state, details) { state.calendarAddresses = details.calendarAddresses() }
    Inviting(details, state, sources, clock, leave)
}
