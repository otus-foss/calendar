package com.otusfoss.calendar.core.events.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.otusfoss.calendar.core.events.domain.EventRepository
import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.core.events.domain.SeriesScope
import com.otusfoss.calendar.core.sync.presentation.ChangeToasts
import com.otusfoss.calendar.core.sync.presentation.Refusal

/**
 * Deletes events, from their page or from the menu of a held one. A single event goes at once, with
 * Undo. A repeating one first asks which of its events go. All of them ask once more, because that
 * has no Undo. `EventDeletionSheets` shows the questions.
 */
class EventDeletion(
    private val events: EventRepository,
    private val changes: ChangeToasts,
) {
    internal var question by mutableStateOf<DeletionQuestion?>(null)
        private set

    /** Deletes [event]. [onDelete] runs once it goes, such as to close its page. */
    fun delete(
        event: Occurrence,
        onDelete: () -> Unit = {},
    ) {
        if (event.repeats) {
            question =
                DeletionQuestion.Which(
                    event,
                    onDelete,
                )
        } else {
            hold(event, SeriesScope.All, onDelete)
        }
    }

    internal fun pick(
        scope: SeriesScope,
        asked: DeletionQuestion.Which,
    ) {
        if (scope == SeriesScope.All) {
            question = DeletionQuestion.Every(asked.event, asked.onDelete)
        } else {
            hold(asked.event, scope, asked.onDelete)
        }
    }

    internal fun confirm(asked: DeletionQuestion.Every) {
        changes.submit(Refusal.DeleteEvent) { events.delete(asked.event.key, SeriesScope.All).send() }
        asked.onDelete()
    }

    internal fun dismiss() {
        question = null
    }

    private fun hold(
        event: Occurrence,
        scope: SeriesScope,
        onDelete: () -> Unit,
    ) {
        changes.deleted { events.delete(event.key, scope) }
        onDelete()
    }
}

/** What to ask before a repeating event goes. */
internal sealed interface DeletionQuestion {
    val event: Occurrence
    val onDelete: () -> Unit

    /** Which of its events go. */
    data class Which(
        override val event: Occurrence,
        override val onDelete: () -> Unit,
    ) : DeletionQuestion

    /** Whether really all of them go. */
    data class Every(
        override val event: Occurrence,
        override val onDelete: () -> Unit,
    ) : DeletionQuestion
}
