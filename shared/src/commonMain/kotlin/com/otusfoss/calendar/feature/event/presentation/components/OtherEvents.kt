package com.otusfoss.calendar.feature.event.presentation.components

import com.otusfoss.calendar.core.calendars.domain.UserCalendar
import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction

/** What an event of "Also at this time" does: open on a tap, and offer its actions when held. */
internal class OtherEvents(
    val calendar: (Occurrence) -> UserCalendar?,
    val open: (Occurrence) -> Unit,
    val held: (Occurrence) -> List<UiAction>,
)
