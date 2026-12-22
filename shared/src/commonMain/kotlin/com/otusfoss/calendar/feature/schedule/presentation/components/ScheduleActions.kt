package com.otusfoss.calendar.feature.schedule.presentation.components

import com.otusfoss.calendar.core.events.domain.EventKey
import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.core.events.domain.OccurrenceKey
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import kotlinx.datetime.LocalDateTime

/** What the Schedule asks of the app. */
class ScheduleActions(
    val openNavigation: () -> Unit,
    val openEvent: (OccurrenceKey) -> Unit,
    /** A proposed event opens its invitation. */
    val openInvitation: (EventKey) -> Unit,
    val newEvent: (LocalDateTime) -> Unit,
    val refresh: () -> Unit,
    /** What holding an event's row or block offers; nothing for an event that can only be viewed. */
    val eventActions: (Occurrence) -> List<UiAction>,
) {
    fun open(event: Occurrence) {
        if (event.awaitsAnswer) openInvitation(event.key.event) else openEvent(event.key)
    }
}
