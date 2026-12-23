package com.otusfoss.calendar.feature.event.presentation

import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction

/** Where the event page leads, and what its events offer. */
class EventScreenActions(
    val back: () -> Unit,
    val edit: () -> Unit,
    val invite: () -> Unit,
    val delete: (Occurrence) -> Unit,
    val open: (Occurrence) -> Unit,
    val held: (Occurrence) -> List<UiAction> = { emptyList() },
)
