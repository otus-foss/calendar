package com.otusfoss.calendar.core.events.presentation.components

import androidx.compose.runtime.Composable
import com.otusfoss.calendar.core.events.presentation.DeletionQuestion
import com.otusfoss.calendar.core.events.presentation.EventDeletion
import com.otusfoss.calendar.core.events.presentation.shownTitle
import com.otusfoss.core.designsystem.shared.overlays.components.ConfirmDialog

/** What [deletion] asks now. Show it once, over every page that deletes. */
@Composable
fun EventDeletionSheets(deletion: EventDeletion) {
    when (val question = deletion.question ?: return) {
        is DeletionQuestion.Which -> {
            ScopeSheet("Delete repeating event", { deletion.pick(it, question) }, deletion::dismiss)
        }

        is DeletionQuestion.Every -> {
            ConfirmDialog(
                title = "Delete every “${question.event.shownTitle}”?",
                message = "Past ones go too. You can't undo this.",
                confirmLabel = "Delete",
                onConfirm = { deletion.confirm(question) },
                onDismiss = deletion::dismiss,
            )
        }
    }
}
