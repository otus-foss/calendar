package com.otusfoss.calendar.core.events.presentation

import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.core.events.domain.OccurrenceKey
import com.otusfoss.calendar.core.people.domain.Answer
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_check
import com.otusfoss.core.designsystem.resources.symbol_close
import com.otusfoss.core.designsystem.resources.symbol_delete
import com.otusfoss.core.designsystem.resources.symbol_edit
import com.otusfoss.core.designsystem.resources.symbol_help
import com.otusfoss.core.designsystem.resources.symbol_person_add
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import org.jetbrains.compose.resources.DrawableResource

/**
 * What the user can do with an event without opening it, such as from the menu of a held row or
 * block. They are the actions of the event's own page.
 */
class EventActions(
    private val edit: (OccurrenceKey) -> Unit,
    private val invite: (OccurrenceKey) -> Unit,
    private val delete: (Occurrence) -> Unit,
    private val answer: (Occurrence, Answer) -> Unit,
) {
    /** The actions [event] allows; none for one the user can only look at. */
    fun of(event: Occurrence): List<UiAction> =
        when {
            event.access.edit -> {
                listOf(
                    UiAction("Edit", Res.drawable.symbol_edit) { edit(event.key) },
                    UiAction("Invite people", Res.drawable.symbol_person_add) { invite(event.key) },
                    UiAction("Delete", Res.drawable.symbol_delete) { delete(event) },
                )
            }

            event.access.answer -> {
                Answer.entries.map { answer -> UiAction(answer.verb, answer.symbol) { answer(event, answer) } }
            }

            else -> {
                emptyList()
            }
        }
}

/** The button that gives this answer. */
val Answer.verb: String
    get() =
        when (this) {
            Answer.Accepted -> "Accept"
            Answer.Maybe -> "Maybe"
            Answer.Declined -> "Decline"
        }

val Answer.symbol: DrawableResource
    get() =
        when (this) {
            Answer.Accepted -> Res.drawable.symbol_check
            Answer.Maybe -> Res.drawable.symbol_help
            Answer.Declined -> Res.drawable.symbol_close
        }
