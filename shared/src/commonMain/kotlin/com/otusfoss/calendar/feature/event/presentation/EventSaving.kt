package com.otusfoss.calendar.feature.event.presentation

import com.otusfoss.calendar.core.events.domain.EventDraft
import com.otusfoss.calendar.core.events.domain.EventRepository
import com.otusfoss.calendar.core.events.domain.SeriesScope
import com.otusfoss.calendar.core.sync.domain.RefusedForm
import com.otusfoss.calendar.core.sync.domain.RefusedForms
import com.otusfoss.calendar.core.sync.presentation.Refusal
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.feedback.components.ToastMessage
import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Saves what the form made after its page has closed, in [work] so it outlives the page. [refused]
 * keeps the form of an event that could not be saved, also one refused days later. A toast says so
 * and gives the form to [reopen]. It stays until dealt with, and is back at the app's next start.
 */
class EventSaving(
    private val events: EventRepository,
    private val refused: RefusedForms,
    private val toasts: ToastState,
    private val work: CoroutineScope,
    private val reopen: (List<String>) -> Unit,
) {
    fun save(
        draft: EventDraft,
        scope: SeriesScope,
    ) {
        work.launch { events.save(draft, scope) }
    }

    /** Offers each refused form once, for as long as it is kept. */
    suspend fun offerRefused() {
        var offered = emptySet<String>()
        refused.all.collect { forms ->
            val kept = forms.map { it.id }.toSet()
            (offered - kept).forEach(toasts::dismiss)
            forms.filterNot { it.id in offered }.forEach(::offer)
            offered = kept
        }
    }

    private fun offer(form: RefusedForm) {
        val drop: () -> Unit = { work.launch { refused.drop(form.id) } }
        val again =
            UiAction("Edit") {
                reopen(form.text)
                drop()
            }
        toasts.show(ToastMessage(Refusal.SaveEvent.text, again, group = form.id, sticky = true, onClose = drop))
    }
}
