package com.otusfoss.calendar.feature.event.presentation

import com.otusfoss.calendar.core.events.domain.EventDraft
import com.otusfoss.calendar.core.events.domain.EventRepository
import com.otusfoss.calendar.core.events.domain.SeriesScope
import com.otusfoss.calendar.core.sync.domain.ChangeResult
import com.otusfoss.calendar.core.sync.presentation.Refusal
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.feedback.components.ToastMessage
import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Saves what the form made after its page has closed, in [work] so it outlives the page. A refusal
 * says so and offers the form again. The toast stays until dealt with, so the draft is not lost.
 */
class EventSaving(
    private val events: EventRepository,
    private val toasts: ToastState,
    private val work: CoroutineScope,
) {
    fun save(
        draft: EventDraft,
        scope: SeriesScope,
        reopen: () -> Unit,
    ) {
        work.launch {
            if (events.save(draft, scope) != ChangeResult.Refused) return@launch
            val again = UiAction("Edit", onClick = reopen)
            toasts.show(ToastMessage(Refusal.SaveEvent.text, again, sticky = true))
        }
    }
}
